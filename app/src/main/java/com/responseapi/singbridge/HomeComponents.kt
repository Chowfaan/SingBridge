package com.responseapi.singbridge

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.flow.collect

internal enum class ServiceUiState {
    Running,
    Stopped,
    Error,
}

private data class HeroPalette(
    val container: Color,
    val content: Color,
    val accent: Color,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BrandMark() {
    val size = dimensionResource(R.dimen.brand_mark_size)
    Box(
        modifier = Modifier
            .size(size)
            .background(
                color = MaterialTheme.colorScheme.tertiary,
                shape = MaterialShapes.Clover4Leaf.toShape(),
            )
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ServiceHero(
    state: ServiceUiState,
    port: Int,
    error: String?,
    motionEnabled: Boolean,
    onCopyAddress: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val palette = when (state) {
        ServiceUiState.Running -> HeroPalette(
            container = colors.primaryContainer,
            content = colors.onPrimaryContainer,
            accent = colors.tertiary,
        )
        ServiceUiState.Stopped -> HeroPalette(
            container = colors.surfaceContainerHigh,
            content = colors.onSurface,
            accent = colors.tertiary,
        )
        ServiceUiState.Error -> HeroPalette(
            container = colors.errorContainer,
            content = colors.onErrorContainer,
            accent = colors.onErrorContainer,
        )
    }
    val container by animateColorAsState(
        targetValue = palette.container,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Color>(),
        label = "heroContainer",
    )
    val content by animateColorAsState(
        targetValue = palette.content,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Color>(),
        label = "heroContent",
    )
    val accent by animateColorAsState(
        targetValue = palette.accent,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Color>(),
        label = "heroAccent",
    )
    val statusText = stringResource(
        when (state) {
            ServiceUiState.Running -> R.string.status_running
            ServiceUiState.Stopped -> R.string.status_stopped
            ServiceUiState.Error -> R.string.status_error
        }
    )
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = MaterialTheme.shapes.extraExtraLarge,
        color = container,
        contentColor = content,
    ) {
        Column(
            modifier = Modifier.padding(
                dimensionResource(R.dimen.screen_padding)
            ),
            verticalArrangement = Arrangement.spacedBy(
                dimensionResource(R.dimen.item_spacing)
            ),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(
                    dimensionResource(R.dimen.item_spacing)
                ),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(
                        dimensionResource(R.dimen.small_spacing)
                    ),
                ) {
                    Text(
                        text = stringResource(R.string.service_eyebrow),
                        style = MaterialTheme.typography.labelLarge,
                        color = content.copy(alpha = 0.78f),
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.displaySmallEmphasized,
                        color = content,
                    )
                }
                HeroGlyph(
                    state = state,
                    color = accent,
                    motionEnabled = motionEnabled,
                )
            }
            if (state == ServiceUiState.Running) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape,
                    color = content.copy(alpha = 0.14f),
                    contentColor = content,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.service_address, port),
                            style = MaterialTheme.typography.bodyMedium,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(
                                    start = dimensionResource(R.dimen.item_spacing)
                                ),
                        )
                        IconButton(
                            onClick = onCopyAddress,
                            shapes = IconButtonDefaults.shapes(),
                            colors = IconButtonDefaults.iconButtonColors(
                                contentColor = content
                            ),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_content_copy),
                                contentDescription = stringResource(R.string.copy_addr),
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = if (state == ServiceUiState.Error) {
                        error.orEmpty()
                    } else {
                        stringResource(R.string.service_stopped_hint)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = content,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HeroGlyph(
    state: ServiceUiState,
    color: Color,
    motionEnabled: Boolean,
) {
    val size = dimensionResource(R.dimen.hero_glyph_size)
    AnimatedContent(
        targetState = state,
        label = "heroGlyph",
    ) { current ->
        when (current) {
            ServiceUiState.Running -> RunningHeroGlyph(
                color = color,
                size = size,
                motionEnabled = motionEnabled,
            )
            ServiceUiState.Stopped -> Box(
                modifier = Modifier
                    .size(size)
                    .background(
                        color = color.copy(alpha = 0.72f),
                        shape = MaterialShapes.SoftBurst.toShape(),
                    )
            )
            ServiceUiState.Error -> Box(
                modifier = Modifier
                    .size(size)
                    .background(
                        color = color,
                        shape = MaterialShapes.Burst.toShape(),
                    )
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RunningHeroGlyph(
    color: Color,
    size: Dp,
    motionEnabled: Boolean,
) {
    val shape = MaterialShapes.Cookie9Sided.toShape()
    val rotation = if (motionEnabled) rememberRotation() else 0f
    Box(
        modifier = Modifier
            .size(size)
            .rotate(rotation)
            .background(color, shape)
    )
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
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
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = MaterialTheme.shapes.extraLarge,
        color = colors.surfaceContainerLow,
        contentColor = colors.onSurface,
    ) {
        Column(
            modifier = Modifier.padding(
                dimensionResource(R.dimen.item_spacing)
            ),
            verticalArrangement = Arrangement.spacedBy(
                dimensionResource(R.dimen.item_spacing)
            ),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.subscription_section),
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    shape = CircleShape,
                    color = colors.secondaryContainer,
                    contentColor = colors.onSecondaryContainer,
                ) {
                    Text(
                        text = stringResource(R.string.selected_count, selectedCount),
                        style = MaterialTheme.typography.labelLargeEmphasized,
                        modifier = Modifier.padding(
                            horizontal = dimensionResource(R.dimen.item_spacing),
                            vertical = dimensionResource(R.dimen.small_spacing),
                        ),
                    )
                }
            }
            Text(
                text = stringResource(R.string.subscription_caption),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(
                    dimensionResource(R.dimen.small_spacing)
                )
            ) {
                subscriptions.forEachIndexed { index, entry ->
                    key(entry.id) {
                        SubscriptionFieldRow(
                            entry = entry,
                            index = index,
                            showError = showErrors && entry.enabled && entry.url.isBlank(),
                            onUrlChange = { value -> onUrlChange(entry.id, value) },
                            onEnabledChange = { checked ->
                                onEnabledChange(entry.id, checked)
                            },
                            onAdd = onAdd,
                            onRemove = { onRemove(entry.id) },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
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
    val colors = MaterialTheme.colorScheme
    val fieldColor by animateColorAsState(
        targetValue = if (showError) colors.errorContainer else colors.surfaceContainerHighest,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Color>(),
        label = "fieldColor",
    )
    val fieldContent by animateColorAsState(
        targetValue = if (showError) colors.onErrorContainer else colors.onSurface,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Color>(),
        label = "fieldContent",
    )
    val fieldHint by animateColorAsState(
        targetValue = if (showError) colors.onErrorContainer else colors.onSurfaceVariant,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Color>(),
        label = "fieldHint",
    )
    val label = stringResource(R.string.subscription_label, index + 1)
    val useDescription = stringResource(R.string.use_subscription, index + 1)
    val actionDescription = if (index == 0) {
        stringResource(R.string.add_subscription)
    } else {
        stringResource(R.string.remove_subscription, index + 1)
    }
    val fieldMinHeight = dimensionResource(R.dimen.field_min_height)
    val textState = rememberTextFieldState(entry.url)
    val latestOnUrlChange by rememberUpdatedState(onUrlChange)
    LaunchedEffect(textState) {
        snapshotFlow { textState.text.toString() }
            .collect { text -> latestOnUrlChange(text) }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(
            dimensionResource(R.dimen.small_spacing)
        ),
    ) {
        Checkbox(
            checked = entry.enabled,
            onCheckedChange = onEnabledChange,
            colors = CheckboxDefaults.colors(
                checkedColor = colors.primary,
                uncheckedColor = colors.onSurfaceVariant,
                checkmarkColor = colors.onPrimary,
            ),
            modifier = Modifier.semantics {
                contentDescription = useDescription
            },
        )
        Surface(
            modifier = Modifier.weight(1f),
            shape = CircleShape,
            color = fieldColor,
            contentColor = fieldContent,
        ) {
            BasicTextField(
                state = textState,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = fieldContent),
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Done,
                ),
                lineLimits = TextFieldLineLimits.SingleLine,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        contentDescription = label
                    },
                decorator = TextFieldDecorator { innerTextField ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = fieldMinHeight)
                            .padding(
                                horizontal = dimensionResource(R.dimen.item_spacing),
                                vertical = dimensionResource(R.dimen.item_spacing),
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_link),
                            contentDescription = null,
                            tint = fieldHint,
                        )
                        Spacer(
                            modifier = Modifier.width(
                                dimensionResource(R.dimen.small_spacing)
                            )
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            if (textState.text.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.field_placeholder),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = fieldHint,
                                )
                            }
                            innerTextField()
                        }
                    }
                },
            )
        }
        FilledTonalIconButton(
            onClick = if (index == 0) onAdd else onRemove,
            shapes = IconButtonDefaults.shapes(),
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = if (index == 0) colors.tertiaryContainer
                else colors.surfaceContainerHighest,
                contentColor = if (index == 0) colors.onTertiaryContainer
                else colors.onSurfaceVariant,
            ),
        ) {
            Icon(
                painter = painterResource(
                    if (index == 0) R.drawable.ic_add else R.drawable.ic_close
                ),
                contentDescription = actionDescription,
            )
        }
    }
}
