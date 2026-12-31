package com.example.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.model.InstalledAppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Loads launchable installed apps using standard MAIN/LAUNCHER intent queries
 * (no QUERY_ALL_PACKAGES required) and caches decoded icons in a small LRU cache.
 */
class InstalledAppsRepository(context: Context) {
  private val appContext = context.applicationContext
  private val packageManager: PackageManager = appContext.packageManager
  private val selfPackage: String = appContext.packageName

  private val iconSizePx: Int = (44 * appContext.resources.displayMetrics.density).toInt().coerceIn(48, 160)

  // Bounded cache keeps RAM footprint tiny even with 200+ installed apps
  private val iconCache = object : LruCache<String, ImageBitmap>(120) {}

  suspend fun loadInstalledApps(): List<InstalledAppInfo> =
    withContext(Dispatchers.IO) {
      val launchIntent =
        Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) }

      val resolved =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          packageManager.queryIntentActivities(
            launchIntent,
            PackageManager.ResolveInfoFlags.of(0L),
          )
        } else {
          @Suppress("DEPRECATION")
          packageManager.queryIntentActivities(launchIntent, 0)
        }

      val uniqueByPackage = LinkedHashMap<String, InstalledAppInfo>(resolved.size)
      for (resolveInfo in resolved) {
        val activityInfo = resolveInfo.activityInfo ?: continue
        val pkg = activityInfo.packageName ?: continue
        if (pkg == selfPackage || uniqueByPackage.containsKey(pkg)) continue

        val appInfo = activityInfo.applicationInfo
        val label =
          runCatching { resolveInfo.loadLabel(packageManager)?.toString()?.trim() }
            .getOrNull()
            ?.takeIf { it.isNotEmpty() } ?: pkg

        uniqueByPackage[pkg] =
          InstalledAppInfo(
            packageName = pkg,
            label = label,
            uid = appInfo.uid,
            isGame = isGameApp(appInfo),
          )
      }

      uniqueByPackage.values.sortedBy { it.label.lowercase() }
    }

  suspend fun loadAppIcon(packageName: String): ImageBitmap? {
    iconCache.get(packageName)?.let { return it }
    return withContext(Dispatchers.Default) {
      val drawable =
        runCatching { packageManager.getApplicationIcon(packageName) }.getOrNull()
          ?: return@withContext null
      val bitmap = drawableToBitmap(drawable, iconSizePx)
      val imageBitmap = bitmap.asImageBitmap()
      iconCache.put(packageName, imageBitmap)
      imageBitmap
    }
  }

  private fun isGameApp(appInfo: ApplicationInfo): Boolean {
    if (appInfo.category == ApplicationInfo.CATEGORY_GAME) return true
    @Suppress("DEPRECATION")
    return (appInfo.flags and ApplicationInfo.FLAG_IS_GAME) != 0
  }

  private fun drawableToBitmap(drawable: Drawable, targetPx: Int): Bitmap {
    if (
      drawable is BitmapDrawable &&
        drawable.bitmap != null &&
        drawable.bitmap.width <= targetPx * 2 &&
        drawable.bitmap.height <= targetPx * 2
    ) {
      return drawable.bitmap
    }
    val bitmap = Bitmap.createBitmap(targetPx, targetPx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    drawable.setBounds(0, 0, canvas.width, canvas.height)
    drawable.draw(canvas)
    return bitmap
  }
}
