package com.responseapi.singbridge

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

internal val AppFont = FontFamily.Default

internal data class SmartisanPalette(
    val isDark: Boolean,
    val page: Color,
    val card: Color,
    val cardBorder: Color,
    val elevated: Color,
    val barMaterial: Color,
    val separator: Color,
    val text: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    val accentTop: Color,
    val accentBottom: Color,
    val accentPressed: Color,
    val accentText: Color,
    val onAccent: Color,
    val icon: Color,
    val iconPressed: Color,
    val iconDisabled: Color,
    val error: Color,
    val errorBg: Color,
    val errorText: Color,
    val inputBg: Color,
    val placeholder: Color,
    val overlay: Color,
    val sheetBody: Color,
    val toastTop: Color,
    val toastBottom: Color,
    val toastBorder: Color,
    val toastText: Color,
    val greenTop: Color,
    val greenBottom: Color,
    val greenBorder: Color,
    val greenPressed: Color,
    val removeTop: Color,
    val removeBottom: Color,
    val removeBorder: Color,
    val removePressed: Color,
    val switchTrack: Color,
    val switchBorder: Color,
    val switchThumbTop: Color,
    val switchThumbBottom: Color,
    val switchThumbPressedTop: Color,
    val switchThumbPressedBottom: Color,
    val switchDotOnTop: Color,
    val switchDotOnBottom: Color,
    val switchDotOnBorder: Color,
    val switchDotOff: Color,
    val switchDotOffBorder: Color,
    val thumbShadow: Color,
    val pressedRow: Color,
    val wellInset: Color,
    val dialogBackground: Color,
    val shadow: Color,
)

private val LightPalette = SmartisanPalette(
    isDark = false,
    page = Color(0xFFF2F2F7),
    card = Color(0xFFFFFFFF),
    cardBorder = Color(0x1F3C3C43),
    elevated = Color(0xFFFFFFFF),
    barMaterial = Color(0xCCF2F2F7),
    separator = Color(0x2E3C3C43),
    text = Color(0xFF1C1C1E),
    textSecondary = Color(0xFF636366),
    textTertiary = Color(0xFF8E8E93),
    accent = Color(0xFF5B87EB),
    accentTop = Color(0xFF5B87EB),
    accentBottom = Color(0xFF5883EB),
    accentPressed = Color(0xFF4772E6),
    accentText = Color(0xFF5079D9),
    onAccent = Color(0xFFFFFFFF),
    icon = Color(0xFF636366),
    iconPressed = Color(0xFF1C1C1E),
    iconDisabled = Color(0xFFC7C7CC),
    error = Color(0xFFE5645A),
    errorBg = Color(0xFFFFE7E5),
    errorText = Color(0xFFCC3E39),
    inputBg = Color(0xFFF2F2F7),
    placeholder = Color(0xFFB4B4B8),
    overlay = Color(0x59000000),
    sheetBody = Color(0xFFF2F2F7),
    toastTop = Color(0xFFFCF6E6),
    toastBottom = Color(0xFFFCF3DC),
    toastBorder = Color(0xFFD2B89C),
    toastText = Color(0xFFAD8A67),
    greenTop = Color(0xFFA5D65C),
    greenBottom = Color(0xFF8FC445),
    greenBorder = Color(0xFF7FB236),
    greenPressed = Color(0xFF84B93B),
    removeTop = Color(0xFFEC6A60),
    removeBottom = Color(0xFFE3564C),
    removeBorder = Color(0xFFCF453B),
    removePressed = Color(0xFFD84C42),
    switchTrack = Color(0xFFFFFFFF),
    switchBorder = Color(0xFFE2E2E2),
    switchThumbTop = Color(0xFFFFFFFF),
    switchThumbBottom = Color(0xFFFCFCFC),
    switchThumbPressedTop = Color(0xFFEBEBEB),
    switchThumbPressedBottom = Color(0xFFF2F2F2),
    switchDotOnTop = Color(0xFF9CBCFF),
    switchDotOnBottom = Color(0xFF7DA7FF),
    switchDotOnBorder = Color(0xFF769DFE),
    switchDotOff = Color(0xFFF4F4F4),
    switchDotOffBorder = Color(0xFFE8E8E8),
    thumbShadow = Color(0x14000000),
    pressedRow = Color(0xFFF2F2F7),
    wellInset = Color(0x0F000000),
    dialogBackground = Color(0xF7FFFFFF),
    shadow = Color(0x14000000),
)

