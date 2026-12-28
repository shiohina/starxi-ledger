package com.starxi.meowledger.ui.theme

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.starxi.meowledger.data.CustomSkinConfig
import com.starxi.meowledger.data.ThemeMode
import java.io.File

@Immutable
data class StarXiColors(
    val isDark: Boolean,
    val primary: Color,
    val primarySoft: Color,
    val expense: Color,
    val expenseSoft: Color,
    val income: Color,
    val incomeSoft: Color,
    val background: Color,
    val card: Color,
    val cardBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val wechat: Color,
    val alipay: Color
)

val LocalStarXiColors = staticCompositionLocalOf {
    StarXiColors(
        isDark = false,
        primary = Color(0xFF8B7CFF),
        primarySoft = Color(0xFFEFEAFF),
        expense = Color(0xFFF46B96),
        expenseSoft = Color(0xFFFFEEF4),
        income = Color(0xFFE5A429),
        incomeSoft = Color(0xFFFFF6E2),
        background = Color(0xFFFAF7FF),
        card = Color(0xFFFFFFFF),
        cardBorder = Color(0xFFEDE6FF),
        textPrimary = Color(0xFF241E38),
        textSecondary = Color(0xFF766D92),
        wechat = Color(0xFF2BB673),
        alipay = Color(0xFF2B8CEE)
    )
}

@Composable
fun StarXiTheme(
    skin: CustomSkinConfig,
    themeMode: ThemeMode,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val primary = Color(skin.effectivePrimaryHex)
    val expense = Color(skin.effectiveExpenseHex)
    val income = Color(skin.effectiveIncomeHex)
    val bg = Color(if (isDark) skin.effectiveDarkBgHex else skin.effectiveLightBgHex)

    val xiColors = if (isDark) {
        StarXiColors(
            isDark = true,
            primary = primary,
            primarySoft = primary.copy(alpha = 0.22f),
            expense = expense,
            expenseSoft = expense.copy(alpha = 0.20f),
            income = income,
            incomeSoft = income.copy(alpha = 0.20f),
            background = bg,
            card = Color(0xFF1F1B33).copy(alpha = 0.92f),
            cardBorder = primary.copy(alpha = 0.28f),
            textPrimary = Color(0xFFF4F0FF),
            textSecondary = Color(0xFFA8A0C4),
            wechat = Color(0xFF3FD48B),
            alipay = Color(0xFF59AFFF)
        )
    } else {
        StarXiColors(
            isDark = false,
            primary = primary,
            primarySoft = primary.copy(alpha = 0.13f),
            expense = expense,
            expenseSoft = expense.copy(alpha = 0.12f),
            income = income,
            incomeSoft = income.copy(alpha = 0.14f),
            background = bg,
            card = Color(0xFFFFFFFF).copy(alpha = 0.94f),
            cardBorder = primary.copy(alpha = 0.18f),
            textPrimary = Color(0xFF241E38),
            textSecondary = Color(0xFF756C91),
            wechat = Color(0xFF23A866),
            alipay = Color(0xFF2284E6)
        )
    }

    val materialScheme = if (isDark) {
        darkColorScheme(
            primary = primary,
            secondary = expense,
            tertiary = income,
            background = xiColors.background,
            surface = xiColors.card,
            onPrimary = Color.White,
            onBackground = xiColors.textPrimary,
            onSurface = xiColors.textPrimary
        )
    } else {
        lightColorScheme(
            primary = primary,
            secondary = expense,
            tertiary = income,
            background = xiColors.background,
            surface = xiColors.card,
            onPrimary = Color.White,
            onBackground = xiColors.textPrimary,
            onSurface = xiColors.textPrimary
        )
    }

    CompositionLocalProvider(LocalStarXiColors provides xiColors) {
        MaterialTheme(
            colorScheme = materialScheme,
            content = content
        )
    }
}

@Composable
fun rememberLocalImageBitmap(path: String): ImageBitmap? {
    return remember(path) {
        if (path.isBlank()) {
            null
        } else {
            val file = File(path)
            if (!file.exists()) {
                null
            } else {
                runCatching {
                    val opts = BitmapFactory.Options().apply { inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888 }
                    BitmapFactory.decodeFile(file.absolutePath, opts)?.asImageBitmap()
                }.getOrNull()
            }
        }
    }
}

@Composable
fun WallpaperBackdrop(
    skin: CustomSkinConfig,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val colors = LocalStarXiColors.current
    val wallpaperBitmap = rememberLocalImageBitmap(skin.wallpaperPath)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        if (wallpaperBitmap != null) {
            Image(
                bitmap = wallpaperBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = skin.wallpaperAlpha.coerceIn(0.05f, 0.65f),
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        colors.background.copy(
                            alpha = (1f - skin.wallpaperAlpha.coerceIn(0.05f, 0.65f)) * 0.45f
                        )
                    )
            )
        }
        content()
    }
}

@Composable
fun FourPointStar(
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val inner = minOf(w, h) * 0.22f
        val path = Path().apply {
            moveTo(cx, 0f)
            lineTo(cx + inner, cy - inner)
            lineTo(w, cy)
            lineTo(cx + inner, cy + inner)
            lineTo(cx, h)
            lineTo(cx - inner, cy + inner)
            lineTo(0f, cy)
            lineTo(cx - inner, cy - inner)
            close()
        }
        drawPath(path, color = color)
    }
}
