package app.latch.ui

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import app.latch.system.AppCatalog
import java.util.concurrent.ConcurrentHashMap

class PhoneAppNames(private val catalog: AppCatalog) : AppNames {
    override fun label(pkg: String) = catalog.label(pkg)
    override fun bitmap(pkg: String): ImageBitmap? = icons[pkg] ?: catalog.icon(pkg)?.toBitmap(144, 144)?.asImageBitmap()?.also { icons[pkg] = it }

    private companion object {
        val icons = ConcurrentHashMap<String, ImageBitmap>()
    }
}
