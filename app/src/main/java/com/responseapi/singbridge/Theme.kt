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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource

internal val AppFont = FontFamily.Default

internal data class SmartisanPalette(
    val isDark: Boolean,
    val page: Color,
    val card: Color,
    val cardBorder: Color,
    val cardShadow: Color,
    val divider: Color,
    val text: Color,
    val textBody: Color,
    val textTitle: Color,
    val textSecondary: Color,
    val textHint: Color,
    val accentTop: Color,
    val accentBottom: Color,
    val accentBorder: Color,
    val accentPressed: Color,
    val accentPressedBorder: Color,
    val accentText: Color,
    val onAccent: Color,
    val icon: Color,
    val iconPressed: Color,
    val iconDisabled: Color,
    val iconChevron: Color,
    val errorTop: Color,
    val errorBottom: Color,
    val errorBorder: Color,
    val errorBg: Color,
    val errorText: Color,
    val toastTop: Color,
    val toastBottom: Color,
    val toastBorder: Color,
    val toastText: Color,
    val sheetHeaderTop: Color,
    val sheetHeaderBottom: Color,
    val sheetHeaderBorder: Color,
    val sheetBody: Color,
    val dialogHeader: Color,
    val dialogHeaderBorder: Color,
    val dialogAction: Color,
    val dialogActionPressed: Color,
    val dialogActionText: Color,
    val dialogActionBorder: Color,
    val dialogActionBorderPressed: Color,
    val overlay: Color,
    val inputBg: Color,
    val pillBg: Color,
    val inputBorder: Color,
    val placeholder: Color,
    val appBar: Color,
    val appBarShadow: Color,
    val appBarShadowMid: Color,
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
    val insetShadow: Color,
    val thumbShadow: Color,
    val pressedRow: Color,
)

private val LightPalette = SmartisanPalette(
    isDark = false,
    page = Color(0xFFF5F5F5),
    card = Color(0xFFFFFFFF),
    cardBorder = Color(0xFFE2E2E2),
    cardShadow = Color(0x0A000000),
    divider = Color(0xFFF2F2F2),
    text = Color(0xFF333333),
    textBody = Color(0xFF656565),
    textTitle = Color(0xFF636363),
    textSecondary = Color(0xFF7F7F7F),
    textHint = Color(0xFF9D9D9D),
    accentTop = Color(0xFF5B87EB),
    accentBottom = Color(0xFF5883EB),
    accentBorder = Color(0xFF3F68E2),
    accentPressed = Color(0xFF4772E6),
    accentPressedBorder = Color(0xFF2F54D7),
    accentText = Color(0xFF5079D9),
    onAccent = Color(0xFFFFFFFF),
    icon = Color(0xFF929292),
    iconPressed = Color(0xFF5F5F5F),
    iconDisabled = Color(0xFFC7C7C7),
    iconChevron = Color(0xFFB2B2B2),
    errorTop = Color(0xFFE5645A),
    errorBottom = Color(0xFFE55F55),
    errorBorder = Color(0xFFDA463E),
    errorBg = Color(0xFFFFE7E5),
    errorText = Color(0xFFCC3E39),
    toastTop = Color(0xFFFCF6E6),
    toastBottom = Color(0xFFFCF3DC),
    toastBorder = Color(0xFFD2B89C),
    toastText = Color(0xFFAD8A67),
    sheetHeaderTop = Color(0xFFFFFFFF),
    sheetHeaderBottom = Color(0xFFFAFAFA),
    sheetHeaderBorder = Color(0xFFE2E2E2),
    sheetBody = Color(0xFFEFEFEF),
    dialogHeader = Color(0xFFFAFAFA),
    dialogHeaderBorder = Color(0xFFEDEDED),
    dialogAction = Color(0xFFF7F7F7),
    dialogActionPressed = Color(0xFFDFDFDF),
    dialogActionText = Color(0xFF5E80D0),
    dialogActionBorder = Color(0xFFE8E8E8),
    dialogActionBorderPressed = Color(0xFFD5D5D5),
    overlay = Color(0x99000000),
    inputBg = Color(0xFFFFFFFF),
    pillBg = Color(0xFFF5F5F5),
    inputBorder = Color(0xFFE2E2E2),
    placeholder = Color(0xFFD9D9D9),
    appBar = Color(0xFFFFFFFF),
    appBarShadow = Color(0x0C000000),
    appBarShadowMid = Color(0x01000000),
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
    insetShadow = Color(0x0F000000),
    thumbShadow = Color(0x14000000),
    pressedRow = Color(0xFFF2F2F2),
)