private val DarkPalette = SmartisanPalette(
    isDark = true,
    page = Color(0xFF000000),
    card = Color(0xFF1C1C1E),
    cardBorder = Color(0x1AFFFFFF),
    elevated = Color(0xFF2C2C2E),
    barMaterial = Color(0xCC000000),
    separator = Color(0x99545458),
    text = Color(0xFFF2F2F7),
    textSecondary = Color(0xFFA1A1AA),
    textTertiary = Color(0xFF6E6E73),
    accent = Color(0xFF6B97FF),
    accentTop = Color(0xFF6B97FF),
    accentBottom = Color(0xFF5A87F5),
    accentPressed = Color(0xFF7BA3FF),
    accentText = Color(0xFF8FB0FF),
    onAccent = Color(0xFFFFFFFF),
    icon = Color(0xFFA1A1AA),
    iconPressed = Color(0xFFF2F2F7),
    iconDisabled = Color(0xFF48484A),
    error = Color(0xFFF08A82),
    errorBg = Color(0xFF4A2A28),
    errorText = Color(0xFFFFB4AB),
    inputBg = Color(0xFF2C2C2E),
    placeholder = Color(0xFF6E6E73),
    overlay = Color(0x73000000),
    sheetBody = Color(0xFF1C1C1E),
    toastTop = Color(0xFFFCF6E6),
    toastBottom = Color(0xFFFCF3DC),
    toastBorder = Color(0xFFD2B89C),
    toastText = Color(0xFFAD8A67),
    greenTop = Color(0xFFA5D65C),
    greenBottom = Color(0xFF8FC445),
    greenBorder = Color(0xFF7FB236),
    greenPressed = Color(0xFF84B93B),
    removeTop = Color(0xFFEC6A60),
    removeBottom = Color(0xFFE3564C),
    removeBorder = Color(0xFFCF453B),
    removePressed = Color(0xFFD84C42),
    switchTrack = Color(0xFF3A3E43),
    switchBorder = Color(0xFF5A5F66),
    switchThumbTop = Color(0xFFFFFFFF),
    switchThumbBottom = Color(0xFFF0F0F0),
    switchThumbPressedTop = Color(0xFFD9D9D9),
    switchThumbPressedBottom = Color(0xFFE2E2E2),
    switchDotOnTop = Color(0xFF9CBCFF),
    switchDotOnBottom = Color(0xFF7DA7FF),
    switchDotOnBorder = Color(0xFF769DFE),
    switchDotOff = Color(0xFF6E737A),
    switchDotOffBorder = Color(0xFF5A5F66),
    thumbShadow = Color(0x33000000),
    pressedRow = Color(0xFF2C2C2E),
    wellInset = Color(0x33000000),
    dialogBackground = Color(0xF22C2C2E),
    shadow = Color(0x66000000),
)

internal val LocalSmartisan = staticCompositionLocalOf { LightPalette }

private val LightScheme = lightColorScheme(
    primary = LightPalette.accent,
    onPrimary = LightPalette.onAccent,
    primaryContainer = Color(0xFFE7EDFD),
    onPrimaryContainer = LightPalette.accentText,
    secondary = LightPalette.textSecondary,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF2F2F7),
    onSecondaryContainer = LightPalette.text,
    tertiary = LightPalette.accent,
    onTertiary = LightPalette.onAccent,
    tertiaryContainer = Color(0xFFE7EDFD),
    onTertiaryContainer = LightPalette.accentText,
    background = LightPalette.page,
    onBackground = LightPalette.text,
    surface = LightPalette.card,
    onSurface = LightPalette.text,
    surfaceVariant = Color(0xFFF2F2F7),
    onSurfaceVariant = LightPalette.textSecondary,
    surfaceTint = LightPalette.accent,
    inverseSurface = LightPalette.text,
    inverseOnSurface = LightPalette.page,
    error = LightPalette.error,
    onError = Color(0xFFFFFFFF),
    errorContainer = LightPalette.errorBg,
    onErrorContainer = LightPalette.errorText,
    outline = LightPalette.separator,
    outlineVariant = LightPalette.separator,
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFF2F2F7),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFF2F2F7),
    surfaceContainerHigh = Color(0xFFE9E9EE),
    surfaceContainerHighest = Color(0xFFE9E9EE),
)

