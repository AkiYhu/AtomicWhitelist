package io.github.akiyhu.atomicwhitelist.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.service.media.MediaBrowserService
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.util.Locale

/**
 * Loads installed launchable apps and tags media-likely candidates using
 * MediaBrowserService / MediaButtonReceiver declarations, system category and
 * name/package keywords. Icons are rasterised once to small ImageBitmaps.
 */
object AppScanner {
    private const val MODULE_PKG = "io.github.akiyhu.atomicwhitelist"
    private const val HOST_PKG = "com.vivo.musicwidgetmix"

    private val MEDIA_KEYWORDS = listOf(
        "music", "player", "audio", "radio", "podcast", "sound", "listen",
        "tingting", "spotify", "poweramp", "foobar", "musicolet", "hiby",
        "neutron", "symfonium", "plexamp", "tidal", "qobuz", "deezer", "soundcloud",
        "youtube", "bilibili", "missevan", "bodian", "kuwo", "kugou",
        "qqmusic", "cloudmusic", "ximalaya", "ltds", "lxmusic", "namida",
        "gramophone", "auxio", "metrolist", "innertune", "rimusic", "meilox",
        "音乐", "听书", "电台", "播客", "音频", "播放", "椒盐", "落雪", "汽水", "海贝", "唱"
    )

    fun scanApps(context: Context, selectedPkgs: Set<String>): List<AppEntry> {
        val pm = context.packageManager
        val mediaPkgs = HashSet<String>()

        runCatching {
            val browserIntent = Intent(MediaBrowserService.SERVICE_INTERFACE)
            val services = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentServices(browserIntent, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentServices(browserIntent, 0)
            }
            services.forEach { it.serviceInfo?.packageName?.let(mediaPkgs::add) }
        }

        val apps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getInstalledApplications(0)
        }

        val installed = LinkedHashMap<String, AppEntry>(apps.size)
        for (info in apps) {
            val pkg = info.packageName
            if (pkg == MODULE_PKG || pkg == HOST_PKG) continue
            if (pm.getLaunchIntentForPackage(pkg) == null) continue

            val label = runCatching { pm.getApplicationLabel(info).toString() }
                .getOrDefault(pkg).ifBlank { pkg }
            val isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val lowerPkg = pkg.lowercase(Locale.ROOT)
            val lowerLabel = label.lowercase(Locale.ROOT)
            val keyword = MEDIA_KEYWORDS.any { kw -> lowerPkg.contains(kw) || lowerLabel.contains(kw) }
            val saltPlayer = pkg == "com.salt.music"
            val mediaLikely = mediaPkgs.contains(pkg) || keyword || saltPlayer

            val icon = runCatching { drawableToImageBitmap(pm.getApplicationIcon(info), 96) }.getOrNull()
            installed[pkg] = AppEntry(pkg, label, mediaLikely, isSystem, true, icon)
        }

        for (pkg in selectedPkgs) {
            if (!installed.containsKey(pkg)) {
                installed[pkg] = AppEntry(pkg, pkg, true, false, false, null)
            }
        }

        return installed.values.sortedWith(
            compareByDescending<AppEntry> { selectedPkgs.contains(it.packageName) }
                .thenByDescending { it.isMediaLikely && !it.isSystemApp }
                .thenByDescending { it.isMediaLikely }
                .thenBy { it.isSystemApp }
                .thenBy { it.label.lowercase(Locale.ROOT) }
        )
    }

    private fun drawableToImageBitmap(drawable: Drawable, sizePx: Int): ImageBitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            val bmp = drawable.bitmap
            if (bmp.width <= sizePx && bmp.height <= sizePx) return bmp.asImageBitmap()
            return Bitmap.createScaledBitmap(bmp, sizePx, sizePx, true).asImageBitmap()
        }
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(canvas)
        return bitmap.asImageBitmap()
    }
}