private val DarkPalette = SmartisanPalette(
    isDark = true,
    page = Color(0xFF25282D),
    card = Color(0xFF34373C),
    cardBorder = Color(0xFF4A4E54),
    cardShadow = Color(0x33000000),
    divider = Color(0xFF3A3E43),
    text = Color(0xFFE6E6E6),
    textBody = Color(0xFFD0D0D0),
    textTitle = Color(0xFFD6D6D6),
    textSecondary = Color(0xFFB3B3B5),
    textHint = Color(0xFF8A8F96),
    accentTop = Color(0xFF6B97FF),
    accentBottom = Color(0xFF5A87F5),
    accentBorder = Color(0xFF3D6BEA),
    accentPressed = Color(0xFF7BA3FF),
    accentPressedBorder = Color(0xFF5C8BFF),
    accentText = Color(0xFF8FB0FF),
    onAccent = Color(0xFFFFFFFF),
    icon = Color(0xFF9A9FA6),
    iconPressed = Color(0xFFD6D6D6),
    iconDisabled = Color(0xFF6E737A),
    iconChevron = Color(0xFF8A8F96),
    errorTop = Color(0xFFF08A82),
    errorBottom = Color(0xFFEC7A71),
    errorBorder = Color(0xFFE5645A),
    errorBg = Color(0xFF4A2A28),
    errorText = Color(0xFFFFB4AB),
    toastTop = Color(0xFFFCF6E6),
    toastBottom = Color(0xFFFCF3DC),
    toastBorder = Color(0xFFD2B89C),
    toastText = Color(0xFFAD8A67),
    sheetHeaderTop = Color(0xFF3A3E43),
    sheetHeaderBottom = Color(0xFF34373C),
    sheetHeaderBorder = Color(0xFF4A4E54),
    sheetBody = Color(0xFF2A2D32),
    dialogHeader = Color(0xFF3A3E43),
    dialogHeaderBorder = Color(0xFF4A4E54),
    dialogAction = Color(0xFF3A3E43),
    dialogActionPressed = Color(0xFF4A4E54),
    dialogActionText = Color(0xFF8FB0FF),
    dialogActionBorder = Color(0xFF4A4E54),
    dialogActionBorderPressed = Color(0xFF5A5F66),
    overlay = Color(0x99000000),
    inputBg = Color(0xFF2A2D32),
    pillBg = Color(0xFF3A3E43),
    inputBorder = Color(0xFF4A4E54),
    placeholder = Color(0xFF6E737A),
    appBar = Color(0xFF292C31),
    appBarShadow = Color(0x33000000),
    appBarShadowMid = Color(0x11000000),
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
    insetShadow = Color(0x33000000),
    thumbShadow = Color(0x33000000),
    pressedRow = Color(0xFF40444A),
)

internal val LocalSmartisan = staticCompositionLocalOf { LightPalette }

private val LightScheme = lightColorScheme(
    primary = LightPalette.accentTop,
    onPrimary = LightPalette.onAccent,
    primaryContainer = Color(0xFFE7EDFD),
    onPrimaryContainer = LightPalette.accentText,
    secondary = LightPalette.textSecondary,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFAFAFA),
    onSecondaryContainer = Color(0xFF646464),
    tertiary = LightPalette.accentTop,
    onTertiary = LightPalette.onAccent,
    tertiaryContainer = Color(0xFFE7EDFD),
    onTertiaryContainer = LightPalette.accentText,
    background = LightPalette.page,
    onBackground = LightPalette.text,
    surface = LightPalette.card,
    onSurface = LightPalette.text,
    surfaceVariant = Color(0xFFF0F0F0),
    onSurfaceVariant = LightPalette.textSecondary,
    surfaceTint = LightPalette.accentTop,
    inverseSurface = LightPalette.text,
    inverseOnSurface = LightPalette.page,
    error = LightPalette.errorBottom,
    onError = Color(0xFFFFFFFF),
    errorContainer = LightPalette.errorBg,
    onErrorContainer = LightPalette.errorText,
    outline = LightPalette.cardBorder,
    outlineVariant = LightPalette.divider,
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFF0F0F0),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFFAFAFA),
    surfaceContainerHigh = Color(0xFFF2F2F2),
    surfaceContainerHighest = Color(0xFFF0F0F0),
)

private val DarkScheme = darkColorScheme(
    primary = DarkPalette.accentTop,
    onPrimary = DarkPalette.onAccent,
    primaryContainer = Color(0xFF2C3B5E),
    onPrimaryContainer = Color(0xFFA9C4FF),
    secondary = DarkPalette.textSecondary,
    onSecondary = Color(0xFF1A1D21),
    secondaryContainer = Color(0xFF3A3E43),
    onSecondaryContainer = Color(0xFFD6D6D6),
    tertiary = DarkPalette.accentTop,
    onTertiary = DarkPalette.onAccent,
    tertiaryContainer = Color(0xFF2C3B5E),
    onTertiaryContainer = Color(0xFFA9C4FF),
    background = DarkPalette.page,
    onBackground = DarkPalette.text,
    surface = DarkPalette.card,
    onSurface = DarkPalette.text,
    surfaceVariant = Color(0xFF3E4247),
    onSurfaceVariant = DarkPalette.textSecondary,
    surfaceTint = DarkPalette.accentTop,
    inverseSurface = DarkPalette.text,
    inverseOnSurface = DarkPalette.page,
    error = DarkPalette.errorBottom,
    onError = Color(0xFF2A0A08),
    errorContainer = DarkPalette.errorBg,
    onErrorContainer = DarkPalette.errorText,
    outline = DarkPalette.cardBorder,
    outlineVariant = DarkPalette.divider,
    surfaceBright = Color(0xFF3E4247),
    surfaceDim = Color(0xFF25282D),
    surfaceContainerLowest = Color(0xFF2A2D32),
    surfaceContainerLow = Color(0xFF303439),
    surfaceContainer = DarkPalette.card,
    surfaceContainerHigh = Color(0xFF3A3E43),
    surfaceContainerHighest = Color(0xFF40444A),
)

