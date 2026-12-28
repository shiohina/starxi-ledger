package com.starxi.meowledger.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class LedgerSettings(
    val autoNotificationEnabled: Boolean = true,
    val autoAccessibilityEnabled: Boolean = true,
    val autoEntryMode: AutoEntryMode = AutoEntryMode.SILENT_NOTIFY,
    val animeCompanionMode: Boolean = true,
    val monthlyBudgetCents: Long = 200_000L,
    val ignoreZeroAmount: Boolean = true,
    val ignoreInternalTransfer: Boolean = true,
    val dedupWindowSeconds: Int = 15,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val skin: CustomSkinConfig = CustomSkinConfig(),
    val voice: VoiceConfig = VoiceConfig()
)

class UserPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("star_xi_prefs", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<LedgerSettings> = _settings.asStateFlow()

    private fun load(): LedgerSettings {
        val modeName = prefs.getString(KEY_ENTRY_MODE, AutoEntryMode.SILENT_NOTIFY.name)
        val entryMode = runCatching { AutoEntryMode.valueOf(modeName ?: "") }
            .getOrDefault(AutoEntryMode.SILENT_NOTIFY)
        val themeName = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)
        val themeMode = runCatching { ThemeMode.valueOf(themeName ?: "") }
            .getOrDefault(ThemeMode.SYSTEM)

        val skin = CustomSkinConfig(
            presetId = prefs.getString(KEY_SKIN_PRESET, SkinPreset.STARLIGHT_XI.id)
                ?: SkinPreset.STARLIGHT_XI.id,
            useCustomColors = prefs.getBoolean(KEY_SKIN_CUSTOM_COLORS, false),
            customPrimaryHex = prefs.getLong(KEY_SKIN_PRIMARY, SkinPreset.STARLIGHT_XI.primaryHex),
            customExpenseHex = prefs.getLong(KEY_SKIN_EXPENSE, SkinPreset.STARLIGHT_XI.expenseHex),
            customIncomeHex = prefs.getLong(KEY_SKIN_INCOME, SkinPreset.STARLIGHT_XI.incomeHex),
            customLightBgHex = prefs.getLong(KEY_SKIN_LIGHT_BG, SkinPreset.STARLIGHT_XI.lightBgHex),
            customDarkBgHex = prefs.getLong(KEY_SKIN_DARK_BG, SkinPreset.STARLIGHT_XI.darkBgHex),
            wallpaperPath = prefs.getString(KEY_SKIN_WALLPAPER, "") ?: "",
            wallpaperAlpha = prefs.getFloat(KEY_SKIN_WALLPAPER_ALPHA, 0.22f),
            customAvatarPath = prefs.getString(KEY_SKIN_AVATAR, "") ?: "",
            companionName = prefs.getString(KEY_COMPANION_NAME, "汐") ?: "汐",
            userTitle = prefs.getString(KEY_USER_TITLE, "主人") ?: "主人"
        )

        val voice = VoiceConfig(
            ttsEnabled = prefs.getBoolean(KEY_VOICE_TTS, false),
            ttsPitch = prefs.getFloat(KEY_VOICE_PITCH, 1.15f),
            ttsSpeed = prefs.getFloat(KEY_VOICE_SPEED, 1.05f),
            customExpenseAudioPath = prefs.getString(KEY_VOICE_EXPENSE_AUDIO, "") ?: "",
            customIncomeAudioPath = prefs.getString(KEY_VOICE_INCOME_AUDIO, "") ?: "",
            customBudgetAlertAudioPath = prefs.getString(KEY_VOICE_ALERT_AUDIO, "") ?: ""
        )

        return LedgerSettings(
            autoNotificationEnabled = prefs.getBoolean(KEY_AUTO_NOTIF, true),
            autoAccessibilityEnabled = prefs.getBoolean(KEY_AUTO_ACCESS, true),
            autoEntryMode = entryMode,
            animeCompanionMode = prefs.getBoolean(KEY_ANIME_MODE, true),
            monthlyBudgetCents = prefs.getLong(KEY_MONTHLY_BUDGET, 200_000L),
            ignoreZeroAmount = prefs.getBoolean(KEY_IGNORE_ZERO, true),
            ignoreInternalTransfer = prefs.getBoolean(KEY_IGNORE_INTERNAL, true),
            dedupWindowSeconds = prefs.getInt(KEY_DEDUP_SEC, 15),
            themeMode = themeMode,
            skin = skin,
            voice = voice
        )
    }

    fun update(transform: (LedgerSettings) -> LedgerSettings) {
        val next = transform(_settings.value)
        save(next)
        _settings.value = next
    }

    private fun save(s: LedgerSettings) {
        prefs.edit()
            .putBoolean(KEY_AUTO_NOTIF, s.autoNotificationEnabled)
            .putBoolean(KEY_AUTO_ACCESS, s.autoAccessibilityEnabled)
            .putString(KEY_ENTRY_MODE, s.autoEntryMode.name)
            .putBoolean(KEY_ANIME_MODE, s.animeCompanionMode)
            .putLong(KEY_MONTHLY_BUDGET, s.monthlyBudgetCents)
            .putBoolean(KEY_IGNORE_ZERO, s.ignoreZeroAmount)
            .putBoolean(KEY_IGNORE_INTERNAL, s.ignoreInternalTransfer)
            .putInt(KEY_DEDUP_SEC, s.dedupWindowSeconds)
            .putString(KEY_THEME_MODE, s.themeMode.name)
            .putString(KEY_SKIN_PRESET, s.skin.presetId)
            .putBoolean(KEY_SKIN_CUSTOM_COLORS, s.skin.useCustomColors)
            .putLong(KEY_SKIN_PRIMARY, s.skin.customPrimaryHex)
            .putLong(KEY_SKIN_EXPENSE, s.skin.customExpenseHex)
            .putLong(KEY_SKIN_INCOME, s.skin.customIncomeHex)
            .putLong(KEY_SKIN_LIGHT_BG, s.skin.customLightBgHex)
            .putLong(KEY_SKIN_DARK_BG, s.skin.customDarkBgHex)
            .putString(KEY_SKIN_WALLPAPER, s.skin.wallpaperPath)
            .putFloat(KEY_SKIN_WALLPAPER_ALPHA, s.skin.wallpaperAlpha)
            .putString(KEY_SKIN_AVATAR, s.skin.customAvatarPath)
            .putString(KEY_COMPANION_NAME, s.skin.companionName)
            .putString(KEY_USER_TITLE, s.skin.userTitle)
            .putBoolean(KEY_VOICE_TTS, s.voice.ttsEnabled)
            .putFloat(KEY_VOICE_PITCH, s.voice.ttsPitch)
            .putFloat(KEY_VOICE_SPEED, s.voice.ttsSpeed)
            .putString(KEY_VOICE_EXPENSE_AUDIO, s.voice.customExpenseAudioPath)
            .putString(KEY_VOICE_INCOME_AUDIO, s.voice.customIncomeAudioPath)
            .putString(KEY_VOICE_ALERT_AUDIO, s.voice.customBudgetAlertAudioPath)
            .apply()
    }

    companion object {
        private const val KEY_AUTO_NOTIF = "auto_notif"
        private const val KEY_AUTO_ACCESS = "auto_access"
        private const val KEY_ENTRY_MODE = "entry_mode"
        private const val KEY_ANIME_MODE = "anime_mode"
        private const val KEY_MONTHLY_BUDGET = "monthly_budget_cents"
        private const val KEY_IGNORE_ZERO = "ignore_zero"
        private const val KEY_IGNORE_INTERNAL = "ignore_internal"
        private const val KEY_DEDUP_SEC = "dedup_sec"
        private const val KEY_THEME_MODE = "theme_mode"

        private const val KEY_SKIN_PRESET = "skin_preset"
        private const val KEY_SKIN_CUSTOM_COLORS = "skin_custom_colors"
        private const val KEY_SKIN_PRIMARY = "skin_primary"
        private const val KEY_SKIN_EXPENSE = "skin_expense"
        private const val KEY_SKIN_INCOME = "skin_income"
        private const val KEY_SKIN_LIGHT_BG = "skin_light_bg"
        private const val KEY_SKIN_DARK_BG = "skin_dark_bg"
        private const val KEY_SKIN_WALLPAPER = "skin_wallpaper"
        private const val KEY_SKIN_WALLPAPER_ALPHA = "skin_wallpaper_alpha"
        private const val KEY_SKIN_AVATAR = "skin_avatar"
        private const val KEY_COMPANION_NAME = "companion_name"
        private const val KEY_USER_TITLE = "user_title"

        private const val KEY_VOICE_TTS = "voice_tts"
        private const val KEY_VOICE_PITCH = "voice_pitch"
        private const val KEY_VOICE_SPEED = "voice_speed"
        private const val KEY_VOICE_EXPENSE_AUDIO = "voice_expense_audio"
        private const val KEY_VOICE_INCOME_AUDIO = "voice_income_audio"
        private const val KEY_VOICE_ALERT_AUDIO = "voice_alert_audio"
    }
}
