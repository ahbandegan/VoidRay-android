package ir.amirhesambandegan.voidray.platform

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import ir.amirhesambandegan.voidray.BuildConfig

data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    val isSystemApp: Boolean,
)

data class DeviceInfo(
    val appVersionName: String,
    val appVersionCode: Int,
    val flavorEngine: String,
    val androidVersion: String,
    val apiLevel: Int,
    val deviceModel: String,
    val supportedAbis: List<String>,
)

/**
 * Provides device metadata and launchable installed applications list (e.g., for split-tunneling).
 */
class DeviceInfoProvider(
    private val context: Context,
) {

    fun getDeviceInfo(): DeviceInfo {
        return DeviceInfo(
            appVersionName = BuildConfig.VERSION_NAME,
            appVersionCode = BuildConfig.VERSION_CODE,
            flavorEngine = BuildConfig.ENGINE,
            androidVersion = Build.VERSION.RELEASE ?: "Unknown",
            apiLevel = Build.VERSION.SDK_INT,
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            supportedAbis = Build.SUPPORTED_ABIS.toList(),
        )
    }

    /**
     * Queries launchable apps via `ACTION_MAIN` + `CATEGORY_LAUNCHER` so Android 11+ package
     * visibility works cleanly with `<queries>` and without requiring `QUERY_ALL_PACKAGES`.
     */
    fun getInstalledApps(includeSystemApps: Boolean = false): List<InstalledAppInfo> {
        val pm = context.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val activities = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(launcherIntent, 0)
            }
        }.getOrDefault(emptyList())

        val selfPackage = context.packageName
        val uniqueApps = LinkedHashMap<String, InstalledAppInfo>()
        for (resolveInfo in activities) {
            val appInfo = resolveInfo.activityInfo?.applicationInfo ?: continue
            val pkg = appInfo.packageName
            if (pkg == selfPackage || uniqueApps.containsKey(pkg)) continue
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            if (!includeSystemApps && isSystem) continue
            uniqueApps[pkg] = InstalledAppInfo(
                packageName = pkg,
                appName = pm.getApplicationLabel(appInfo).toString(),
                isSystemApp = isSystem,
            )
        }

        return uniqueApps.values.sortedBy { it.appName.lowercase() }
    }
}