@Composable
private fun smartisanTextStyle(
    sizeRes: Int,
    lineRes: Int,
    weight: FontWeight,
    fontFamily: FontFamily = AppFont,
): TextStyle {
    val density = LocalDensity.current
    val sizeDp = dimensionResource(sizeRes)
    val lineDp = dimensionResource(lineRes)
    val size = with(density) { sizeDp.toSp() }
    val line = with(density) { lineDp.toSp() }
    return TextStyle(
        fontFamily = fontFamily,
        fontWeight = weight,
        fontSize = size,
        lineHeight = line,
    )
}

internal class SmartisanType(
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
    status = smartisanTextStyle(R.dimen.s_text_status, R.dimen.s_line_status, FontWeight.Bold),
    dialogTitle = smartisanTextStyle(R.dimen.s_text_dialog, R.dimen.s_line_dialog, FontWeight.Bold),
    appBarTitle = smartisanTextStyle(R.dimen.s_text_appbar, R.dimen.s_line_appbar, FontWeight.Bold),
    sectionTitle = smartisanTextStyle(R.dimen.s_text_section, R.dimen.s_line_section, FontWeight.SemiBold),
    button = smartisanTextStyle(R.dimen.s_text_button, R.dimen.s_line_button, FontWeight.Bold),
    smallButton = smartisanTextStyle(R.dimen.s_text_small_button, R.dimen.s_line_small_button, FontWeight.Bold),
    body = smartisanTextStyle(R.dimen.s_text_body, R.dimen.s_line_body, FontWeight.Normal),
    bodyMedium = smartisanTextStyle(R.dimen.s_text_body_medium, R.dimen.s_line_body_medium, FontWeight.Normal),
    bodySmall = smartisanTextStyle(R.dimen.s_text_body_small, R.dimen.s_line_body_small, FontWeight.Normal),
    label = smartisanTextStyle(R.dimen.s_text_label, R.dimen.s_line_label, FontWeight.SemiBold),
    caption = smartisanTextStyle(R.dimen.s_text_caption, R.dimen.s_line_caption, FontWeight.Normal),
    menu = smartisanTextStyle(R.dimen.s_text_menu, R.dimen.s_line_menu, FontWeight.Normal),
    toast = smartisanTextStyle(R.dimen.s_text_toast, R.dimen.s_line_toast, FontWeight.Bold),
    mono = smartisanTextStyle(R.dimen.s_text_mono, R.dimen.s_line_mono, FontWeight.Normal, FontFamily.Monospace),
    monoSmall = smartisanTextStyle(R.dimen.s_text_mono_small, R.dimen.s_line_mono_small, FontWeight.Normal, FontFamily.Monospace),
)

@Composable
internal fun smartisanType(): SmartisanType = LocalSmartisanType.current

@Composable
private fun smartisanTypography(): Typography = Typography(
    displaySmall = smartisanTextStyle(R.dimen.s_text_status, R.dimen.s_line_status, FontWeight.Bold),
    headlineMedium = smartisanTextStyle(R.dimen.s_text_dialog, R.dimen.s_line_dialog, FontWeight.Bold),
    headlineSmall = smartisanTextStyle(R.dimen.s_text_dialog, R.dimen.s_line_dialog, FontWeight.Bold),
    titleLarge = smartisanTextStyle(R.dimen.s_text_appbar, R.dimen.s_line_appbar, FontWeight.Bold),
    titleMedium = smartisanTextStyle(R.dimen.s_text_menu, R.dimen.s_line_menu, FontWeight.Normal),
    bodyLarge = smartisanTextStyle(R.dimen.s_text_body, R.dimen.s_line_body, FontWeight.Normal),
    bodyMedium = smartisanTextStyle(R.dimen.s_text_body_medium, R.dimen.s_line_body_medium, FontWeight.Normal),
    bodySmall = smartisanTextStyle(R.dimen.s_text_body_small, R.dimen.s_line_body_small, FontWeight.Normal),
    labelLarge = smartisanTextStyle(R.dimen.s_text_small_button, R.dimen.s_line_small_button, FontWeight.Bold),
    labelMedium = smartisanTextStyle(R.dimen.s_text_label, R.dimen.s_line_label, FontWeight.SemiBold),
    labelSmall = smartisanTextStyle(R.dimen.s_text_caption, R.dimen.s_line_caption, FontWeight.Normal),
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
