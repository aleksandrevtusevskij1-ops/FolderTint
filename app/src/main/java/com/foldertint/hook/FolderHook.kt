package com.foldertint.hook

import android.content.Context
import android.net.Uri
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.drawable.Drawable
import com.foldertint.TintSettings
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XSharedPreferences
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage
import java.util.WeakHashMap

/**
 * Recolours the background of the closed home screen folder in the Tecno/Infinix (HiOS) launcher.
 *
 * TrFolderPreviewBackground.mBackground is either a plain filled shape (a Drawable with its own Paint)
 * or a theme drawable (nine patch / bitmap). The first is recoloured through its Paint,
 * the second through a colour filter that keeps the shape and replaces the colour.
 */
class FolderHook : IXposedHookLoadPackage {

    private val appliedArgb = WeakHashMap<Drawable, Int>()
    private val paintFieldCache = HashMap<Class<*>, java.lang.reflect.Field?>()

    @Volatile private var cached: TintSettings.Values = TintSettings.DEFAULT
    @Volatile private var cachedAt = 0L

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        val cls = XposedHelpers.findClassIfExists(TARGET, lpparam.classLoader) ?: return

        val callback = object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                try {
                    apply(param.thisObject)
                } catch (t: Throwable) {
                    XposedBridge.log("$TAG error: $t")
                }
            }
        }
        XposedBridge.hookAllMethods(cls, "drawBackground", callback)
        XposedBridge.hookAllMethods(cls, "drawBackgroundOnly", callback)
        XposedBridge.log("$TAG hooked $TARGET in ${lpparam.packageName}")
    }

    private var xPrefs: XSharedPreferences? = null
    private var loggedChannel = false

    private fun readSettings(ctx: Context): TintSettings.Values? {
        // 1) ask the module app through its content provider
        try {
            ctx.contentResolver.query(URI, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    logChannel("provider")
                    return TintSettings.Values(
                        enabled = c.getInt(0) == 1,
                        color = c.getInt(1) and 0xFFFFFF,
                        alpha = c.getInt(2).coerceIn(0, 100)
                    )
                }
            }
        } catch (t: Throwable) {
            if (!loggedChannel) XposedBridge.log("$TAG provider unavailable: $t")
        }
        // 2) fallback: shared preferences file of the module
        try {
            val xp = xPrefs ?: XSharedPreferences("com.foldertint", TintSettings.PREFS_NAME).also { xPrefs = it }
            xp.reload()
            if (xp.file.canRead()) {
                logChannel("xprefs")
                return TintSettings.Values(
                    enabled = xp.getBoolean(TintSettings.KEY_ENABLED, false),
                    color = xp.getInt(TintSettings.KEY_COLOR, TintSettings.DEFAULT.color) and 0xFFFFFF,
                    alpha = xp.getInt(TintSettings.KEY_ALPHA, TintSettings.DEFAULT.alpha).coerceIn(0, 100)
                )
            }
        } catch (t: Throwable) {
            if (!loggedChannel) XposedBridge.log("$TAG xprefs unavailable: $t")
        }
        return null
    }

    private fun logChannel(name: String) {
        if (!loggedChannel) {
            loggedChannel = true
            XposedBridge.log("$TAG settings are read through $name")
        }
    }

    private fun settings(ctx: Context): TintSettings.Values {
        val now = System.currentTimeMillis()
        if (now - cachedAt > 1000) {
            cachedAt = now
            readSettings(ctx)?.let { cached = it }
        }
        return cached
    }

    private fun apply(bg: Any) {
        val d = XposedHelpers.getObjectField(bg, "mBackground") as? Drawable ?: return
        val ctx = XposedHelpers.getObjectField(bg, "mContext") as? Context ?: return
        val v = settings(ctx)
        val paint = findPaint(d)

        if (!v.enabled) {
            if (appliedArgb.remove(d) != null) restore(bg, d, paint)
            return
        }

        val argb = v.argb()
        if (appliedArgb[d] == argb && paint == null) return // colour filter already set
        if (paint != null) {
            paint.color = argb
        } else {
            d.mutate()
            d.setColorFilter(PorterDuffColorFilter(argb, PorterDuff.Mode.SRC_IN))
        }
        appliedArgb[d] = argb
    }

    private fun restore(bg: Any, d: Drawable, paint: Paint?) {
        if (paint != null) {
            // let the launcher compute its own colour again
            try {
                XposedHelpers.callMethod(bg, "onUpdateColor")
            } catch (t: Throwable) {
                XposedBridge.log("$TAG restore failed: $t")
            }
        } else {
            d.setColorFilter(null)
        }
    }

    private fun findPaint(d: Drawable): Paint? {
        val field = paintFieldCache.getOrPut(d.javaClass) {
            var c: Class<*>? = d.javaClass
            var found: java.lang.reflect.Field? = null
            while (c != null && c != Drawable::class.java && c != Any::class.java) {
                found = c.declaredFields.firstOrNull { it.type == Paint::class.java }
                if (found != null) {
                    found.isAccessible = true
                    break
                }
                c = c.superclass
            }
            found
        }
        return field?.get(d) as? Paint
    }

    companion object {
        private const val TAG = "[FolderTint]"
        private val URI: Uri = Uri.parse("content://${TintSettings.AUTHORITY}/settings")
        private const val TARGET = "com.android.launcher3.folder.TrFolderPreviewBackground"
    }
}
