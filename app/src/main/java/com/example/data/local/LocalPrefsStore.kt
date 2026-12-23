package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.crypto.CryptoManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.cipherDataStore by preferencesDataStore(name = "cipherchat_local_prefs")

data class LocalAppearanceState(
    val themeMode: String = "DARK",
    val amoledBlack: Boolean = false,
    val accentPalette: String = "EMERALD",
    val bubbleRadiusDp: Int = 18,
    val fontScale: Float = 1.0f,
    val compactMode: Boolean = false,
    val wallpaperStyle: String = "TOPO",
    val showSafetyBadges: Boolean = true,
    val screenshotBlock: Boolean = false,
    val appLockEnabled: Boolean = false,
    val hasPin: Boolean = false
)

class LocalPrefsStore(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val AMOLED_BLACK = booleanPreferencesKey("amoled_black")
        val ACCENT_PALETTE = stringPreferencesKey("accent_palette")
        val BUBBLE_RADIUS = intPreferencesKey("bubble_radius_dp")
        val FONT_SCALE = doublePreferencesKey("font_scale")
        val COMPACT_MODE = booleanPreferencesKey("compact_mode")
        val WALLPAPER_STYLE = stringPreferencesKey("wallpaper_style")
        val SAFETY_BADGES = booleanPreferencesKey("show_safety_badges")
        val SCREENSHOT_BLOCK = booleanPreferencesKey("screenshot_block_opt_in")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val PIN_HASH = stringPreferencesKey("pin_hash")
    }

    val state: Flow<LocalAppearanceState> = context.cipherDataStore.data.map { p ->
        LocalAppearanceState(
            themeMode = p[Keys.THEME_MODE] ?: "DARK",
            amoledBlack = p[Keys.AMOLED_BLACK] ?: false,
            accentPalette = p[Keys.ACCENT_PALETTE] ?: "EMERALD",
            bubbleRadiusDp = (p[Keys.BUBBLE_RADIUS] ?: 18).coerceIn(4, 28),
            fontScale = (p[Keys.FONT_SCALE] ?: 1.0).toFloat().coerceIn(0.85f, 1.35f),
            compactMode = p[Keys.COMPACT_MODE] ?: false,
            wallpaperStyle = p[Keys.WALLPAPER_STYLE] ?: "TOPO",
            showSafetyBadges = p[Keys.SAFETY_BADGES] ?: true,
            screenshotBlock = p[Keys.SCREENSHOT_BLOCK] ?: false,
            appLockEnabled = p[Keys.APP_LOCK_ENABLED] ?: false,
            hasPin = !p[Keys.PIN_HASH].isNullOrBlank()
        )
    }

    suspend fun saveAppearance(
        themeMode: String,
        amoledBlack: Boolean,
        accentPalette: String,
        bubbleRadiusDp: Int,
        fontScale: Float,
        compactMode: Boolean,
        wallpaperStyle: String,
        showSafetyBadges: Boolean
    ) {
        context.cipherDataStore.edit { p ->
            p[Keys.THEME_MODE] = themeMode
            p[Keys.AMOLED_BLACK] = amoledBlack
            p[Keys.ACCENT_PALETTE] = accentPalette
            p[Keys.BUBBLE_RADIUS] = bubbleRadiusDp.coerceIn(4, 28)
            p[Keys.FONT_SCALE] = fontScale.toDouble().coerceIn(0.85, 1.35)
            p[Keys.COMPACT_MODE] = compactMode
            p[Keys.WALLPAPER_STYLE] = wallpaperStyle
            p[Keys.SAFETY_BADGES] = showSafetyBadges
        }
    }

    suspend fun saveScreenshotBlock(enabled: Boolean) {
        context.cipherDataStore.edit { it[Keys.SCREENSHOT_BLOCK] = enabled }
    }

    suspend fun saveAppLock(enabled: Boolean, pin: String? = null) {
        context.cipherDataStore.edit { p ->
            p[Keys.APP_LOCK_ENABLED] = enabled
            if (!pin.isNullOrBlank()) {
                p[Keys.PIN_HASH] = CryptoManager.hashPinSha256(pin)
            }
        }
    }

    suspend fun verifyPin(pin: String): Boolean {
        val stored = context.cipherDataStore.data.first()[Keys.PIN_HASH] ?: return false
        return stored == CryptoManager.hashPinSha256(pin)
    }
}
