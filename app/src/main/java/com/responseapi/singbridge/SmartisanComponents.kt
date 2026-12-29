package com.responseapi.singbridge

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.launch

private val SmartisanDecelEasing = CubicBezierEasing(0.5f, 1f, 0.89f, 1f)
private val SmartisanAccelEasing = CubicBezierEasing(0.11f, 0f, 0.5f, 0f)

@Composable
internal fun SmartisanTopBar(
    title: String,
    actions: @Composable () -> Unit = {},
) {
    val palette = LocalSmartisan.current
    val shadowHeight = dimensionResource(R.dimen.s_appbar_shadow_height)
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.appBar),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(dimensionResource(R.dimen.s_appbar_height)),
            ) {
                Text(
                    text = title,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(
                            start = dimensionResource(R.dimen.screen_padding),
                            end = dimensionResource(R.dimen.s_title_side),
                        ),
                    style = smartisanType().appBarTitle,
                    color = palette.textTitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = dimensionResource(R.dimen.s_appbar_edge)),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(
                            dimensionResource(R.dimen.s_appbar_icon_gap)
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        actions()
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(shadowHeight)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(palette.appBarShadow, palette.appBarShadowMid, Color.Transparent),
                    )
                ),
        )
    }
}

@Composable
internal fun SmartisanIconButton(
    iconRes: Int,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color? = null,
) {
    val palette = LocalSmartisan.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 1.33f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 800f),
        label = "barIconScale",
    )
    Box(
        modifier = modifier
            .size(dimensionResource(R.dimen.s_appbar_icon_slot))
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            modifier = Modifier
                .size(dimensionResource(R.dimen.s_appbar_icon_size))
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
            tint = if (pressed) palette.iconPressed else (tint ?: palette.icon),
        )
    }
}

@Composable
internal fun SmartisanPrimaryButton(
    text: String,
    iconRes: Int?,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalSmartisan.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shape = RoundedCornerShape(dimensionResource(R.dimen.s_button_radius))
    val hairline = dimensionResource(R.dimen.s_hairline)
    val height = dimensionResource(R.dimen.s_button_height)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .alpha(if (enabled) 1f else 0.3f)
            .shadow(
                elevation = dimensionResource(R.dimen.s_button_shadow),
                shape = shape,
                clip = false,
                ambientColor = palette.cardShadow,
                spotColor = palette.cardShadow,
            )
            .clip(shape)
            .background(
                if (pressed) {
                    SolidColor(palette.accentPressed)
                } else {
                    Brush.verticalGradient(listOf(palette.accentTop, palette.accentBottom))
                }
            )
            .border(
                width = hairline,
                color = if (pressed) palette.accentPressedBorder else palette.accentBorder,
                shape = shape,
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(
                dimensionResource(R.dimen.small_spacing)
            ),
        ) {
            if (iconRes != null) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(dimensionResource(R.dimen.s_button_icon)),
                    tint = palette.onAccent,
                )
            }
            Text(
                text = text,
                style = smartisanType().button,
                color = palette.onAccent,
            )
        }
    }
}

