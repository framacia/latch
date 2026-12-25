package app.latch

import android.app.Application
import android.content.Context
import app.latch.ai.ClaudeGatekeeper
import app.latch.core.Gatekeeper
import app.latch.core.GatekeeperSettings
import app.latch.data.KeyVault
import app.latch.data.Repository
import app.latch.system.AppCatalog
import app.latch.system.Notices

class LatchApp : Application() {
    val repo by lazy { Repository(filesDir) }
    val vault by lazy { KeyVault(this) }
    val catalog by lazy { AppCatalog(this) }
    val gatekeeper: Gatekeeper by lazy { ClaudeGatekeeper(vault::read) }

    override fun onCreate() {
        super.onCreate()
        Notices.createChannels(this)
    }
}

val Context.latch: LatchApp get() = applicationContext as LatchApp

/** Gatekeeper settings with the default name filled in. */
fun Context.keeper(): GatekeeperSettings = latch.repo.config.value.gatekeeper.let { it.copy(name = it.name.ifBlank { getString(R.string.keeper) }) }