private val DarkScheme = darkColorScheme(
    primary = DarkPalette.accent,
    onPrimary = DarkPalette.onAccent,
    primaryContainer = Color(0xFF2C3B5E),
    onPrimaryContainer = Color(0xFFA9C4FF),
    secondary = DarkPalette.textSecondary,
    onSecondary = Color(0xFF000000),
    secondaryContainer = DarkPalette.elevated,
    onSecondaryContainer = DarkPalette.text,
    tertiary = DarkPalette.accent,
    onTertiary = DarkPalette.onAccent,
    tertiaryContainer = Color(0xFF2C3B5E),
    onTertiaryContainer = Color(0xFFA9C4FF),
    background = DarkPalette.page,
    onBackground = DarkPalette.text,
    surface = DarkPalette.card,
    onSurface = DarkPalette.text,
    surfaceVariant = DarkPalette.elevated,
    onSurfaceVariant = DarkPalette.textSecondary,
    surfaceTint = DarkPalette.accent,
    inverseSurface = DarkPalette.text,
    inverseOnSurface = DarkPalette.page,
    error = DarkPalette.error,
    onError = Color(0xFF2A0A08),
    errorContainer = DarkPalette.errorBg,
    onErrorContainer = DarkPalette.errorText,
    outline = DarkPalette.separator,
    outlineVariant = DarkPalette.separator,
    surfaceBright = Color(0xFF2C2C2E),
    surfaceDim = Color(0xFF000000),
    surfaceContainerLowest = Color(0xFF1C1C1E),
    surfaceContainerLow = Color(0xFF1C1C1E),
    surfaceContainer = Color(0xFF2C2C2E),
    surfaceContainerHigh = Color(0xFF2C2C2E),
    surfaceContainerHighest = Color(0xFF3A3A3C),
)

@Composable
private fun smartisanTextStyle(
    sizeRes: Int,
    lineRes: Int,
    weight: FontWeight,
    trackRes: Int = R.dimen.s_track_body,
    fontFamily: FontFamily = AppFont,
): TextStyle {
    val density = LocalDensity.current
    val size = with(density) { dimensionResource(sizeRes).toSp() }
    val line = with(density) { dimensionResource(lineRes).toSp() }
    val track = with(density) { dimensionResource(trackRes).toSp() }
    return TextStyle(
        fontFamily = fontFamily,
        fontWeight = weight,
        fontSize = size,
        lineHeight = line,
        letterSpacing = track,
    )
}

internal class SmartisanType(
    val largeTitle: TextStyle,
    val status: TextStyle,
    val dialogTitle: TextStyle,
    val appBarTitle: TextStyle,
    val sectionTitle: TextStyle,
    val button: TextStyle,
    val smallButton: TextStyle,
    val body: TextStyle,
    val bodyMedium: TextStyle,
    val bodySmall: TextStyle,
    val label: TextStyle,
    val caption: TextStyle,
    val menu: TextStyle,
    val toast: TextStyle,
    val mono: TextStyle,
    val monoSmall: TextStyle,
)

internal val LocalSmartisanType = staticCompositionLocalOf<SmartisanType> {
    error("SmartisanType not provided")
}

