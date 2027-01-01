package com.starxi.meowledger.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class LedgerSettings(
    val autoNotificationEnabled: Boolean = true,
    val autoAccessibilityEnabled: Boolean = true,
    val autoCmbFallbackEnabled: Boolean = true,
    val autoEntryMode: AutoEntryMode = AutoEntryMode.SILENT_NOTIFY,
    val animeCompanionMode: Boolean = true,
    val monthlyBudgetCents: Long = 200_000L,
    val ignoreZeroAmount: Boolean = true,
    val ignoreInternalTransfer: Boolean = true,
    val dedupWindowSeconds: Int = 60,
    val firstEnabledAtMillis: Long = 0L,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val keepAliveForegroundEnabled: Boolean = true,
    val permissionGuideCompleted: Boolean = false,
    val diagnosticLogEnabled: Boolean = false,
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

        val rawWallpaperPath = prefs.getString(KEY_SKIN_WALLPAPER, "") ?: ""
        var loadedWallpaperAlpha = prefs.getFloat(KEY_SKIN_WALLPAPER_ALPHA, 0.72f)
        var loadedCardAlpha = prefs.getFloat(KEY_SKIN_CARD_ALPHA, 0.72f)
        var loadedWallpaperBlur = prefs.getFloat(KEY_SKIN_WALLPAPER_BLUR, 0f)

        // One-time v1.3.1 migration: lift legacy hazy wallpaper defaults so existing uploaded wallpapers become clearly visible
        if (!prefs.getBoolean(KEY_SKIN_CLARITY_MIGRATED_V131, false)) {
            val editor = prefs.edit().putBoolean(KEY_SKIN_CLARITY_MIGRATED_V131, true)
            if (rawWallpaperPath.isNotBlank()) {
                if (loadedWallpaperAlpha <= 0.30f) {
                    loadedWallpaperAlpha = 0.75f
                    editor.putFloat(KEY_SKIN_WALLPAPER_ALPHA, loadedWallpaperAlpha)
                }
                if (loadedWallpaperBlur >= 3.5f) {
                    loadedWallpaperBlur = 0f
                    editor.putFloat(KEY_SKIN_WALLPAPER_BLUR, loadedWallpaperBlur)
                }
                if (loadedCardAlpha >= 0.82f) {
                    loadedCardAlpha = 0.65f
                    editor.putFloat(KEY_SKIN_CARD_ALPHA, loadedCardAlpha)
                }
            }
            editor.apply()
        }

        val skin = CustomSkinConfig(
            presetId = prefs.getString(KEY_SKIN_PRESET, SkinPreset.STARLIGHT_XI.id)
                ?: SkinPreset.STARLIGHT_XI.id,
            useCustomColors = prefs.getBoolean(KEY_SKIN_CUSTOM_COLORS, false),
            customPrimaryHex = prefs.getLong(KEY_SKIN_PRIMARY, SkinPreset.STARLIGHT_XI.primaryHex),
            customExpenseHex = prefs.getLong(KEY_SKIN_EXPENSE, SkinPreset.STARLIGHT_XI.expenseHex),
            customIncomeHex = prefs.getLong(KEY_SKIN_INCOME, SkinPreset.STARLIGHT_XI.incomeHex),
            customLightBgHex = prefs.getLong(KEY_SKIN_LIGHT_BG, SkinPreset.STARLIGHT_XI.lightBgHex),
            customDarkBgHex = prefs.getLong(KEY_SKIN_DARK_BG, SkinPreset.STARLIGHT_XI.darkBgHex),
            wallpaperPath = rawWallpaperPath,
            wallpaperAlpha = loadedWallpaperAlpha,
            customAvatarPath = prefs.getString(KEY_SKIN_AVATAR, "") ?: "",
            companionName = prefs.getString(KEY_COMPANION_NAME, "汐") ?: "汐",
            userTitle = prefs.getString(KEY_USER_TITLE, "主人") ?: "主人",
            cardAlpha = loadedCardAlpha,
            cornerRadiusDp = prefs.getInt(KEY_SKIN_CORNER_RADIUS, 22),
            fontScale = prefs.getFloat(KEY_SKIN_FONT_SCALE, 1.0f),
            stardustEnabled = prefs.getBoolean(KEY_SKIN_STARDUST, true),
            wallpaperBlurDp = loadedWallpaperBlur
        )

        val legacyExpense = prefs.getString(KEY_VOICE_EXPENSE_AUDIO, null)
        val legacyIncome = prefs.getString(KEY_VOICE_INCOME_AUDIO, null)
        val legacyAlert = prefs.getString(KEY_VOICE_ALERT_AUDIO, null)

        val voice = VoiceConfig(
            ttsEnabled = prefs.getBoolean(KEY_VOICE_TTS, false),
            voiceName = prefs.getString(KEY_VOICE_NAME, "") ?: "",
            volume = prefs.getFloat(KEY_VOICE_VOLUME, 0.85f),
            ttsPitch = prefs.getFloat(KEY_VOICE_PITCH, 1.15f),
            ttsSpeed = prefs.getFloat(KEY_VOICE_SPEED, 1.05f),
            triggerAuto = prefs.getBoolean(KEY_VOICE_TRIGGER_AUTO, true),
            triggerManual = prefs.getBoolean(KEY_VOICE_TRIGGER_MANUAL, true),
            onlyExpense = prefs.getBoolean(KEY_VOICE_ONLY_EXPENSE, false),
            triggerBudgetAlert = prefs.getBoolean(KEY_VOICE_TRIGGER_BUDGET, true),
            quietHoursEnabled = prefs.getBoolean(KEY_VOICE_QUIET_ENABLED, true),
            quietStartHour = prefs.getInt(KEY_VOICE_QUIET_START, 23),
            quietEndHour = prefs.getInt(KEY_VOICE_QUIET_END, 8),
            templateStyle = prefs.getString(KEY_VOICE_TEMPLATE_STYLE, "catgirl") ?: "catgirl",
            customTemplate = prefs.getString(
                KEY_VOICE_CUSTOM_TEMPLATE,
                "{看板娘}记好啦，{称呼}刚刚{渠道}花了{金额}，分类{分类}喵～"
            ) ?: "{看板娘}记好啦，{称呼}刚刚{渠道}花了{金额}，分类{分类}喵～",
            expenseAudioPaths = readAudioList(KEY_VOICE_EXPENSE_AUDIOS, legacyExpense),
            incomeAudioPaths = readAudioList(KEY_VOICE_INCOME_AUDIOS, legacyIncome),
            budgetAlertAudioPaths = readAudioList(KEY_VOICE_ALERT_AUDIOS, legacyAlert)
        )

        // 一次性清理旧单条音频 key，避免后续切换/恢复时旧路径回流
        if (prefs.contains(KEY_VOICE_EXPENSE_AUDIO) ||
            prefs.contains(KEY_VOICE_INCOME_AUDIO) ||
            prefs.contains(KEY_VOICE_ALERT_AUDIO)
        ) {
            prefs.edit()
                .remove(KEY_VOICE_EXPENSE_AUDIO)
                .remove(KEY_VOICE_INCOME_AUDIO)
                .remove(KEY_VOICE_ALERT_AUDIO)
                .apply()
        }

        val firstEnabledAt = prefs.getLong(KEY_FIRST_ENABLED_AT, 0L).let { existing ->
            if (existing > 0L) existing else {
                val now = System.currentTimeMillis()
                prefs.edit().putLong(KEY_FIRST_ENABLED_AT, now).apply()
                now
            }
        }

        return LedgerSettings(
            autoNotificationEnabled = prefs.getBoolean(KEY_AUTO_NOTIF, true),
            autoAccessibilityEnabled = prefs.getBoolean(KEY_AUTO_ACCESS, true),
            autoCmbFallbackEnabled = prefs.getBoolean(KEY_AUTO_CMB, true),
            autoEntryMode = entryMode,
            animeCompanionMode = prefs.getBoolean(KEY_ANIME_MODE, true),
            monthlyBudgetCents = prefs.getLong(KEY_MONTHLY_BUDGET, 200_000L),
            ignoreZeroAmount = prefs.getBoolean(KEY_IGNORE_ZERO, true),
            ignoreInternalTransfer = prefs.getBoolean(KEY_IGNORE_INTERNAL, true),
            dedupWindowSeconds = prefs.getInt(KEY_DEDUP_SEC, 60).coerceAtLeast(45),
            firstEnabledAtMillis = firstEnabledAt,
            themeMode = themeMode,
            keepAliveForegroundEnabled = prefs.getBoolean(KEY_KEEP_ALIVE_FGS, true),
            permissionGuideCompleted = prefs.getBoolean(KEY_PERMISSION_GUIDE_DONE, false),
            diagnosticLogEnabled = prefs.getBoolean(KEY_DIAG_LOG_ENABLED, false),
            skin = skin,
            voice = voice
        )
    }

    private fun readAudioList(key: String, legacySingle: String?): List<String> {
        val raw = prefs.getString(key, null)
        if (raw != null) {
            val parsed = runCatching {
                val arr = JSONArray(raw)
                val list = ArrayList<String>(arr.length())
                for (i in 0 until arr.length()) {
                    val s = arr.optString(i, "")
                    if (!s.isNullOrBlank()) list.add(s)
                }
                list.toList()
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return if (!legacySingle.isNullOrBlank()) listOf(legacySingle) else emptyList()
    }

    private fun writeAudioList(arr: JSONArray): String = arr.toString()

    private fun toJsonArray(list: List<String>): JSONArray {
        val arr = JSONArray()
        for (item in list) {
            if (item.isNotBlank()) arr.put(item)
        }
        return arr
    }

    fun update(transform: (LedgerSettings) -> LedgerSettings) {
        val next = transform(_settings.value)
        save(next)
        _settings.value = next
    }

    fun getGroupCollectionRecordedCents(collectionKey: String): Long =
        getGroupCollectionWatermark(collectionKey).first

    fun getGroupCollectionWatermark(collectionKey: String): Pair<Long, Long> {
        val raw = prefs.getString(KEY_AA_RECORDED_MAP, null) ?: return 0L to 0L
        return runCatching {
            val root = JSONObject(raw)
            val entry = root.opt(collectionKey) ?: return@runCatching 0L to 0L
            when (entry) {
                is JSONObject -> {
                    val cents = entry.optLong("cents", 0L).coerceAtLeast(0L)
                    val at = entry.optLong("at", 0L).coerceAtLeast(0L)
                    cents to at
                }
                is Number -> entry.toLong().coerceAtLeast(0L) to 0L
                else -> 0L to 0L
            }
        }.getOrDefault(0L to 0L)
    }

    fun saveGroupCollectionRecordedCents(
        collectionKey: String,
        recordedCents: Long,
        updatedAtMillis: Long = System.currentTimeMillis()
    ) {
        val obj = runCatching {
            JSONObject(prefs.getString(KEY_AA_RECORDED_MAP, "{}") ?: "{}")
        }.getOrDefault(JSONObject())
        obj.put(
            collectionKey,
            JSONObject()
                .put("cents", recordedCents.coerceAtLeast(0L))
                .put("at", updatedAtMillis.coerceAtLeast(0L))
        )
        // Keep map bounded to latest 40 collections
        val keys = obj.keys().asSequence().toList()
        if (keys.size > 40) {
            for (oldKey in keys.take(keys.size - 40)) {
                obj.remove(oldKey)
            }
        }
        prefs.edit().putString(KEY_AA_RECORDED_MAP, obj.toString()).apply()
    }

    private fun save(s: LedgerSettings) {
        prefs.edit()
            .putBoolean(KEY_AUTO_NOTIF, s.autoNotificationEnabled)
            .putBoolean(KEY_AUTO_ACCESS, s.autoAccessibilityEnabled)
            .putBoolean(KEY_AUTO_CMB, s.autoCmbFallbackEnabled)
            .putString(KEY_ENTRY_MODE, s.autoEntryMode.name)
            .putBoolean(KEY_ANIME_MODE, s.animeCompanionMode)
            .putLong(KEY_MONTHLY_BUDGET, s.monthlyBudgetCents)
            .putBoolean(KEY_IGNORE_ZERO, s.ignoreZeroAmount)
            .putBoolean(KEY_IGNORE_INTERNAL, s.ignoreInternalTransfer)
            .putInt(KEY_DEDUP_SEC, s.dedupWindowSeconds)
            .putString(KEY_THEME_MODE, s.themeMode.name)
            .putBoolean(KEY_KEEP_ALIVE_FGS, s.keepAliveForegroundEnabled)
            .putBoolean(KEY_PERMISSION_GUIDE_DONE, s.permissionGuideCompleted)
            .putBoolean(KEY_DIAG_LOG_ENABLED, s.diagnosticLogEnabled)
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
            .putFloat(KEY_SKIN_CARD_ALPHA, s.skin.cardAlpha)
            .putInt(KEY_SKIN_CORNER_RADIUS, s.skin.cornerRadiusDp)
            .putFloat(KEY_SKIN_FONT_SCALE, s.skin.fontScale)
            .putBoolean(KEY_SKIN_STARDUST, s.skin.stardustEnabled)
            .putFloat(KEY_SKIN_WALLPAPER_BLUR, s.skin.wallpaperBlurDp)
            .putBoolean(KEY_VOICE_TTS, s.voice.ttsEnabled)
            .putString(KEY_VOICE_NAME, s.voice.voiceName)
            .putFloat(KEY_VOICE_VOLUME, s.voice.volume)
            .putFloat(KEY_VOICE_PITCH, s.voice.ttsPitch)
            .putFloat(KEY_VOICE_SPEED, s.voice.ttsSpeed)
            .putBoolean(KEY_VOICE_TRIGGER_AUTO, s.voice.triggerAuto)
            .putBoolean(KEY_VOICE_TRIGGER_MANUAL, s.voice.triggerManual)
            .putBoolean(KEY_VOICE_ONLY_EXPENSE, s.voice.onlyExpense)
            .putBoolean(KEY_VOICE_TRIGGER_BUDGET, s.voice.triggerBudgetAlert)
            .putBoolean(KEY_VOICE_QUIET_ENABLED, s.voice.quietHoursEnabled)
            .putInt(KEY_VOICE_QUIET_START, s.voice.quietStartHour)
            .putInt(KEY_VOICE_QUIET_END, s.voice.quietEndHour)
            .putString(KEY_VOICE_TEMPLATE_STYLE, s.voice.templateStyle)
            .putString(KEY_VOICE_CUSTOM_TEMPLATE, s.voice.customTemplate)
            .putString(KEY_VOICE_EXPENSE_AUDIOS, writeAudioList(toJsonArray(s.voice.expenseAudioPaths)))
            .putString(KEY_VOICE_INCOME_AUDIOS, writeAudioList(toJsonArray(s.voice.incomeAudioPaths)))
            .putString(KEY_VOICE_ALERT_AUDIOS, writeAudioList(toJsonArray(s.voice.budgetAlertAudioPaths)))
            .remove(KEY_VOICE_EXPENSE_AUDIO)
            .remove(KEY_VOICE_INCOME_AUDIO)
            .remove(KEY_VOICE_ALERT_AUDIO)
            .apply()
    }

    companion object {
        private const val KEY_AUTO_NOTIF = "auto_notif"
        private const val KEY_AUTO_ACCESS = "auto_access"
        private const val KEY_AUTO_CMB = "auto_cmb"
        private const val KEY_ENTRY_MODE = "entry_mode"
        private const val KEY_ANIME_MODE = "anime_mode"
        private const val KEY_MONTHLY_BUDGET = "monthly_budget_cents"
        private const val KEY_IGNORE_ZERO = "ignore_zero"
        private const val KEY_IGNORE_INTERNAL = "ignore_internal"
        private const val KEY_DEDUP_SEC = "dedup_sec"
        private const val KEY_FIRST_ENABLED_AT = "first_enabled_at"
        private const val KEY_AA_RECORDED_MAP = "aa_recorded_map"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_KEEP_ALIVE_FGS = "keep_alive_fgs"
        private const val KEY_PERMISSION_GUIDE_DONE = "permission_guide_done"
        private const val KEY_DIAG_LOG_ENABLED = "diag_log_enabled"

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
        private const val KEY_SKIN_CARD_ALPHA = "skin_card_alpha"
        private const val KEY_SKIN_CORNER_RADIUS = "skin_corner_radius"
        private const val KEY_SKIN_FONT_SCALE = "skin_font_scale"
        private const val KEY_SKIN_STARDUST = "skin_stardust"
        private const val KEY_SKIN_WALLPAPER_BLUR = "skin_wallpaper_blur"
        private const val KEY_SKIN_CLARITY_MIGRATED_V131 = "skin_clarity_migrated_v131"

        private const val KEY_VOICE_TTS = "voice_tts"
        private const val KEY_VOICE_NAME = "voice_name"
        private const val KEY_VOICE_VOLUME = "voice_volume"
        private const val KEY_VOICE_PITCH = "voice_pitch"
        private const val KEY_VOICE_SPEED = "voice_speed"
        private const val KEY_VOICE_TRIGGER_AUTO = "voice_trigger_auto"
        private const val KEY_VOICE_TRIGGER_MANUAL = "voice_trigger_manual"
        private const val KEY_VOICE_ONLY_EXPENSE = "voice_only_expense"
        private const val KEY_VOICE_TRIGGER_BUDGET = "voice_trigger_budget"
        private const val KEY_VOICE_QUIET_ENABLED = "voice_quiet_enabled"
        private const val KEY_VOICE_QUIET_START = "voice_quiet_start"
        private const val KEY_VOICE_QUIET_END = "voice_quiet_end"
        private const val KEY_VOICE_TEMPLATE_STYLE = "voice_template_style"
        private const val KEY_VOICE_CUSTOM_TEMPLATE = "voice_custom_template"
        private const val KEY_VOICE_EXPENSE_AUDIOS = "voice_expense_audios"
        private const val KEY_VOICE_INCOME_AUDIOS = "voice_income_audios"
        private const val KEY_VOICE_ALERT_AUDIOS = "voice_alert_audios"

        // Legacy v1 single-clip keys（仅用于迁移与清理）
        private const val KEY_VOICE_EXPENSE_AUDIO = "voice_expense_audio"
        private const val KEY_VOICE_INCOME_AUDIO = "voice_income_audio"
        private const val KEY_VOICE_ALERT_AUDIO = "voice_alert_audio"
    }
}
