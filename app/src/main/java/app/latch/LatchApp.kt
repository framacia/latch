package app.latch

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.os.Build
import app.latch.ai.*
import app.latch.core.*
import app.latch.data.KeyVault
import app.latch.data.Repository
import app.latch.system.AppCatalog
import app.latch.system.Notices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

/** Also starts in the model's own process, so nothing here may do work until it is asked for. */
class LatchApp : Application() {
    val repo by lazy { Repository(filesDir) }
    val vault by lazy { KeyVault(this) }
    val catalog by lazy { AppCatalog(this) }
    val claude by lazy { ClaudeGatekeeper(vault::read) }
    val models by lazy { ModelStore(File(filesDir, "models"), CoroutineScope(SupervisorJob() + Dispatchers.Main)) }
    val brain by lazy { BrainLink(this) { phoneModel()?.let { m -> models.file(m)?.let { m to it } } } }
    private val phone by lazy { PhoneGatekeeper(brain, ::line) }

    val gatekeeper = Gatekeeper { context, turns ->
        when (context.settings.brain) {
            Brain.NONE -> throw GatekeeperException(Trouble.NO_BRAIN)
            Brain.PHONE -> phone.decide(context, turns)
            Brain.CLAUDE -> claude.decide(context, turns)
        }
    }

    /** The phone's memory in bytes, or 0 when its processor can't run the models. */
    val ram: Long by lazy {
        if (Build.SUPPORTED_64_BIT_ABIS.none { it == "arm64-v8a" || it == "x86_64" }) 0
        else ActivityManager.MemoryInfo().also(getSystemService(ActivityManager::class.java)::getMemoryInfo).totalMem
    }

    fun phoneModel(): PhoneModel? = PhoneModel.of(repo.config.value.gatekeeper.phoneModel, ram)

    private fun line(p: Personality, kind: LineKind): String = resources.getStringArray(linesFor(p, kind)).random()

    override fun onCreate() {
        super.onCreate()
        Notices.createChannels(this)
    }
}

val Context.latch: LatchApp get() = applicationContext as LatchApp

/** Gatekeeper settings with the default name filled in. */
fun Context.keeper(): GatekeeperSettings = latch.repo.config.value.gatekeeper.let { it.copy(name = it.name.ifBlank { getString(R.string.keeper) }) }
