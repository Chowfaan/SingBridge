package com.responseapi.singbridge

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.flow.collect

internal enum class ServiceUiState {
    Running,
    Stopped,
    Error,
}

@Composable
internal fun ServiceHero(
    state: ServiceUiState,
    port: Int,
    error: String?,
    motionEnabled: Boolean,
    onCopyAddress: () -> Unit,
) {
    val palette = LocalSmartisan.current
    val shape = RoundedCornerShape(dimensionResource(R.dimen.s_card_radius))
    val hairline = dimensionResource(R.dimen.s_hairline)
    val statusText = stringResource(
        when (state) {
            ServiceUiState.Running -> R.string.status_running
            ServiceUiState.Stopped -> R.string.status_stopped
            ServiceUiState.Error -> R.string.status_error
        }
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .shadow(
                elevation = dimensionResource(R.dimen.s_card_shadow),
                shape = shape,
                clip = false,
                ambientColor = palette.cardShadow,
                spotColor = palette.cardShadow,
            )
            .clip(shape)
            .background(palette.card)
            .border(hairline, palette.cardBorder, shape)
            .padding(dimensionResource(R.dimen.screen_padding)),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.item_spacing)),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.item_spacing)),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.small_spacing)),
                ) {
                    Text(
                        text = stringResource(R.string.service_eyebrow),
                        style = smartisanType().bodySmall,
                        color = palette.textHint,
                    )
                    Text(
                        text = statusText,
                        style = smartisanType().status,
                        color = if (state == ServiceUiState.Error) palette.errorText else palette.text,
                    )
                }
                HeroGlyph(
                    state = state,
                    motionEnabled = motionEnabled,
                )
            }
            if (state == ServiceUiState.Running) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(percent = 50))
                        .background(palette.pillBg)
                        .padding(start = dimensionResource(R.dimen.item_spacing)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.service_address, port),
                        style = smartisanType().mono,
                        color = palette.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    SmartisanIconButton(
                        iconRes = R.drawable.ic_content_copy,
                        contentDescription = stringResource(R.string.copy_addr),
                        onClick = onCopyAddress,
                    )
                }
            } else {
                Text(
                    text = if (state == ServiceUiState.Error) {
                        error.orEmpty()
                    } else {
                        stringResource(R.string.service_stopped_hint)
                    },
                    style = smartisanType().bodyMedium,
                    color = palette.textBody,
                )
            }
        }
    }
}

@Composable
private fun HeroGlyph(
    state: ServiceUiState,
    motionEnabled: Boolean,
) {
    val palette = LocalSmartisan.current
    val size = dimensionResource(R.dimen.hero_glyph_size)
    val stroke = dimensionResource(R.dimen.s_hero_stroke)
    AnimatedContent(
        targetState = state,
        transitionSpec = {
            (fadeIn(tween(120)) + scaleIn(tween(120), initialScale = 0.88f)) togetherWith fadeOut(tween(100))
        },
        label = "heroGlyph",
    ) { current ->
        val rotation = if (motionEnabled && current == ServiceUiState.Running) {
            rememberRotation()
        } else {
            0f
        }
        Canvas(Modifier.size(size)) {
            val line = stroke.toPx()
            val center = this.center
            val radius = this.size.minDimension / 2f - line / 2f
            when (current) {
                ServiceUiState.Running -> {
                    rotate(rotation, pivot = center) {
                        drawArc(
                            color = palette.accentTop,
                            startAngle = 0f,
                            sweepAngle = 270f,
                            useCenter = false,
                            topLeft = Offset(center.x - radius, center.y - radius),
                            size = Size(radius * 2f, radius * 2f),
                            style = Stroke(width = line, cap = StrokeCap.Round),
                        )
                    }
                }
                ServiceUiState.Stopped -> {
                    drawCircle(
                        color = palette.iconDisabled,
                        radius = radius,
                        center = center,
                        style = Stroke(width = line),
                    )
                }
                ServiceUiState.Error -> {
                    drawCircle(
                        color = palette.errorBottom,
                        radius = radius,
                        center = center,
                        style = Stroke(width = line),
                    )
                    drawLine(
                        color = palette.errorText,
                        start = Offset(center.x, center.y - radius * 0.42f),
                        end = Offset(center.x, center.y + radius * 0.12f),
                        strokeWidth = line,
                        cap = StrokeCap.Round,
                    )
                    drawCircle(
                        color = palette.errorText,
                        radius = line * 0.7f,
                        center = Offset(center.x, center.y + radius * 0.42f),
                    )
                }
            }
        }
    }
}

@Composable
private fun rememberRotation(): Float {
    val transition = rememberInfiniteTransition(label = "heroRotation")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5200, easing = LinearEasing)
        ),
        label = "heroRotation",
    )
    return rotation
}

