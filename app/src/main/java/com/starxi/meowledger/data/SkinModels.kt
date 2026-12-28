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
        tagline = "汐专属 · 奶白夜紫 + 桃粉/琥珀金异色",
        primaryHex = 0xFF8B7CFF,
        expenseHex = 0xFFF46B96,
        incomeHex = 0xFFE5A429,
        lightBgHex = 0xFFFAF7FF,
        darkBgHex = 0xFF141122
    ),
    SAKURA_CREAM(
        id = "sakura_cream",
        displayName = "樱花奶油",
        tagline = "暖米白纸感 + 樱花粉轻手账",
        primaryHex = 0xFFE87EA1,
        expenseHex = 0xFFE05A7A,
        incomeHex = 0xFF4CA87B,
        lightBgHex = 0xFFFFF8F6,
        darkBgHex = 0xFF1F161B
    ),
    STAR_MINT(
        id = "star_mint",
        displayName = "星海薄荷",
        tagline = "冰蓝清透 + 珊瑚橘与翡翠绿",
        primaryHex = 0xFF4BA6B8,
        expenseHex = 0xFFEF7A62,
        incomeHex = 0xFF39A87E,
        lightBgHex = 0xFFF4FBFC,
        darkBgHex = 0xFF101C22
    ),
    CYBER_NIGHT(
        id = "cyber_night",
        displayName = "夜空霓虹",
        tagline = "深空星辉 + 霓虹紫青高对比",
        primaryHex = 0xFFA28CFF,
        expenseHex = 0xFFFF6CA8,
        incomeHex = 0xFF4CE3B5,
        lightBgHex = 0xFFF3F1FF,
        darkBgHex = 0xFF0E0D1A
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
    val wallpaperAlpha: Float = 0.22f,
    val customAvatarPath: String = "",
    val companionName: String = "汐",
    val userTitle: String = "主人"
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
    val ttsPitch: Float = 1.15f,
    val ttsSpeed: Float = 1.05f,
    val customExpenseAudioPath: String = "",
    val customIncomeAudioPath: String = "",
    val customBudgetAlertAudioPath: String = ""
)
