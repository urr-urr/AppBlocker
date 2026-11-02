package io.github.urrurr.appblocker.apps

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.telecom.TelecomManager
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class AppEntry(
    val packageName: String,
    val label: String,
    val isSystem: Boolean,
)

/** Installed apps, their labels and icons. */
class AppCatalog(private val context: Context) {
    private val pm: PackageManager = context.packageManager
    private val labels = ConcurrentHashMap<String, String>()
    private val icons = object : LruCache<String, ImageBitmap>(200) {}
    private val _apps = MutableStateFlow<List<AppEntry>>(emptyList())

    /** Apps with a launcher entry, sorted by label. */
    val apps: StateFlow<List<AppEntry>> = _apps.asStateFlow()

    suspend fun refresh() = withContext(Dispatchers.IO) {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val own = context.packageName
        val collator = Collator.getInstance(Locale.getDefault())
        val list = pm.queryIntentActivities(intent, 0)
            .map { it.activityInfo.applicationInfo }
            .distinctBy { it.packageName }
            .filter { it.packageName != own }
            .map { info ->
                val label = info.loadLabel(pm).toString()
                labels[info.packageName] = label
                AppEntry(info.packageName, label, info.flags and ApplicationInfo.FLAG_SYSTEM != 0)
            }
            .sortedWith { a, b -> collator.compare(a.label, b.label) }
        _apps.value = list
    }

    fun label(pkg: String): String = labels[pkg] ?: runCatching {
        pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString()
    }.getOrElse { pkg.substringAfterLast('.') .replaceFirstChar { it.uppercase() } }.also { labels[pkg] = it }

    fun isInstalled(pkg: String): Boolean = runCatching { pm.getApplicationInfo(pkg, 0); true }.getOrDefault(false)

    fun icon(pkg: String): ImageBitmap? {
        icons.get(pkg)?.let { return it }
        val drawable = runCatching { pm.getApplicationIcon(pkg) }.getOrNull() ?: return null
        val bmp = drawable.toBitmap(96).asImageBitmap()
        icons.put(pkg, bmp)
        return bmp
    }

    /** Packages of installed home screen apps (launchers). */
    fun launcherPackages(): Set<String> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return pm.queryIntentActivities(intent, 0).map { it.activityInfo.packageName }.toSet()
    }

    /** The default dialer, so it can never be blocked (emergency calls). */
    private fun dialerPackage(): String? =
        runCatching { context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage }.getOrNull()

    /**
     * Packages that must never be blocked: this app, launchers, system UI, phone, settings and
     * the installer. Blocking these could lock the user out of the device.
     */
    val protectedPackages: Set<String> by lazy {
        buildSet {
            add(context.packageName)
            addAll(launcherPackages())
            dialerPackage()?.let(::add)
            addAll(
                listOf(
                    "com.android.systemui", "com.android.settings", "com.android.phone",
                    "com.android.dialer", "com.google.android.dialer", "com.android.server.telecom",
                    "com.android.emergency", "com.android.permissioncontroller",
                    "com.google.android.permissioncontroller", "com.android.packageinstaller",
                    "com.google.android.packageinstaller", "android",
                )
            )
        }
    }

    fun isProtected(pkg: String) = pkg in protectedPackages

    private fun Drawable.toBitmap(size: Int): Bitmap {
        if (this is BitmapDrawable && bitmap != null) {
            return Bitmap.createScaledBitmap(bitmap, size, size, true)
        }
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        setBounds(0, 0, size, size)
        draw(canvas)
        return bmp
    }
}
