package com.foldertint

import android.content.ContentResolver
import android.provider.Settings

/**
 * Settings are stored in Settings.System so the launcher process can read them without any root tricks.
 * Writing needs the "Modify system settings" permission for this app.
 */
object TintSettings {
    const val KEY_ENABLED = "foldertint_enabled"
    const val KEY_COLOR = "foldertint_color"   // 0xRRGGBB
    const val KEY_ALPHA = "foldertint_alpha"   // 0..100 (%)

    data class Values(val enabled: Boolean, val color: Int, val alpha: Int) {
        fun argb(): Int = ((alpha * 255 / 100) shl 24) or (color and 0xFFFFFF)
    }

    val DEFAULT = Values(enabled = false, color = 0x000000, alpha = 40)

    fun read(cr: ContentResolver): Values = Values(
        enabled = Settings.System.getInt(cr, KEY_ENABLED, 0) == 1,
        color = Settings.System.getInt(cr, KEY_COLOR, DEFAULT.color) and 0xFFFFFF,
        alpha = Settings.System.getInt(cr, KEY_ALPHA, DEFAULT.alpha).coerceIn(0, 100)
    )

    /** @return false when the app has no permission to write system settings */
    fun write(cr: ContentResolver, v: Values): Boolean = try {
        Settings.System.putInt(cr, KEY_ENABLED, if (v.enabled) 1 else 0)
        Settings.System.putInt(cr, KEY_COLOR, v.color and 0xFFFFFF)
        Settings.System.putInt(cr, KEY_ALPHA, v.alpha.coerceIn(0, 100))
        true
    } catch (e: SecurityException) {
        false
    }
}
