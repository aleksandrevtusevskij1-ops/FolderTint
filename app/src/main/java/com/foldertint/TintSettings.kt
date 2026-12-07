package com.foldertint

import android.content.Context
import android.content.SharedPreferences

/**
 * Settings live in the module app's own SharedPreferences. The launcher process reads them
 * through [ConfigProvider] (see FolderHook), with XSharedPreferences as a fallback.
 */
object TintSettings {
    const val PREFS_NAME = "settings"
    const val KEY_ENABLED = "enabled"
    const val KEY_COLOR = "color"   // 0xRRGGBB
    const val KEY_ALPHA = "alpha"   // 0..100 (%)
    const val AUTHORITY = "com.foldertint.config"

    data class Values(val enabled: Boolean, val color: Int, val alpha: Int) {
        fun argb(): Int = ((alpha * 255 / 100) shl 24) or (color and 0xFFFFFF)
    }

    val DEFAULT = Values(enabled = false, color = 0x000000, alpha = 40)

    @Suppress("DEPRECATION", "WorldReadableFiles")
    private fun prefs(ctx: Context): SharedPreferences = try {
        // world readable lets XSharedPreferences read it; supported by LSPosed-like frameworks
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_WORLD_READABLE)
    } catch (e: SecurityException) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun load(ctx: Context): Values {
        val p = prefs(ctx)
        return Values(
            enabled = p.getBoolean(KEY_ENABLED, DEFAULT.enabled),
            color = p.getInt(KEY_COLOR, DEFAULT.color) and 0xFFFFFF,
            alpha = p.getInt(KEY_ALPHA, DEFAULT.alpha).coerceIn(0, 100)
        )
    }

    fun save(ctx: Context, v: Values) {
        prefs(ctx).edit()
            .putBoolean(KEY_ENABLED, v.enabled)
            .putInt(KEY_COLOR, v.color and 0xFFFFFF)
            .putInt(KEY_ALPHA, v.alpha.coerceIn(0, 100))
            .apply()
    }
}
