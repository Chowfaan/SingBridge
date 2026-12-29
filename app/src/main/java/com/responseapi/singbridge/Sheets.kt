package com.responseapi.singbridge

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign

private const val SHEET_HEIGHT_FRACTION = 0.85f

private enum class AboutPage {
    About,
    License,
    ThirdParty,
}

@Composable
fun LogSheet(
    logText: String,
    onDismiss: () -> Unit,
    onCopy: () -> Unit,
) {
    val palette = LocalSmartisan.current
    val scrollState = rememberScrollState()
    LaunchedEffect(Unit) {
        withFrameNanos { }
        scrollState.scrollTo(scrollState.maxValue)
    }
    SmartisanSheetFrame(
        onDismiss = onDismiss,
        heightFraction = SHEET_HEIGHT_FRACTION,
        header = { close ->
            SmartisanSheetHeader(
                title = stringResource(R.string.log_title),
                leading = {
                    SmartisanIconButton(
                        iconRes = R.drawable.ic_close,
                        contentDescription = stringResource(R.string.close),
                        onClick = close,
                    )
                },
                trailing = {
                    SmartisanHeaderTextButton(
                        text = stringResource(R.string.copy_log),
                        iconRes = R.drawable.ic_content_copy,
                        onClick = onCopy,
                    )
                },
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.sheetBody)
                .padding(dimensionResource(R.dimen.s_sheet_padding)),
        ) {
            if (logText.isBlank()) {
                Text(
                    text = stringResource(R.string.log_empty),
                    style = smartisanType().bodyMedium,
                    color = palette.textSecondary,
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    SelectionContainer {
                        Text(
                            text = logText,
                            style = smartisanType().monoSmall,
                            color = palette.textSecondary,
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(scrollState),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AboutSheet(
    onDismiss: () -> Unit,
    onOpenRepository: () -> Unit,
) {
    val palette = LocalSmartisan.current
    val context = LocalContext.current
    val licenseText = remember {
        readAsset(context, "LICENSE.txt")
    }
    val noticeText = remember {
        readAsset(context, "NOTICE.txt")
    }
    val thirdPartyText = remember {
        readAsset(context, "THIRD_PARTY_NOTICES.txt")
    }
    val projectText = remember(licenseText, noticeText) {
        licenseText + "\n\n" + noticeText
    }
    var page by remember { mutableStateOf(AboutPage.About) }
    BackHandler(enabled = page != AboutPage.About) {
        page = AboutPage.About
    }
    SmartisanSheetFrame(
        onDismiss = onDismiss,
        heightFraction = SHEET_HEIGHT_FRACTION,
        header = { close ->
            SmartisanSheetHeader(
                title = stringResource(
                    when (page) {
                        AboutPage.About -> R.string.about_title
                        AboutPage.License -> R.string.license_title
                        AboutPage.ThirdParty -> R.string.third_party_title
                    }
                ),
                leading = if (page != AboutPage.About) {
                    {
                        SmartisanIconButton(
                            iconRes = R.drawable.ic_arrow_back,
                            contentDescription = stringResource(R.string.about_back),
                            onClick = { page = AboutPage.About },
                        )
                    }
                } else {
                    null
                },
                trailing = {
                    SmartisanIconButton(
                        iconRes = R.drawable.ic_close,
                        contentDescription = stringResource(R.string.close),
                        onClick = close,
                    )
                },
            )
        },
    ) {
        AnimatedContent(
            targetState = page,
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.sheetBody)
                .weight(1f),
            transitionSpec = {
                val forward = targetState.ordinal > initialState.ordinal
                val enter = if (forward) {
                    slideInHorizontally(tween(220)) { it / 3 } + fadeIn(tween(180))
                } else {
                    slideInHorizontally(tween(220)) { -it / 3 } + fadeIn(tween(180))
                }
                val exit = if (forward) {
                    slideOutHorizontally(tween(180)) { -it / 3 } + fadeOut(tween(140))
                } else {
                    slideOutHorizontally(tween(180)) { it / 3 } + fadeOut(tween(140))
                }
                enter togetherWith exit
            },
            label = "aboutPage",
        ) { current ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(dimensionResource(R.dimen.s_sheet_padding)),
                verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.item_spacing)),
            ) {
                when (current) {
                    AboutPage.About -> AboutContent(
                        onOpenRepository = onOpenRepository,
                        onOpenLicense = { page = AboutPage.License },
                        onOpenThirdParty = { page = AboutPage.ThirdParty },
                    )
                    AboutPage.License -> DocumentText(projectText)
                    AboutPage.ThirdParty -> DocumentText(thirdPartyText)
                }
            }
        }
    }
}

@Composable
private fun AboutContent(
    onOpenRepository: () -> Unit,
    onOpenLicense: () -> Unit,
    onOpenThirdParty: () -> Unit,
) {
    val palette = LocalSmartisan.current
    Text(
        text = stringResource(R.string.app_name),
        style = smartisanType().dialogTitle,
        color = palette.text,
    )
    Text(
        text = stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
        style = smartisanType().bodyMedium,
        color = palette.textSecondary,
    )
    Text(
        text = stringResource(R.string.about_description),
        style = smartisanType().bodyMedium,
        color = palette.textSecondary,
    )
    HorizontalDivider(
        color = palette.separator,
        thickness = dimensionResource(R.dimen.s_hairline),
    )
    Text(
        text = stringResource(R.string.about_author),
        style = smartisanType().body,
        color = palette.text,
    )
    Text(
        text = stringResource(R.string.about_copyright),
        style = smartisanType().bodyMedium,
        color = palette.textSecondary,
    )
    Text(
        text = stringResource(R.string.about_license),
        style = smartisanType().bodyMedium,
        color = palette.textSecondary,
    )
    Text(
        text = stringResource(R.string.about_source),
        style = smartisanType().body,
        color = palette.accentText,
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(R.string.about_repo),
            style = smartisanType().body,
            color = palette.text,
            modifier = Modifier.weight(1f),
        )
        SmartisanIconButton(
            iconRes = R.drawable.ic_open_in_new,
            contentDescription = stringResource(R.string.about_repo_open),
            onClick = onOpenRepository,
        )
    }
    SmartisanSheetButton(
        text = stringResource(R.string.about_view_license),
        onClick = onOpenLicense,
    )
    SmartisanSheetButton(
        text = stringResource(R.string.about_view_third_party),
        onClick = onOpenThirdParty,
    )
    Text(
        text = stringResource(R.string.about_tech),
        style = smartisanType().caption,
        color = palette.textTertiary,
    )
}

@Composable
private fun DocumentText(text: String) {
    val palette = LocalSmartisan.current
    SelectionContainer {
        Text(
            text = text,
            style = smartisanType().monoSmall,
            color = palette.textSecondary,
        )
    }
}

@Composable
private fun SmartisanHeaderTextButton(
    text: String,
    iconRes: Int,
    onClick: () -> Unit,
) {
    val palette = LocalSmartisan.current
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(dimensionResource(R.dimen.s_menu_radius)))
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(
                horizontal = dimensionResource(R.dimen.small_spacing),
                vertical = dimensionResource(R.dimen.small_spacing),
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.small_spacing)),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = palette.accentText,
            modifier = Modifier.size(dimensionResource(R.dimen.s_menu_icon)),
        )
        Text(
            text = text,
            style = smartisanType().bodySmall,
            color = palette.accentText,
        )
    }
}

@Composable
fun UsageDialog(onDismiss: () -> Unit) {
    val palette = LocalSmartisan.current
    SmartisanDialogFrame(onDismiss = onDismiss) { close ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    top = dimensionResource(R.dimen.s_dialog_body_padding),
                    bottom = dimensionResource(R.dimen.s_dialog_body_padding),
                    start = dimensionResource(R.dimen.s_dialog_body_padding),
                    end = dimensionResource(R.dimen.s_dialog_body_padding),
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.menu_help),
                style = smartisanType().dialogTitle,
                color = palette.text,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.usage),
                style = smartisanType().bodySmall,
                color = palette.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = dimensionResource(R.dimen.item_spacing)),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(dimensionResource(R.dimen.s_hairline))
                .background(palette.separator),
        )
        SmartisanDialogButton(
            text = stringResource(R.string.help_confirm),
            primary = true,
            onClick = close,
            modifier = Modifier
                .fillMaxWidth()
                .height(dimensionResource(R.dimen.s_dialog_button_height)),
        )
    }
}

private fun readAsset(context: Context, name: String): String =
    runCatching {
        context.assets.open(name).bufferedReader().use { it.readText() }
    }.getOrElse {
        context.getString(R.string.license_load_error)
    }