@Composable
internal fun SmartisanRoundButton(
    add: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val palette = LocalSmartisan.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val hairline = dimensionResource(R.dimen.s_hairline)
    Box(
        modifier = Modifier
            .size(dimensionResource(R.dimen.s_touch_target))
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(dimensionResource(R.dimen.s_round_button_size))
                .shadow(
                    elevation = dimensionResource(R.dimen.s_round_button_shadow),
                    shape = CircleShape,
                    clip = false,
                    ambientColor = palette.thumbShadow,
                    spotColor = palette.thumbShadow,
                )
                .clip(CircleShape)
                .background(
                    if (pressed) {
                        SolidColor(if (add) palette.greenPressed else palette.removePressed)
                    } else {
                        Brush.verticalGradient(
                            listOf(
                                if (add) palette.greenTop else palette.removeTop,
                                if (add) palette.greenBottom else palette.removeBottom,
                            )
                        )
                    }
                )
                .border(hairline, if (add) palette.greenBorder else palette.removeBorder, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            val barWidth = dimensionResource(R.dimen.s_round_button_glyph)
            val barHeight = dimensionResource(R.dimen.s_round_button_glyph_height)
            Canvas(Modifier.size(dimensionResource(R.dimen.s_round_button_size))) {
                val w = size.width
                val h = size.height
                val barW = barWidth.toPx()
                val barH = barHeight.toPx()
                val radius = CornerRadius(barH / 2f, barH / 2f)
                drawRoundRect(
                    color = palette.onAccent,
                    topLeft = Offset((w - barW) / 2f, (h - barH) / 2f),
                    size = Size(barW, barH),
                    cornerRadius = radius,
                )
                if (add) {
                    drawRoundRect(
                        color = palette.onAccent,
                        topLeft = Offset((w - barH) / 2f, (h - barW) / 2f),
                        size = Size(barH, barW),
                        cornerRadius = radius,
                    )
                }
            }
        }
    }
}

@Composable
internal fun SmartisanSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val palette = LocalSmartisan.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val width = dimensionResource(R.dimen.s_switch_width)
    val height = dimensionResource(R.dimen.s_switch_height)
    val thumbSize = dimensionResource(R.dimen.s_switch_thumb)
    val dotSize = dimensionResource(R.dimen.s_switch_dot)
    val hairline = dimensionResource(R.dimen.s_hairline)
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val settled by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = tween(70, easing = LinearEasing),
        label = "switchThumb",
    )
    val position = dragFraction ?: settled
    Box(
        modifier = modifier
            .size(width, height)
            .alpha(if (enabled) 1f else 0.75f)
            .clip(CircleShape)
            .background(palette.switchTrack)
            .drawBehind {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(palette.insetShadow, Color.Transparent),
                        startY = 0f,
                        endY = size.height * 0.6f,
                    )
                )
            }
            .border(hairline, palette.switchBorder, CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = { onCheckedChange(!checked) },
            )
            .pointerInput(enabled, checked) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { dragFraction = if (checked) 1f else 0f },
                    onHorizontalDrag = { change, amount ->
                        change.consume()
                        dragFraction = ((dragFraction ?: 0f) + amount / size.width).coerceIn(0f, 1f)
                    },
                    onDragEnd = {
                        val next = (dragFraction ?: 0f) >= 0.5f
                        dragFraction = null
                        if (next != checked) onCheckedChange(next)
                    },
                    onDragCancel = { dragFraction = null },
                )
            },
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(
                    start = if (checked) {
                        dimensionResource(R.dimen.s_switch_dot_on_inset)
                    } else {
                        dimensionResource(R.dimen.s_switch_dot_off_inset)
                    }
                )
                .size(dotSize)
                .clip(CircleShape)
                .background(
                    if (checked) {
                        Brush.verticalGradient(listOf(palette.switchDotOnTop, palette.switchDotOnBottom))
                    } else {
                        SolidColor(palette.switchDotOff)
                    }
                )
                .border(
                    hairline,
                    if (checked) palette.switchDotOnBorder else palette.switchDotOffBorder,
                    CircleShape,
                ),
        )
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = (width - thumbSize) * position)
                .size(thumbSize)
                .shadow(
                    elevation = dimensionResource(R.dimen.s_switch_thumb_shadow),
                    shape = CircleShape,
                    clip = false,
                    ambientColor = palette.thumbShadow,
                    spotColor = palette.thumbShadow,
                )
                .clip(CircleShape)
                .background(
                    if (pressed) {
                        Brush.verticalGradient(
                            listOf(palette.switchThumbPressedTop, palette.switchThumbPressedBottom)
                        )
                    } else {
                        Brush.verticalGradient(listOf(palette.switchThumbTop, palette.switchThumbBottom))
                    }
                )
                .border(hairline, palette.switchBorder, CircleShape),
        )
    }
}