@Composable
internal fun SubscriptionPanel(
    subscriptions: List<SubscriptionEntry>,
    selectedCount: Int,
    showErrors: Boolean,
    onUrlChange: (Long, String) -> Unit,
    onEnabledChange: (Long, Boolean) -> Unit,
    onAdd: () -> Unit,
    onRemove: (Long) -> Unit,
) {
    val palette = LocalSmartisan.current
    val shape = RoundedCornerShape(dimensionResource(R.dimen.s_card_radius))
    val hairline = dimensionResource(R.dimen.s_hairline)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .shadow(
                elevation = dimensionResource(R.dimen.s_card_shadow),
                shape = shape,
                clip = false,
                ambientColor = palette.cardShadow,
                spotColor = palette.cardShadow,
            )
            .clip(shape)
            .background(palette.card)
            .border(hairline, palette.cardBorder, shape)
            .padding(dimensionResource(R.dimen.screen_padding)),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.item_spacing)),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.subscription_section),
                    style = smartisanType().appBarTitle,
                    color = palette.text,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(percent = 50))
                        .background(palette.card)
                        .border(dimensionResource(R.dimen.s_hairline_thin), palette.cardBorder, RoundedCornerShape(percent = 50))
                        .padding(
                            horizontal = dimensionResource(R.dimen.item_spacing),
                            vertical = dimensionResource(R.dimen.small_spacing),
                        ),
                ) {
                    Text(
                        text = stringResource(R.string.selected_count, selectedCount),
                        style = smartisanType().label,
                        color = palette.textTitle,
                    )
                }
            }
            Text(
                text = stringResource(R.string.subscription_caption),
                style = smartisanType().caption,
                color = palette.textHint,
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.small_spacing)),
            ) {
                subscriptions.forEachIndexed { index, entry ->
                    key(entry.id) {
                        SubscriptionFieldRow(
                            entry = entry,
                            index = index,
                            showError = showErrors && entry.enabled && entry.url.isBlank(),
                            onUrlChange = { value -> onUrlChange(entry.id, value) },
                            onEnabledChange = { checked -> onEnabledChange(entry.id, checked) },
                            onAdd = onAdd,
                            onRemove = { onRemove(entry.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SubscriptionFieldRow(
    entry: SubscriptionEntry,
    index: Int,
    showError: Boolean,
    onUrlChange: (String) -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onAdd: () -> Unit,
    onRemove: () -> Unit,
) {
    val label = stringResource(R.string.subscription_label, index + 1)
    val useDescription = stringResource(R.string.use_subscription, index + 1)
    val actionDescription = if (index == 0) {
        stringResource(R.string.add_subscription)
    } else {
        stringResource(R.string.remove_subscription, index + 1)
    }
    val textState = rememberTextFieldState(entry.url)
    val latestOnUrlChange by rememberUpdatedState(onUrlChange)
    LaunchedEffect(textState) {
        snapshotFlow { textState.text.toString() }
            .collect { text -> latestOnUrlChange(text) }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = dimensionResource(R.dimen.s_row_height)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.small_spacing)),
    ) {
        SmartisanSwitch(
            checked = entry.enabled,
            onCheckedChange = onEnabledChange,
            modifier = Modifier.semantics { contentDescription = useDescription },
        )
        SmartisanTextField(
            state = textState,
            placeholder = stringResource(R.string.field_placeholder),
            contentDescription = label,
            isError = showError,
            modifier = Modifier.weight(1f),
        )
        SmartisanRoundButton(
            add = index == 0,
            contentDescription = actionDescription,
            onClick = if (index == 0) onAdd else onRemove,
        )
    }
}

@Composable
internal fun SmartisanTextField(
    state: TextFieldState,
    placeholder: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
) {
    val palette = LocalSmartisan.current
    val shape = RoundedCornerShape(dimensionResource(R.dimen.s_field_radius))
    val hairline = dimensionResource(R.dimen.s_hairline)
    val textColor = if (isError) palette.errorText else palette.text
    val borderColor = if (isError) palette.errorBorder else palette.inputBorder
    val fieldBg = if (isError) palette.errorBg else palette.inputBg
    val iconTint = if (isError) palette.errorText else palette.textHint
    Box(
        modifier = modifier
            .heightIn(min = dimensionResource(R.dimen.field_min_height))
            .clip(shape)
            .background(fieldBg)
            .drawBehind {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(palette.insetShadow, Color.Transparent),
                        startY = 0f,
                        endY = size.height * 0.4f,
                    )
                )
            }
            .border(hairline, borderColor, shape),
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicTextField(
            state = state,
            textStyle = smartisanType().body.copy(color = textColor),
            cursorBrush = SolidColor(palette.accentTop),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Done,
            ),
            lineLimits = TextFieldLineLimits.SingleLine,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { this.contentDescription = contentDescription },
            decorator = TextFieldDecorator { innerTextField ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = dimensionResource(R.dimen.item_spacing),
                            vertical = dimensionResource(R.dimen.small_spacing),
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_link),
                        contentDescription = null,
                        modifier = Modifier.size(dimensionResource(R.dimen.s_field_icon)),
                        tint = iconTint,
                    )
                    Spacer(modifier = Modifier.width(dimensionResource(R.dimen.small_spacing)))
                    Box(modifier = Modifier.weight(1f)) {
                        if (state.text.isEmpty()) {
                            Text(
                                text = placeholder,
                                style = smartisanType().body,
                                color = palette.placeholder,
                            )
                        }
                        innerTextField()
                    }
                }
            },
        )
    }
}
