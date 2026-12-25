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

data class Permissions(val usage: Boolean, val overlay: Boolean, val notifications: Boolean, val battery: Boolean) {
    /** The two without which nothing can be blocked. */
    val canGuard: Boolean get() = usage && overlay

    companion object {
        fun of(context: Context) = Permissions(
            usage = hasUsageAccess(context),
            overlay = Settings.canDrawOverlays(context),
            notifications = Build.VERSION.SDK_INT < 33 ||
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
            battery = context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName),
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
