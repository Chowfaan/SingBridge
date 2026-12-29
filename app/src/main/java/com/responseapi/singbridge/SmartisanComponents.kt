package com.responseapi.singbridge

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private const val PROJECTION_DECELERATION = 0.998f

private fun project(velocity: Float): Float =
    (velocity / 1000f) * PROJECTION_DECELERATION / (1f - PROJECTION_DECELERATION)

@Composable
internal fun SmartisanTopBar(
    title: String,
    collapsed: Boolean,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {},
) {
    val palette = LocalSmartisan.current
    val titleAlpha by animateFloatAsState(
        targetValue = if (collapsed) 1f else 0f,
        animationSpec = spring(dampingRatio = 1f, stiffness = 600f),
        label = "compactTitleAlpha",
    )
    val separatorAlpha by animateFloatAsState(
        targetValue = if (collapsed) 1f else 0f,
        animationSpec = spring(dampingRatio = 1f, stiffness = 600f),
        label = "topSeparatorAlpha",
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.barMaterial),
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
                    .align(Alignment.Center)
                    .alpha(titleAlpha)
                    .padding(horizontal = dimensionResource(R.dimen.s_title_side)),
                style = smartisanType().appBarTitle,
                color = palette.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = dimensionResource(R.dimen.s_appbar_edge)),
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
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(dimensionResource(R.dimen.s_hairline))
                .background(palette.separator.copy(alpha = separatorAlpha)),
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
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1f,
        animationSpec = spring(dampingRatio = 1f, stiffness = 900f),
        label = "barIconScale",
    )
    Box(
        modifier = modifier
            .size(dimensionResource(R.dimen.s_appbar_icon_slot))
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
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
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 1f, stiffness = 700f),
        label = "primaryButtonScale",
    )
    val shape = RoundedCornerShape(dimensionResource(R.dimen.s_button_radius))
    val hairline = dimensionResource(R.dimen.s_hairline)
    val height = dimensionResource(R.dimen.s_button_height)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .alpha(if (enabled) 1f else 0.35f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = dimensionResource(R.dimen.s_button_shadow),
                shape = shape,
                clip = false,
                ambientColor = palette.shadow,
                spotColor = palette.shadow,
            )
            .clip(shape)
            .background(
                if (pressed) {
                    SolidColor(palette.accentPressed)
                } else {
                    Brush.verticalGradient(listOf(palette.accentTop, palette.accentBottom))
                }
            )
            .border(hairline, palette.accentBottom, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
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
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.9f else 1f,
        animationSpec = spring(dampingRatio = 1f, stiffness = 800f),
        label = "roundButtonScale",
    )
    val hairline = dimensionResource(R.dimen.s_hairline)
    Box(
        modifier = Modifier
            .size(dimensionResource(R.dimen.s_touch_target))
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(dimensionResource(R.dimen.s_round_button_size))
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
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
    val haptics = LocalHapticFeedback.current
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
        animationSpec = spring(dampingRatio = 1f, stiffness = 500f),
        label = "switchThumb",
    )
    val position = (dragFraction ?: settled).coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .size(width, height)
            .alpha(if (enabled) 1f else 0.5f)
            .clip(CircleShape)
            .background(palette.switchTrack)
            .border(hairline, palette.switchBorder, CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCheckedChange(!checked)
                },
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
                        if (next != checked) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onCheckedChange(next)
                        }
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
                .offset(x = (width - thumbSize) * position)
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
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val scale by animateFloatAsState(
        targetValue = if (shown) 1f else 0.88f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 600f),
        label = "menuScale",
    )
    val alpha by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = spring(dampingRatio = 1f, stiffness = 700f),
        label = "menuAlpha",
    )
    Popup(
        alignment = Alignment.TopEnd,
        offset = IntOffset(0, offsetPx),
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        Column(
            modifier = Modifier
                .width(dimensionResource(R.dimen.s_menu_width))
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    this.alpha = alpha
                    transformOrigin = TransformOrigin(1f, 0f)
                }
                .shadow(
                    elevation = dimensionResource(R.dimen.s_menu_shadow),
                    shape = shape,
                    clip = false,
                    ambientColor = palette.shadow,
                    spotColor = palette.shadow,
                )
                .clip(shape)
                .background(palette.elevated)
                .border(dimensionResource(R.dimen.s_hairline_thin), palette.separator, shape),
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
    val haptics = LocalHapticFeedback.current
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
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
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
            color = if (enabled) palette.text else palette.iconDisabled,
        )
    }
}

