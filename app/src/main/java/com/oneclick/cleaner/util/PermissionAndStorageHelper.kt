package com.oneclick.cleaner.util

import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import com.oneclick.cleaner.service.CacheCleanerService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AppCacheItem(
    val packageName: String,
    val appName: String,
    val cacheBytes: Long,
    val icon: ImageBitmap?,
)

object PermissionAndStorageHelper {

    /**
     * PackageManager의 getPackageInfo를 통해 현재 앱의 versionName을 동적으로 읽어옵니다.
     */
    fun getAppVersionName(context: Context): String {
        return runCatching {
            val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0L),
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            packageInfo.versionName?.removePrefix("v").orEmpty().ifBlank { "1.0.0" }
        }.getOrDefault("1.0.0")
    }

    /**
     * StorageStatsManager가 정밀 캐시 용량을 반환할 수 있도록
     * PACKAGE_USAGE_STATS 권한 허용 여부를 확인합니다.
     */
    fun hasUsageStatsPermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName,
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /**
     * CacheCleanerService 접근성 서비스 활성화 여부를 확인합니다.
     */
    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val expectedComponent = ComponentName(context, CacheCleanerService::class.java)
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        return enabledServices
            .splitToSequence(':')
            .mapNotNull { ComponentName.unflattenFromString(it) }
            .any { it == expectedComponent }
    }

    /**
     * 사용정보 접근 권한 설정 화면으로 이동합니다.
     */
    fun openUsageAccessSettings(context: Context) {
        val directIntent = Intent(
            Settings.ACTION_USAGE_ACCESS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        runCatching {
            context.startActivity(directIntent)
        }.onFailure {
            val fallbackIntent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(fallbackIntent)
        }
    }

    /**
     * 접근성 설정 화면으로 이동합니다.
     */
    fun openAccessibilitySettings(context: Context) {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            val fallbackIntent = Intent(Settings.ACTION_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(fallbackIntent) }
        }
    }

    /**
     * 설치된 사용자 앱 목록과 각 앱의 캐시 용량을 조회하여 캐시 크기 내림차순으로 반환합니다.
     */
    suspend fun scanUserAppsCache(context: Context): List<AppCacheItem> = withContext(Dispatchers.IO) {
        val packageManager = context.packageManager
        val storageStatsManager =
            context.getSystemService(Context.STORAGE_STATS_SERVICE) as StorageStatsManager
        val userHandle = Process.myUserHandle()
        val hasUsagePermission = hasUsageStatsPermission(context)

        val installedApps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getInstalledApplications(
                PackageManager.ApplicationInfoFlags.of(0L)
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.getInstalledApplications(0)
        }

        installedApps
            .asSequence()
            .filter { appInfo ->
                appInfo.enabled &&
                    appInfo.packageName != context.packageName &&
                    isUserOrUpdatedApp(appInfo)
            }
            .mapNotNull { appInfo ->
                runCatching {
                    val label = packageManager.getApplicationLabel(appInfo).toString()
                        .ifBlank { appInfo.packageName }

                    val cacheBytes = if (hasUsagePermission) {
                        runCatching {
                            val stats = storageStatsManager.queryStatsForPackage(
                                appInfo.storageUuid,
                                appInfo.packageName,
                                userHandle
                            )
                            stats.cacheBytes.coerceAtLeast(0L)
                        }.getOrDefault(0L)
                    } else {
                        0L
                    }

                    val iconBitmap = runCatching {
                        drawableToImageBitmap(packageManager.getApplicationIcon(appInfo))
                    }.getOrNull()

                    AppCacheItem(
                        packageName = appInfo.packageName,
                        appName = label,
                        cacheBytes = cacheBytes,
                        icon = iconBitmap
                    )
                }.getOrNull()
            }
            .sortedWith(
                compareByDescending<AppCacheItem> { it.cacheBytes }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.appName }
            )
            .toList()
    }

    private fun isUserOrUpdatedApp(appInfo: ApplicationInfo): Boolean {
        val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
        val isUpdatedSystem = (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
        return !isSystem || isUpdatedSystem
    }

    private fun drawableToImageBitmap(drawable: Drawable, maxPx: Int = 96): ImageBitmap {
        if ((drawable is BitmapDrawable) && (drawable.bitmap != null) && !drawable.bitmap.isRecycled) {
            return drawable.bitmap.asImageBitmap()
        }
        val width = drawable.intrinsicWidth.takeIf { it > 0 }?.coerceAtMost(maxPx) ?: maxPx
        val height = drawable.intrinsicHeight.takeIf { it > 0 }?.coerceAtMost(maxPx) ?: maxPx
        val bitmap = createBitmap(width, height)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap.asImageBitmap()
    }
}
