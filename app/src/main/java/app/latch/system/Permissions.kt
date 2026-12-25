package app.latch.system

import android.Manifest
import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings

/** [popups] and [autostart] exist only on Xiaomi phones; elsewhere [xiaomi] is false. Null means unknown. */
data class Permissions(
    val usage: Boolean, val overlay: Boolean, val notifications: Boolean, val battery: Boolean,
    val xiaomi: Boolean = false, val popups: Boolean? = null, val autostart: Boolean? = null,
) {
    /** The two without which nothing can be blocked. */
    val canGuard: Boolean get() = usage && overlay

    companion object {
        fun of(context: Context) = Permissions(
            usage = hasUsageAccess(context),
            overlay = Settings.canDrawOverlays(context),
            notifications = Build.VERSION.SDK_INT < 33 ||
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
            battery = context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName),
            xiaomi = Xiaomi.isXiaomi,
            popups = if (Xiaomi.isXiaomi) Xiaomi.popupsAllowed(context) else null,
            autostart = if (Xiaomi.isXiaomi) Xiaomi.autostartAllowed(context) else null,
        )

        @Suppress("DEPRECATION")
        private fun hasUsageAccess(context: Context): Boolean {
            val ops = context.getSystemService(AppOpsManager::class.java)
            val mode = if (Build.VERSION.SDK_INT >= 29) {
                ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
            } else {
                ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
            }
            return mode == AppOpsManager.MODE_ALLOWED
        }

        private fun self(context: Context) = Uri.fromParts("package", context.packageName, null)

        fun usageIntent(context: Context) = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, self(context))
        fun usageListIntent() = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        fun overlayIntent(context: Context) = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, self(context))
        fun appInfoIntent(context: Context) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, self(context))

        @SuppressLint("BatteryLife") // A blocker that gets put to sleep doesn't block.
        fun batteryIntent(context: Context) = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, self(context))
    }
}

/** Xiaomi, Redmi and Poco phones keep two more switches of their own. */
object Xiaomi {
    val isXiaomi: Boolean = Build.MANUFACTURER.equals("Xiaomi", ignoreCase = true)

    private const val OP_AUTOSTART = 10008
    private const val OP_POPUPS = 10021

    /** Null when the phone won't say. */
    fun popupsAllowed(context: Context): Boolean? = check(context, OP_POPUPS)
    fun autostartAllowed(context: Context): Boolean? = check(context, OP_AUTOSTART)

    fun popupsIntent(context: Context): Intent = Intent("miui.intent.action.APP_PERM_EDITOR")
        .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
        .putExtra("extra_pkgname", context.packageName)

    fun autostartIntent(): Intent = Intent().setClassName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")

    // There is no public way to read these; this one can disappear, and then the steps just show "Open".
    private fun check(context: Context, op: Int): Boolean? = try {
        val method = AppOpsManager::class.java.getMethod("checkOpNoThrow", Int::class.java, Int::class.java, String::class.java)
        method.invoke(context.getSystemService(AppOpsManager::class.java), op, Process.myUid(), context.packageName) == AppOpsManager.MODE_ALLOWED
    } catch (e: ReflectiveOperationException) {
        null
    }
}
