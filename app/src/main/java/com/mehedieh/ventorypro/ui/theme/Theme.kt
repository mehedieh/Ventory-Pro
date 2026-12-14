package com.mehedieh.ventorypro.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.mehedieh.ventorypro.R

val Jakarta = FontFamily(
    Font(R.font.jakarta_regular, FontWeight.Normal),
    Font(R.font.jakarta_medium, FontWeight.Medium),
    Font(R.font.jakarta_semibold, FontWeight.SemiBold),
    Font(R.font.jakarta_bold, FontWeight.Bold),
)
val Bebas = FontFamily(Font(R.font.bebas_neue, FontWeight.Normal))

/** Reference palette (lavender primary, soft status tints, pastel chart series). */
@Immutable
data class VentoryColors(
    val bg: Color,
    val card: Color,
    val field: Color,
    val text: Color,
    val muted: Color,
    val faint: Color,
    val line: Color,
    val brand: Color,
    val brandDeep: Color,
    val brandSoft: Color,
    val onBrand: Color,
    val success: Color,
    val successSoft: Color,
    val warning: Color,
    val warningSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
    val chartPink: Color,
    val chartYellow: Color,
    val chartMint: Color,
    val chartLavender: Color,
    val iconGreenSoft: Color,
    val iconRedSoft: Color,
    val iconYellowSoft: Color,
)

val LightVentory = VentoryColors(
    bg = Color(0xFFF3F3F6), card = Color.White, field = Color.White, text = Color(0xFF16161A),
    muted = Color(0xFF8A8A94), faint = Color(0xFFB9B9C2), line = Color(0xFFE9E9EF),
    brand = Color(0xFFA594F2), brandDeep = Color(0xFF7C6BE0), brandSoft = Color(0xFFE7E1FD), onBrand = Color.White,
    success = Color(0xFF2DAF68), successSoft = Color(0xFFE2F6EA), warning = Color(0xFFE9A10F), warningSoft = Color(0xFFFFF4DA),
    danger = Color(0xFFE5194A), dangerSoft = Color(0xFFFFE6EC),
    chartPink = Color(0xFFF5A3B7), chartYellow = Color(0xFFFCE3A6), chartMint = Color(0xFFCFE2DE), chartLavender = Color(0xFFA594F2),
    iconGreenSoft = Color(0xFFE6F4EE), iconRedSoft = Color(0xFFFDECEF), iconYellowSoft = Color(0xFFFEF3DA),
)

val DarkVentory = VentoryColors(
    bg = Color(0xFF111114), card = Color(0xFF1C1C21), field = Color(0xFF24242A), text = Color(0xFFF2F2F5),
    muted = Color(0xFF9A9AA6), faint = Color(0xFF5E5E68), line = Color(0xFF2C2C33),
    brand = Color(0xFFA594F2), brandDeep = Color(0xFFC2B6FA), brandSoft = Color(0xFF2F2A4A), onBrand = Color(0xFF16161A),
    success = Color(0xFF4CC985), successSoft = Color(0xFF16301F), warning = Color(0xFFF2B53A), warningSoft = Color(0xFF332812),
    danger = Color(0xFFFF4D72), dangerSoft = Color(0xFF3A1720),
    chartPink = Color(0xFFD9798F), chartYellow = Color(0xFFD9BE76), chartMint = Color(0xFF7FA59C), chartLavender = Color(0xFFA594F2),
    iconGreenSoft = Color(0xFF16301F), iconRedSoft = Color(0xFF3A1720), iconYellowSoft = Color(0xFF332812),
)

val LocalVentoryColors = staticCompositionLocalOf { LightVentory }

private fun ts(size: Int, weight: FontWeight, line: Int = (size * 1.35).toInt(), family: FontFamily = Jakarta) =
    TextStyle(fontFamily = family, fontSize = size.sp, fontWeight = weight, lineHeight = line.sp)

val VentoryTypography = Typography(
    displayLarge = ts(58, FontWeight.Normal, 56, Bebas),
    displayMedium = ts(44, FontWeight.Normal, 44, Bebas),
    headlineLarge = ts(30, FontWeight.SemiBold),
    headlineMedium = ts(24, FontWeight.SemiBold),
    headlineSmall = ts(21, FontWeight.SemiBold),
    titleLarge = ts(19, FontWeight.SemiBold),
    titleMedium = ts(16, FontWeight.SemiBold),
    titleSmall = ts(14, FontWeight.SemiBold),
    bodyLarge = ts(15, FontWeight.Normal),
    bodyMedium = ts(14, FontWeight.Normal),
    bodySmall = ts(12, FontWeight.Normal),
    labelLarge = ts(14, FontWeight.SemiBold),
    labelMedium = ts(12, FontWeight.Medium),
    labelSmall = ts(11, FontWeight.Medium),
)

@Composable
fun VentoryTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val c = if (dark) DarkVentory else LightVentory
    val scheme = if (dark) darkColorScheme(
        primary = c.brand, onPrimary = c.onBrand, primaryContainer = c.brandSoft, onPrimaryContainer = c.text,
        background = c.bg, onBackground = c.text, surface = c.card, onSurface = c.text, surfaceVariant = c.field,
        onSurfaceVariant = c.muted, outline = c.line, outlineVariant = c.line, error = c.danger,
        surfaceContainer = c.card, surfaceContainerHigh = c.card, surfaceContainerHighest = c.field, surfaceContainerLow = c.card,
    ) else lightColorScheme(
        primary = c.brand, onPrimary = c.onBrand, primaryContainer = c.brandSoft, onPrimaryContainer = c.text,
        background = c.bg, onBackground = c.text, surface = c.card, onSurface = c.text, surfaceVariant = c.field,
        onSurfaceVariant = c.muted, outline = c.line, outlineVariant = c.line, error = c.danger,
        surfaceContainer = c.card, surfaceContainerHigh = c.card, surfaceContainerHighest = c.field, surfaceContainerLow = c.card,
    )
    CompositionLocalProvider(LocalVentoryColors provides c) {
        MaterialTheme(colorScheme = scheme, typography = VentoryTypography, content = content)
    }
}

object V {
    val colors: VentoryColors @Composable get() = LocalVentoryColors.current
}
