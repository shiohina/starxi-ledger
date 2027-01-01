package com.starxi.meowledger.data

enum class SkinPreset(
    val id: String,
    val displayName: String,
    val tagline: String,
    val primaryHex: Long,
    val expenseHex: Long,
    val incomeHex: Long,
    val lightBgHex: Long,
    val darkBgHex: Long
) {
    STARLIGHT_XI(
        id = "starlight_xi",
        displayName = "星辰淡紫",
        tagline = "汐专属",
        primaryHex = 0xFF8B7CFF,
        expenseHex = 0xFFF46B96,
        incomeHex = 0xFFE5A429,
        lightBgHex = 0xFFFAF7FF,
        darkBgHex = 0xFF131022
    ),
    SAKURA_CREAM(
        id = "sakura_cream",
        displayName = "樱花手账",
        tagline = "奶油粉",
        primaryHex = 0xFFE87EA1,
        expenseHex = 0xFFE05478,
        incomeHex = 0xFF43A878,
        lightBgHex = 0xFFFFF7F9,
        darkBgHex = 0xFF1E1419
    ),
    STAR_MINT(
        id = "star_mint",
        displayName = "星海薄荷",
        tagline = "清透蓝",
        primaryHex = 0xFF3FA7BA,
        expenseHex = 0xFFEF785E,
        incomeHex = 0xFF35A87D,
        lightBgHex = 0xFFF3FBFC,
        darkBgHex = 0xFF0F1B21
    ),
    CYBER_NIGHT(
        id = "cyber_night",
        displayName = "夜空霓虹",
        tagline = "暗夜紫",
        primaryHex = 0xFFA58BFF,
        expenseHex = 0xFFFF66A6,
        incomeHex = 0xFF49E2B3,
        lightBgHex = 0xFFF3F1FF,
        darkBgHex = 0xFF0D0C19
    ),
    CREAM_CHEESE(
        id = "cream_cheese",
        displayName = "奶油芝士",
        tagline = "暖日系",
        primaryHex = 0xFFD99142,
        expenseHex = 0xFFE6685C,
        incomeHex = 0xFF5DA664,
        lightBgHex = 0xFFFFFBF2,
        darkBgHex = 0xFF1D1812
    ),
    SHRINE_CRIMSON(
        id = "shrine_crimson",
        displayName = "绯红巫女",
        tagline = "和风红",
        primaryHex = 0xFFD8566A,
        expenseHex = 0xFFC93B52,
        incomeHex = 0xFFD99A2B,
        lightBgHex = 0xFFFFF6F6,
        darkBgHex = 0xFF1E1215
    );

    companion object {
        fun fromId(id: String?): SkinPreset =
            entries.firstOrNull { it.id == id } ?: STARLIGHT_XI
    }
}

data class CustomSkinConfig(
    val presetId: String = SkinPreset.STARLIGHT_XI.id,
    val useCustomColors: Boolean = false,
    val customPrimaryHex: Long = SkinPreset.STARLIGHT_XI.primaryHex,
    val customExpenseHex: Long = SkinPreset.STARLIGHT_XI.expenseHex,
    val customIncomeHex: Long = SkinPreset.STARLIGHT_XI.incomeHex,
    val customLightBgHex: Long = SkinPreset.STARLIGHT_XI.lightBgHex,
    val customDarkBgHex: Long = SkinPreset.STARLIGHT_XI.darkBgHex,
    val wallpaperPath: String = "",
    val wallpaperAlpha: Float = 0.72f,
    val customAvatarPath: String = "",
    val companionName: String = "汐",
    val userTitle: String = "主人",
    val cardAlpha: Float = 0.72f,
    val cornerRadiusDp: Int = 22,
    val fontScale: Float = 1.0f,
    val stardustEnabled: Boolean = true,
    val wallpaperBlurDp: Float = 0f
) {
    val activePreset: SkinPreset get() = SkinPreset.fromId(presetId)
    val effectivePrimaryHex: Long get() = if (useCustomColors) customPrimaryHex else activePreset.primaryHex
    val effectiveExpenseHex: Long get() = if (useCustomColors) customExpenseHex else activePreset.expenseHex
    val effectiveIncomeHex: Long get() = if (useCustomColors) customIncomeHex else activePreset.incomeHex
    val effectiveLightBgHex: Long get() = if (useCustomColors) customLightBgHex else activePreset.lightBgHex
    val effectiveDarkBgHex: Long get() = if (useCustomColors) customDarkBgHex else activePreset.darkBgHex
}

data class VoiceConfig(
    val ttsEnabled: Boolean = false,
    val voiceName: String = "",
    val volume: Float = 0.85f,
    val ttsPitch: Float = 1.15f,
    val ttsSpeed: Float = 1.05f,
    val triggerAuto: Boolean = true,
    val triggerManual: Boolean = true,
    val onlyExpense: Boolean = false,
    val triggerBudgetAlert: Boolean = true,
    val quietHoursEnabled: Boolean = true,
    val quietStartHour: Int = 23,
    val quietEndHour: Int = 8,
    val templateStyle: String = "catgirl", // catgirl / tsundere / minimal / custom
    val customTemplate: String = "{看板娘}记好啦，{称呼}刚刚{渠道}花了{金额}，分类{分类}喵～",
    val expenseAudioPaths: List<String> = emptyList(),
    val incomeAudioPaths: List<String> = emptyList(),
    val budgetAlertAudioPaths: List<String> = emptyList()
)
