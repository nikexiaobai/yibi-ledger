package com.yibi.ledger.data

import android.content.Context
import com.yibi.ledger.domain.AppIconStyle
import com.yibi.ledger.domain.AppSettings
import com.yibi.ledger.domain.FontScaleLimits
import com.yibi.ledger.domain.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

class SettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun load(): AppSettings {
        val rawScale = prefs.getFloat(KEY_FONT_SCALE, 1.0f)
        val safeScale = if (rawScale.isFinite()) rawScale.coerceIn(FontScaleLimits.MIN, FontScaleLimits.MAX) else 1.0f
        return AppSettings(
            fontScale = safeScale,
            themeMode = ThemeMode.fromKey(prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.key)),
            monthlyBudgetCents = prefs.getLong(KEY_MONTHLY_BUDGET, 0L).coerceAtLeast(0L),
            iconStyle = AppIconStyle.fromKey(prefs.getString(KEY_ICON_STYLE, AppIconStyle.CINNABAR.key)),
        )
    }

    fun setFontScale(value: Float) {
        if (!value.isFinite()) return
        val clamped = value.coerceIn(FontScaleLimits.MIN, FontScaleLimits.MAX)
        val rounded = (clamped * 100f).roundToInt() / 100f
        prefs.edit().putFloat(KEY_FONT_SCALE, rounded).apply()
        _settings.value = _settings.value.copy(fontScale = rounded)
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.key).apply()
        _settings.value = _settings.value.copy(themeMode = mode)
    }

    fun setMonthlyBudget(cents: Long) {
        val safe = cents.coerceAtLeast(0L)
        prefs.edit().putLong(KEY_MONTHLY_BUDGET, safe).apply()
        _settings.value = _settings.value.copy(monthlyBudgetCents = safe)
    }

    fun setIconStyle(style: AppIconStyle) {
        prefs.edit().putString(KEY_ICON_STYLE, style.key).apply()
        _settings.value = _settings.value.copy(iconStyle = style)
    }

    fun resetAll() {
        prefs.edit().clear().apply()
        _settings.value = AppSettings()
    }

    companion object {
        private const val PREFS_NAME = "yibi_settings"
        private const val KEY_FONT_SCALE = "font_scale"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_MONTHLY_BUDGET = "monthly_budget_cents"
        private const val KEY_ICON_STYLE = "icon_style"
    }
}