package dev.russell.audiolimit.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import java.util.concurrent.ConcurrentHashMap

data class AppEntry(val packageName: String, val label: String)

/** Labels and icons for installed apps, cached in memory until the app is installed, updated or removed. */
class AppCatalog(private val context: Context) {
    private val pm = context.packageManager
    private val labels = ConcurrentHashMap<String, String>()
    private val icons = ConcurrentHashMap<String, Bitmap>()

    init {
        // The process lives as long as the notification listener, so without this a renamed or reinstalled
        // app (or one looked up before it was installed, cached as its package name) would stay stale until reboot.
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addDataScheme("package")
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val pkg = intent.data?.schemeSpecificPart ?: return
                labels.remove(pkg)
                icons.remove(pkg)
            }
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    /** The app's label, or its package name if it's not installed. */
    fun label(pkg: String): String = labels.getOrPut(pkg) {
        try {
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            pkg
        }
    }

    /** The icon if [icon] has already loaded it, without touching the package manager. */
    fun cachedIcon(pkg: String): Bitmap? = icons[pkg]

    /** Loads from the package manager on a cache miss, so call it off the main thread. */
    fun icon(pkg: String): Bitmap? = icons[pkg] ?: try {
        pm.getApplicationIcon(pkg).toBitmap(width = ICON_PX, height = ICON_PX).also { icons[pkg] = it }
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    /** Apps with a launcher entry, excluding this one, sorted by label. */
    fun launchableApps(): List<AppEntry> =
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it != context.packageName }
            .map { AppEntry(it, label(it)) }
            .sortedBy { it.label.lowercase() }

    private companion object {
        const val ICON_PX = 96
    }
}
