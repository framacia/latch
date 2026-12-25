package app.latch.system

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.provider.Settings
import android.telecom.TelecomManager
import java.util.concurrent.ConcurrentHashMap

data class InstalledApp(val pkg: String, val label: String)

/** The apps on this phone, and the ones Latch must leave alone. */
class AppCatalog(private val context: Context) {
    private val pm: PackageManager = context.packageManager
    private val labels = ConcurrentHashMap<String, String>()

    /** Phone calls, the home screen, Settings and Latch always stay open. */
    val neverBlock: Set<String> by lazy {
        buildSet {
            add(context.packageName)
            add("com.android.systemui")
            add("com.android.phone")
            add("com.android.server.telecom")
            context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage?.let(::add)
            addAll(launchers)
            pm.resolveActivity(Intent(Settings.ACTION_SETTINGS), 0)?.activityInfo?.packageName?.let(::add)
        }
    }

    private val launchers: Set<String> by lazy {
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
            .mapTo(mutableSetOf()) { it.activityInfo.packageName }
    }

    /** Time here isn't time spent in an app. */
    val notCounted: Set<String> by lazy { launchers + context.packageName + "com.android.systemui" }

    fun blockable(): List<InstalledApp> =
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it !in neverBlock }
            .map { InstalledApp(it, label(it)) }
            .sortedBy { it.label.lowercase() }

    fun label(pkg: String): String = labels.getOrPut(pkg) {
        try {
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        } catch (e: PackageManager.NameNotFoundException) {
            pkg.substringAfterLast('.').replaceFirstChar(Char::uppercase)
        }
    }

    fun icon(pkg: String): Drawable? = try {
        pm.getApplicationIcon(pkg)
    } catch (e: PackageManager.NameNotFoundException) {
        null
    }

    fun open(from: Context, pkg: String) {
        pm.getLaunchIntentForPackage(pkg)?.let(from::startActivity)
    }
}
