package app.latch.system

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.latch.BlockActivity
import app.latch.R
import app.latch.core.EventWindow
import app.latch.core.Phase
import app.latch.core.UsageLedger
import app.latch.core.Verdict
import app.latch.core.phaseAt
import app.latch.core.verdict
import app.latch.data.Repository
import app.latch.latch
import app.latch.ui.atTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.ZoneId

private const val TICK_MS = 700L
private const val SAVE_EVERY_MS = 60_000L
/** Opening the block screen takes a moment; don't pile up more while it does. */
private const val RETRY_MS = 1_500L

/** Watches which app is open and closes the door on the ones your rules block. */
class GuardService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val screenOn = MutableStateFlow(true)
    private var watching = false
    /** What the notification says right now. */
    @Volatile private var notice: String? = null

    private val screen = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            screenOn.value = intent.action == Intent.ACTION_SCREEN_ON
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        showNotice()
        screenOn.value = getSystemService(PowerManager::class.java).isInteractive
        ContextCompat.registerReceiver(this, screen, IntentFilter(Intent.ACTION_SCREEN_ON).apply { addAction(Intent.ACTION_SCREEN_OFF) }, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        showNotice()
        if (!watching) {
            watching = true
            scope.launch { watch(latch.repo, latch.catalog) }
        }
        return START_STICKY
    }

    private fun showNotice() {
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        try {
            ServiceCompat.startForeground(this, Notices.GUARD_ID, Notices.guard(this, notice ?: getString(R.string.n_starting)), type)
        } catch (e: IllegalStateException) {
            // Newer Android refuses this if the app left the screen in the meantime. Opening it tries again.
            Log.w("Latch", "Guard can't stay in the foreground", e)
        }
    }

    private fun say(text: String) {
        if (text == notice) return
        notice = text
        Notices.update(this, text)
    }

    override fun onDestroy() {
        scope.cancel()
        unregisterReceiver(screen)
        super.onDestroy()
    }

    private suspend fun watch(repo: Repository, catalog: AppCatalog) {
        while (scope.isActive) {
            if (!Permissions.of(this).canGuard) {
                say(getString(R.string.n_paused))
                delay(3_000)
                continue
            }
            // Starts over when a permission goes missing or the time zone changes.
            Watch(repo, catalog, ZoneId.systemDefault()).run()
        }
    }

    private inner class Watch(private val repo: Repository, private val catalog: AppCatalog, private val zone: ZoneId) {
        private val reader = UsageReader(this@GuardService, catalog.notCounted)
        private val ledger = UsageLedger(zone)
        private val firstDay = repo.today().minusDays(6)
        private val window = EventWindow(firstDay.atStartOfDay(zone).toInstant().toEpochMilli())
        private var savedAt = 0L
        private var lastBlocked: String? = null
        private var lastBlockedAt = 0L
        private var attempts = 0

        suspend fun run() {
            while (scope.isActive && zone == ZoneId.systemDefault()) {
                if (!screenOn.value) {
                    tick(save = true)
                    screenOn.first { it }
                }
                if (!Permissions.of(this@GuardService).canGuard) return
                tick(save = SystemClock.elapsedRealtime() - savedAt > SAVE_EVERY_MS)
                delay(TICK_MS)
            }
        }

        private fun tick(save: Boolean) {
            val now = System.currentTimeMillis()
            window.fresh(reader.read(window.readFrom, now + 1)).forEach(ledger::accept)
            val today = repo.today()
            val usage = ledger.usageOn(today, now)
            if (minutes(usage) != minutes(repo.usageToday.value)) repo.usageToday.value = usage
            if (save || savedAt == 0L) {
                repo.recordUsage(ledger.days(now))
                ledger.forgetBefore(today)
                savedAt = SystemClock.elapsedRealtime()
            }
            FocusAlarm.announceIfDone(this@GuardService)
            enforce(usage)
            say(describe(now))
        }

        private fun enforce(usage: Map<String, Long>) {
            val blocked = ledger.foreground().firstOrNull {
                verdict(it, repo.now(), repo.config.value, repo.live.value, usage, catalog.neverBlock) is Verdict.Blocked
            }
            if (blocked == null) {
                attempts = 0
                return
            }
            val t = SystemClock.elapsedRealtime()
            if (blocked == lastBlocked && t - lastBlockedAt < RETRY_MS) return
            attempts = if (blocked == lastBlocked) attempts + 1 else 1
            lastBlocked = blocked
            lastBlockedAt = t
            // The block screen asks the same question; give it the same numbers.
            repo.usageToday.value = usage
            Log.i("Latch", "Blocking $blocked, attempt $attempts")
            // In split screen the app would stay visible beside the block screen, so clear the screen first.
            if (attempts > 2) startActivity(home())
            startActivity(BlockActivity.intent(this@GuardService, blocked))
        }

        private fun describe(now: Long): String {
            val live = repo.live.value
            val pass = live.passes.entries.filter { it.value.endsAt > now }.minByOrNull { it.value.endsAt }
            val session = live.session
            return when {
                live.emergencyUntil > now -> getString(R.string.n_emergency, atTime(live.emergencyUntil))
                pass != null -> getString(R.string.n_pass, catalog.label(pass.key), atTime(pass.value.endsAt))
                session?.pausedAt != null -> getString(R.string.n_focus_paused)
                session != null -> when (val p = phaseAt(session, now)) {
                    is Phase.Focus -> getString(R.string.n_focusing, atTime(now + p.leftMs))
                    is Phase.Break -> getString(R.string.n_break, atTime(now + p.leftMs))
                    Phase.Done -> getString(R.string.focus_finished)
                }
                else -> repo.config.value.guardedApps.size.let { resources.getQuantityString(R.plurals.n_watching, it, it) }
            }
        }

        private fun minutes(u: Map<String, Long>) = u.mapValues { it.value / 60_000 }
    }

    companion object {
        /**
         * [visible]: the app is on screen, so a plain start is allowed. It has no deadline, while a
         * foreground start makes Android kill the app if a busy phone takes too long to get to it.
         */
        fun start(context: Context, visible: Boolean = false) {
            val intent = Intent(context, GuardService::class.java)
            // Android refuses background starts in some states; the app starts it again when opened.
            try {
                if (visible) context.startService(intent) else ContextCompat.startForegroundService(context, intent)
            } catch (e: IllegalStateException) {
                Log.w("Latch", "Guard not started", e)
            }
        }

        fun home(): Intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