@Composable
internal fun SmartisanToast(
    text: String,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSmartisan.current
    val shape = RoundedCornerShape(dimensionResource(R.dimen.s_toast_radius))
    Text(
        text = text,
        modifier = modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(palette.toastTop, palette.toastBottom)))
            .border(dimensionResource(R.dimen.s_hairline_thin), palette.toastBorder, shape)
            .padding(
                horizontal = dimensionResource(R.dimen.s_toast_padding_h),
                vertical = dimensionResource(R.dimen.s_toast_padding_v),
            ),
        style = smartisanType().toast,
        color = palette.toastText,
        maxLines = 1,
    )
}

@Composable
internal fun SmartisanMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!expanded) return
    val palette = LocalSmartisan.current
    val shape = RoundedCornerShape(dimensionResource(R.dimen.s_menu_radius))
    val offsetDp = dimensionResource(R.dimen.s_menu_offset)
    val offsetPx = with(LocalDensity.current) { offsetDp.roundToPx() }
    Popup(
        alignment = Alignment.TopEnd,
        offset = IntOffset(0, offsetPx),
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        Column(
            modifier = Modifier
                .width(dimensionResource(R.dimen.s_menu_width))
                .shadow(
                    elevation = dimensionResource(R.dimen.s_menu_shadow),
                    shape = shape,
                    clip = false,
                    ambientColor = palette.cardShadow,
                    spotColor = palette.cardShadow,
                )
                .clip(shape)
                .background(palette.card)
                .border(dimensionResource(R.dimen.s_hairline_thin), palette.cardBorder, shape),
            content = content,
        )
    }
}

@Composable
internal fun SmartisanMenuItem(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    iconRes: Int? = null,
) {
    val palette = LocalSmartisan.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(dimensionResource(R.dimen.s_menu_item_height))
            .background(if (pressed && enabled) palette.pressedRow else Color.Transparent)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = dimensionResource(R.dimen.s_menu_padding)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.small_spacing)),
    ) {
        if (iconRes != null) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.size(dimensionResource(R.dimen.s_menu_icon)),
                tint = if (enabled) palette.icon else palette.iconDisabled,
            )
        }
        Text(
            text = text,
            style = smartisanType().menu,
            color = if (enabled) palette.textTitle else palette.iconDisabled,
        )
    }
}

@Composable
internal fun SmartisanMenuDivider() {
    val palette = LocalSmartisan.current
    HorizontalDivider(
        color = palette.divider,
        thickness = dimensionResource(R.dimen.s_hairline),
    )
}

@Composable
internal fun SmartisanSheetHeader(
    title: String,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val palette = LocalSmartisan.current
    val hairlinePx = with(LocalDensity.current) {
        dimensionResource(R.dimen.s_hairline_thin).toPx()
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(dimensionResource(R.dimen.s_sheet_header_height))
            .background(Brush.verticalGradient(listOf(palette.sheetHeaderTop, palette.sheetHeaderBottom)))
            .drawBehind {
                drawLine(
                    color = palette.sheetHeaderBorder,
                    start = Offset(0f, size.height),
                    end = Offset(size.width, size.height),
                    strokeWidth = hairlinePx,
                )
            },
    ) {
        if (leading != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = dimensionResource(R.dimen.s_appbar_edge)),
            ) {
                leading()
            }
        }
        Text(
            text = title,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = dimensionResource(R.dimen.s_sheet_title_side)),
            style = smartisanType().smallButton,
            color = palette.textBody,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (trailing != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = dimensionResource(R.dimen.s_appbar_edge)),
            ) {
                trailing()
            }
        }
    }
}

