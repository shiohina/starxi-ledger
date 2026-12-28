package com.starxi.meowledger.ui.theme

import android.graphics.BitmapFactory
import android.os.Build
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.starxi.meowledger.data.CustomSkinConfig
import com.starxi.meowledger.data.ThemeMode
import com.starxi.meowledger.ui.components.FloatingStardustLayer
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
    val alipay: Color,
    val cardRadiusDp: Int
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
        wechat = Color(0xFF24B26B),
        alipay = Color(0xFF2686EB),
        cardRadiusDp = 22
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
    val cardAlpha = skin.cardAlpha.coerceIn(0.45f, 1.0f)
    val radius = skin.cornerRadiusDp.coerceIn(8, 28)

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
            card = Color(0xFF1F1A36).copy(alpha = cardAlpha),
            cardBorder = primary.copy(alpha = 0.28f),
            textPrimary = Color(0xFFF5F1FF),
            textSecondary = Color(0xFFA79EC7),
            wechat = Color(0xFF44D98F),
            alipay = Color(0xFF5CB0FF),
            cardRadiusDp = radius
        )
    } else {
        StarXiColors(
            isDark = false,
            primary = primary,
            primarySoft = primary.copy(alpha = 0.14f),
            expense = expense,
            expenseSoft = expense.copy(alpha = 0.13f),
            income = income,
            incomeSoft = income.copy(alpha = 0.15f),
            background = bg,
            card = Color(0xFFFFFFFF).copy(alpha = cardAlpha),
            cardBorder = primary.copy(alpha = 0.22f),
            textPrimary = Color(0xFF241E38),
            textSecondary = Color(0xFF746A92),
            wechat = Color(0xFF24B26B),
            alipay = Color(0xFF2686EB),
            cardRadiusDp = radius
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

    val currentDensity = LocalDensity.current
    val scaledDensity = remember(currentDensity, skin.fontScale) {
        Density(
            density = currentDensity.density,
            fontScale = currentDensity.fontScale * skin.fontScale.coerceIn(0.88f, 1.18f)
        )
    }

    CompositionLocalProvider(
        LocalStarXiColors provides xiColors,
        LocalDensity provides scaledDensity
    ) {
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
                    val opts = BitmapFactory.Options().apply {
                        inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888
                    }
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
        // Optional user wallpaper with alpha & Android 12+ real Gaussian blur
        if (wallpaperBitmap != null) {
            val blurDp = skin.wallpaperBlurDp.coerceIn(0f, 18f)
            val imgMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurDp > 0.5f) {
                Modifier.fillMaxSize().blur(blurDp.dp)
            } else {
                Modifier.fillMaxSize()
            }
            Image(
                bitmap = wallpaperBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = skin.wallpaperAlpha.coerceIn(0.06f, 0.65f),
                modifier = imgMod
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        colors.background.copy(
                            alpha = (1f - skin.wallpaperAlpha.coerceIn(0.06f, 0.65f)) * 0.42f
                        )
                    )
            )
        }

        // Anime starlight aurora wash
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(colors.primary.copy(alpha = if (colors.isDark) 0.24f else 0.16f), Color.Transparent),
                    center = Offset(size.width * 0.88f, size.height * 0.08f),
                    radius = size.width * 0.65f
                )
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(colors.expense.copy(alpha = if (colors.isDark) 0.16f else 0.10f), Color.Transparent),
                    center = Offset(size.width * 0.10f, size.height * 0.24f),
                    radius = size.width * 0.55f
                )
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(colors.income.copy(alpha = if (colors.isDark) 0.14f else 0.09f), Color.Transparent),
                    center = Offset(size.width * 0.78f, size.height * 0.88f),
                    radius = size.width * 0.55f
                )
            )
        }

        // Floating four-point stardust particles
        FloatingStardustLayer(
            primaryColor = colors.primary,
            accentColor = colors.income,
            enabled = skin.stardustEnabled
        )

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
        val inner = minOf(w, h) * 0.23f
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