@Composable
private fun buildSmartisanType(): SmartisanType = SmartisanType(
    largeTitle = smartisanTextStyle(R.dimen.s_text_large_title, R.dimen.s_line_large_title, FontWeight.Bold, R.dimen.s_track_large),
    status = smartisanTextStyle(R.dimen.s_text_status, R.dimen.s_line_status, FontWeight.Bold, R.dimen.s_track_title),
    dialogTitle = smartisanTextStyle(R.dimen.s_text_dialog, R.dimen.s_line_dialog, FontWeight.SemiBold),
    appBarTitle = smartisanTextStyle(R.dimen.s_text_appbar, R.dimen.s_line_appbar, FontWeight.SemiBold),
    sectionTitle = smartisanTextStyle(R.dimen.s_text_section, R.dimen.s_line_section, FontWeight.SemiBold),
    button = smartisanTextStyle(R.dimen.s_text_button, R.dimen.s_line_button, FontWeight.SemiBold),
    smallButton = smartisanTextStyle(R.dimen.s_text_small_button, R.dimen.s_line_small_button, FontWeight.SemiBold),
    body = smartisanTextStyle(R.dimen.s_text_body, R.dimen.s_line_body, FontWeight.Normal),
    bodyMedium = smartisanTextStyle(R.dimen.s_text_body_medium, R.dimen.s_line_body_medium, FontWeight.Normal),
    bodySmall = smartisanTextStyle(R.dimen.s_text_body_small, R.dimen.s_line_body_small, FontWeight.Normal),
    label = smartisanTextStyle(R.dimen.s_text_label, R.dimen.s_line_label, FontWeight.SemiBold, R.dimen.s_track_caption),
    caption = smartisanTextStyle(R.dimen.s_text_caption, R.dimen.s_line_caption, FontWeight.Normal, R.dimen.s_track_caption),
    menu = smartisanTextStyle(R.dimen.s_text_menu, R.dimen.s_line_menu, FontWeight.Normal),
    toast = smartisanTextStyle(R.dimen.s_text_toast, R.dimen.s_line_toast, FontWeight.SemiBold),
    mono = smartisanTextStyle(R.dimen.s_text_mono, R.dimen.s_line_mono, FontWeight.Normal, R.dimen.s_track_body, FontFamily.Monospace),
    monoSmall = smartisanTextStyle(R.dimen.s_text_mono_small, R.dimen.s_line_mono_small, FontWeight.Normal, R.dimen.s_track_body, FontFamily.Monospace),
)

@Composable
internal fun smartisanType(): SmartisanType = LocalSmartisanType.current

@Composable
private fun smartisanTypography(): Typography = Typography(
    displaySmall = smartisanTextStyle(R.dimen.s_text_status, R.dimen.s_line_status, FontWeight.Bold, R.dimen.s_track_title),
    headlineMedium = smartisanTextStyle(R.dimen.s_text_dialog, R.dimen.s_line_dialog, FontWeight.SemiBold),
    headlineSmall = smartisanTextStyle(R.dimen.s_text_dialog, R.dimen.s_line_dialog, FontWeight.SemiBold),
    titleLarge = smartisanTextStyle(R.dimen.s_text_appbar, R.dimen.s_line_appbar, FontWeight.SemiBold),
    titleMedium = smartisanTextStyle(R.dimen.s_text_menu, R.dimen.s_line_menu, FontWeight.Normal),
    bodyLarge = smartisanTextStyle(R.dimen.s_text_body, R.dimen.s_line_body, FontWeight.Normal),
    bodyMedium = smartisanTextStyle(R.dimen.s_text_body_medium, R.dimen.s_line_body_medium, FontWeight.Normal),
    bodySmall = smartisanTextStyle(R.dimen.s_text_body_small, R.dimen.s_line_body_small, FontWeight.Normal),
    labelLarge = smartisanTextStyle(R.dimen.s_text_small_button, R.dimen.s_line_small_button, FontWeight.SemiBold),
    labelMedium = smartisanTextStyle(R.dimen.s_text_label, R.dimen.s_line_label, FontWeight.SemiBold, R.dimen.s_track_caption),
    labelSmall = smartisanTextStyle(R.dimen.s_text_caption, R.dimen.s_line_caption, FontWeight.Normal, R.dimen.s_track_caption),
)

@Composable
private fun smartisanShapes(): Shapes = Shapes(
    extraSmall = RoundedCornerShape(dimensionResource(R.dimen.s_r_xs)),
    small = RoundedCornerShape(dimensionResource(R.dimen.s_r_sm)),
    medium = RoundedCornerShape(dimensionResource(R.dimen.s_r_md)),
    large = RoundedCornerShape(dimensionResource(R.dimen.s_r_lg)),
    extraLarge = RoundedCornerShape(dimensionResource(R.dimen.s_r_lg)),
)

@Composable
fun SingBridgeTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val palette = if (dark) DarkPalette else LightPalette
    val type = buildSmartisanType()
    MaterialTheme(
        colorScheme = if (dark) DarkScheme else LightScheme,
        typography = smartisanTypography(),
        shapes = smartisanShapes(),
        content = {
            CompositionLocalProvider(
                LocalSmartisan provides palette,
                LocalSmartisanType provides type,
            ) {
                content()
            }
        },
    )
}
