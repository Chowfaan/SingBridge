package com.responseapi.singbridge

import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
            .clip(shape)
            .background(Brush.verticalGradient(listOf(palette.card, palette.card)))
            .border(hairline, palette.cardBorder, shape)
            .padding(dimensionResource(R.dimen.screen_padding)),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.item_spacing)),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.small_spacing)),
            ) {
                StatusDot(state = state)
                Text(
                    text = statusText,
                    style = smartisanType().status,
                    color = when (state) {
                        ServiceUiState.Error -> palette.errorText
                        ServiceUiState.Running -> palette.text
                        ServiceUiState.Stopped -> palette.textSecondary
                    },
                )
            }
            if (state == ServiceUiState.Running) {
                AddressWell(port = port, onCopyAddress = onCopyAddress)
            } else {
                Text(
                    text = if (state == ServiceUiState.Error) {
                        error.orEmpty()
                    } else {
                        stringResource(R.string.service_stopped_hint)
                    },
                    style = smartisanType().bodyMedium,
                    color = if (state == ServiceUiState.Error) palette.errorText else palette.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun StatusDot(state: ServiceUiState) {
    val palette = LocalSmartisan.current
    val color = when (state) {
        ServiceUiState.Running -> palette.accent
        ServiceUiState.Stopped -> palette.iconDisabled
        ServiceUiState.Error -> palette.error
    }
    Box(
        modifier = Modifier
            .size(dimensionResource(R.dimen.s_status_dot))
            .clip(CircleShape)
            .background(color),
    )
}

@Composable
private fun AddressWell(port: Int, onCopyAddress: () -> Unit) {
    val palette = LocalSmartisan.current
    val shape = RoundedCornerShape(dimensionResource(R.dimen.s_field_radius))
    val hairline = dimensionResource(R.dimen.s_hairline)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.inputBg)
            .drawBehind {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(palette.wellInset, Color.Transparent),
                        startY = 0f,
                        endY = size.height * 0.5f,
                    )
                )
            }
            .border(hairline, palette.cardBorder, shape)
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
            tint = palette.accent,
        )
    }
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
            .clip(shape)
            .background(palette.card)
            .border(hairline, palette.cardBorder, shape),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = dimensionResource(R.dimen.screen_padding),
                        vertical = dimensionResource(R.dimen.item_spacing),
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.subscription_section),
                    style = smartisanType().appBarTitle,
                    color = palette.text,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(R.string.selected_count, selectedCount),
                    style = smartisanType().bodyMedium,
                    color = palette.textSecondary,
                )
            }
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
                RowSeparator(inset = dimensionResource(R.dimen.screen_padding))
            }
            Text(
                text = stringResource(R.string.subscription_caption),
                style = smartisanType().caption,
                color = palette.textTertiary,
                modifier = Modifier.padding(
                    horizontal = dimensionResource(R.dimen.screen_padding),
                    vertical = dimensionResource(R.dimen.item_spacing),
                ),
            )
        }
    }
}

@Composable
private fun RowSeparator(inset: androidx.compose.ui.unit.Dp) {
    val palette = LocalSmartisan.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = inset)
            .heightIn(min = dimensionResource(R.dimen.s_hairline))
            .background(palette.separator),
    )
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
            .heightIn(min = dimensionResource(R.dimen.s_row_height))
            .padding(horizontal = dimensionResource(R.dimen.screen_padding)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.item_spacing)),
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
    val fieldBg = if (isError) palette.errorBg else palette.inputBg
    val borderColor = if (isError) palette.error else palette.cardBorder
    val iconTint = if (isError) palette.errorText else palette.textTertiary
    Box(
        modifier = modifier
            .heightIn(min = dimensionResource(R.dimen.field_min_height))
            .clip(shape)
            .background(fieldBg)
            .drawBehind {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(palette.wellInset, Color.Transparent),
                        startY = 0f,
                        endY = size.height * 0.5f,
                    )
                )
            }
            .border(hairline, borderColor, shape),
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicTextField(
            state = state,
            textStyle = smartisanType().body.copy(color = textColor),
            cursorBrush = SolidColor(palette.accent),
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
                            vertical = dimensionResource(R.dimen.item_spacing),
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