@Composable
internal fun SmartisanSheetButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSmartisan.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shape = RoundedCornerShape(dimensionResource(R.dimen.s_sheet_button_radius))
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(dimensionResource(R.dimen.s_sheet_button_height))
            .clip(shape)
            .background(if (pressed) palette.pressedRow else palette.card)
            .border(dimensionResource(R.dimen.s_hairline), palette.cardBorder, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = smartisanType().button,
            color = palette.textTitle,
        )
    }
}

@Composable
internal fun SmartisanDialogButton(
    text: String,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSmartisan.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        modifier = modifier
            .fillMaxHeight()
            .background(if (pressed) palette.dialogActionPressed else palette.dialogAction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = smartisanType().smallButton,
            color = if (primary) palette.dialogActionText else palette.textTitle,
        )
    }
}

@Composable
internal fun SmartisanDialogFrame(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.(close: () -> Unit) -> Unit,
) {
    val palette = LocalSmartisan.current
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    val scrim = remember { Animatable(0f) }
    val card = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { card.animateTo(1f, tween(120, easing = SmartisanDecelEasing)) }
        scrim.animateTo(1f, tween(200, easing = SmartisanDecelEasing))
    }
    val close: () -> Unit = {
        if (!closing) {
            closing = true
            scope.launch {
                launch { card.animateTo(0f, tween(100, easing = SmartisanAccelEasing)) }
                scrim.animateTo(0f, tween(200, easing = SmartisanAccelEasing))
                onDismiss()
            }
        }
    }
    BackHandler(enabled = true, onBack = close)
    val shape = RoundedCornerShape(dimensionResource(R.dimen.s_dialog_radius))
    val hairlinePx = with(LocalDensity.current) {
        dimensionResource(R.dimen.s_hairline).toPx()
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.6f * scrim.value))
            .pointerInput(Unit) { detectTapGestures { close() } },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = dimensionResource(R.dimen.s_dialog_margin))
                .widthIn(max = dimensionResource(R.dimen.s_dialog_width))
                .fillMaxWidth()
                .graphicsLayer {
                    val scale = 0.88f + 0.12f * card.value
                    scaleX = scale
                    scaleY = scale
                    alpha = card.value
                }
                .shadow(
                    elevation = dimensionResource(R.dimen.s_dialog_shadow),
                    shape = shape,
                    clip = false,
                    ambientColor = palette.cardShadow,
                    spotColor = palette.cardShadow,
                )
                .clip(shape)
                .background(palette.card)
                .pointerInput(Unit) { detectTapGestures { } },
        ) {
            content(close)
        }
    }
}

@Composable
internal fun SmartisanSheetFrame(
    onDismiss: () -> Unit,
    heightFraction: Float,
    content: @Composable ColumnScope.(close: () -> Unit) -> Unit,
) {
    val palette = LocalSmartisan.current
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    val sheetProgress = remember { Animatable(0f) }
    val scrimProgress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { sheetProgress.animateTo(1f, tween(300, easing = SmartisanDecelEasing)) }
        scrimProgress.animateTo(1f, tween(200, easing = SmartisanDecelEasing))
    }
    val close: () -> Unit = {
        if (!closing) {
            closing = true
            scope.launch {
                launch { sheetProgress.animateTo(0f, tween(250, easing = SmartisanAccelEasing)) }
                scrimProgress.animateTo(0f, tween(200, easing = SmartisanAccelEasing))
                onDismiss()
            }
        }
    }
    BackHandler(enabled = true, onBack = close)
    val topShape = RoundedCornerShape(
        topStart = dimensionResource(R.dimen.s_sheet_radius),
        topEnd = dimensionResource(R.dimen.s_sheet_radius),
    )
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.6f * scrimProgress.value))
                .pointerInput(Unit) { detectTapGestures { close() } },
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(heightFraction)
                .graphicsLayer { translationY = (1f - sheetProgress.value) * size.height }
                .clip(topShape)
                .background(palette.sheetBody)
                .pointerInput(Unit) { detectTapGestures { } },
        ) {
            content(close)
        }
    }
}