@Composable
internal fun SmartisanMenuDivider() {
    val palette = LocalSmartisan.current
    HorizontalDivider(
        color = palette.separator,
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
        dimensionResource(R.dimen.s_hairline).toPx()
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(dimensionResource(R.dimen.s_sheet_header_height))
            .drawBehind {
                drawLine(
                    color = palette.separator,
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
            style = smartisanType().dialogTitle,
            color = palette.text,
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
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shape = RoundedCornerShape(dimensionResource(R.dimen.s_sheet_button_radius))
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(dimensionResource(R.dimen.s_sheet_button_height))
            .clip(shape)
            .background(if (pressed) palette.pressedRow else palette.card)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = smartisanType().button,
            color = palette.accentText,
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
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        modifier = modifier
            .fillMaxHeight()
            .background(if (pressed) palette.pressedRow else Color.Transparent)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = smartisanType().button,
            color = if (primary) palette.accentText else palette.text,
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
        launch { card.animateTo(1f, spring(dampingRatio = 1f, stiffness = 500f)) }
        scrim.animateTo(1f, spring(dampingRatio = 1f, stiffness = 500f))
    }
    val close: () -> Unit = {
        if (!closing) {
            closing = true
            scope.launch {
                launch { card.animateTo(0f, spring(dampingRatio = 1f, stiffness = 700f)) }
                scrim.animateTo(0f, spring(dampingRatio = 1f, stiffness = 700f))
                onDismiss()
            }
        }
    }
    BackHandler(enabled = true, onBack = close)
    val shape = RoundedCornerShape(dimensionResource(R.dimen.s_dialog_radius))
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.overlay.copy(alpha = palette.overlay.alpha * scrim.value))
            .pointerInput(Unit) { detectTapGestures { close() } },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = dimensionResource(R.dimen.s_dialog_margin))
                .widthIn(max = dimensionResource(R.dimen.s_dialog_width))
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = 0.92f + 0.08f * card.value
                    scaleY = 0.92f + 0.08f * card.value
                    alpha = card.value
                }
                .shadow(
                    elevation = dimensionResource(R.dimen.s_dialog_shadow),
                    shape = shape,
                    clip = false,
                    ambientColor = palette.shadow,
                    spotColor = palette.shadow,
                )
                .clip(shape)
                .background(palette.dialogBackground)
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
    header: (@Composable (close: () -> Unit) -> Unit)? = null,
    content: @Composable ColumnScope.(close: () -> Unit) -> Unit,
) {
    val palette = LocalSmartisan.current
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    val sheetProgress = remember { Animatable(0f) }
    val scrimProgress = remember { Animatable(0f) }
    var sheetHeight by remember { mutableIntStateOf(0) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val topShape = RoundedCornerShape(
        topStart = dimensionResource(R.dimen.s_sheet_radius),
        topEnd = dimensionResource(R.dimen.s_sheet_radius),
    )
    LaunchedEffect(Unit) {
        launch { sheetProgress.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = 350f)) }
        scrimProgress.animateTo(1f, spring(dampingRatio = 1f, stiffness = 500f))
    }
    val close: () -> Unit = {
        if (!closing) {
            closing = true
            scope.launch {
                launch { sheetProgress.animateTo(0f, spring(dampingRatio = 1f, stiffness = 700f)) }
                scrimProgress.animateTo(0f, spring(dampingRatio = 1f, stiffness = 700f))
                onDismiss()
            }
        }
    }
    BackHandler(enabled = true, onBack = close)
    val dragState = rememberDraggableState { delta ->
        dragOffset = (dragOffset + delta).coerceAtLeast(0f)
    }
    val handleDrag: suspend CoroutineScope.(Float) -> Unit = { velocity ->
        val projected = dragOffset + project(velocity)
        if (projected > sheetHeight * 0.4f || velocity > 900f) {
            animate(
                initialValue = dragOffset,
                targetValue = sheetHeight.toFloat().coerceAtLeast(1f),
                initialVelocity = velocity,
                animationSpec = spring(dampingRatio = 1f, stiffness = 500f),
            ) { value, _ -> dragOffset = value }
            onDismiss()
        } else {
            animate(
                initialValue = dragOffset,
                targetValue = 0f,
                initialVelocity = velocity,
                animationSpec = spring(dampingRatio = 0.8f, stiffness = 500f),
            ) { value, _ -> dragOffset = value }
        }
    }
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    palette.overlay.copy(
                        alpha = palette.overlay.alpha * scrimProgress.value *
                            (1f - (dragOffset / sheetHeight.coerceAtLeast(1).toFloat())).coerceIn(0f, 1f)
                    )
                )
                .pointerInput(Unit) { detectTapGestures { close() } },
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(heightFraction)
                .onSizeChanged { sheetHeight = it.height }
                .graphicsLayer {
                    translationY = (1f - sheetProgress.value) * size.height + dragOffset
                }
                .clip(topShape)
                .background(palette.sheetBody)
                .pointerInput(Unit) { detectTapGestures { } },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .draggable(
                        state = dragState,
                        orientation = Orientation.Vertical,
                        onDragStopped = handleDrag,
                    ),
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(vertical = dimensionResource(R.dimen.small_spacing))
                        .size(
                            width = dimensionResource(R.dimen.s_sheet_grabber_width),
                            height = dimensionResource(R.dimen.s_sheet_grabber_height),
                        )
                        .clip(CircleShape)
                        .background(palette.textTertiary),
                )
            }
            if (header != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .draggable(
                            state = dragState,
                            orientation = Orientation.Vertical,
                            onDragStopped = handleDrag,
                        ),
                ) {
                    header(close)
                }
            }
            content(close)
        }
    }
}
