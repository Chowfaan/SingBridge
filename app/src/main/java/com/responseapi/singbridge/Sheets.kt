package com.responseapi.singbridge

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily

private const val SHEET_HEIGHT_FRACTION = 0.85f

private enum class AboutPage {
    About,
    License,
    ThirdParty,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun rememberFullSheetState(): SheetState = rememberBottomSheetState(
    initialValue = SheetValue.Hidden,
    enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LogSheet(
    logText: String,
    onDismiss: () -> Unit,
    onCopy: () -> Unit,
) {
    val sheetState = rememberFullSheetState()
    val scrollState = rememberScrollState()
    LaunchedEffect(Unit) {
        withFrameNanos { }
        scrollState.scrollTo(scrollState.maxValue)
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(SHEET_HEIGHT_FRACTION)
                .padding(
                    horizontal = dimensionResource(R.dimen.screen_padding),
                    vertical = dimensionResource(R.dimen.item_spacing),
                )
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.log_title),
                    style = MaterialTheme.typography.headlineSmallEmphasized,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = onCopy,
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_content_copy),
                        contentDescription = null,
                    )
                    Spacer(
                        modifier = Modifier.width(
                            dimensionResource(R.dimen.small_spacing)
                        )
                    )
                    Text(stringResource(R.string.copy_log))
                }
            }
            HorizontalDivider()
            Spacer(
                modifier = Modifier.height(
                    dimensionResource(R.dimen.item_spacing)
                )
            )
            if (logText.isBlank()) {
                Text(
                    text = stringResource(R.string.log_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AboutSheet(
    onDismiss: () -> Unit,
    onOpenRepository: () -> Unit,
) {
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
    val sheetState = rememberFullSheetState()
    BackHandler(enabled = page != AboutPage.About) {
        page = AboutPage.About
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(SHEET_HEIGHT_FRACTION)
                .padding(
                    horizontal = dimensionResource(R.dimen.screen_padding),
                    vertical = dimensionResource(R.dimen.item_spacing),
                )
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (page != AboutPage.About) {
                    IconButton(
                        onClick = { page = AboutPage.About },
                        shapes = IconButtonDefaults.shapes(),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.about_back),
                        )
                    }
                }
                Text(
                    text = stringResource(
                        when (page) {
                            AboutPage.About -> R.string.about_title
                            AboutPage.License -> R.string.license_title
                            AboutPage.ThirdParty -> R.string.third_party_title
                        }
                    ),
                    style = MaterialTheme.typography.headlineSmallEmphasized,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(
                modifier = Modifier.height(
                    dimensionResource(R.dimen.item_spacing)
                )
            )
            AnimatedContent(
                targetState = page,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                label = "aboutPage",
            ) { current ->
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AboutContent(
    onOpenRepository: () -> Unit,
    onOpenLicense: () -> Unit,
    onOpenThirdParty: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(
            dimensionResource(R.dimen.item_spacing)
        ),
    ) {
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineMediumEmphasized,
        )
        Text(
            text = stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = stringResource(R.string.about_description),
            style = MaterialTheme.typography.bodyMedium,
        )
        HorizontalDivider()
        Text(
            text = stringResource(R.string.about_author),
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            text = stringResource(R.string.about_copyright),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = stringResource(R.string.about_license),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = stringResource(R.string.about_source),
            style = MaterialTheme.typography.labelLargeEmphasized,
            color = MaterialTheme.colorScheme.primary,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.about_repo),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onOpenRepository,
                shapes = IconButtonDefaults.shapes(),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_open_in_new),
                    contentDescription = stringResource(R.string.about_repo_open),
                )
            }
        }
        TextButton(
            onClick = onOpenLicense,
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.about_view_license))
        }
        TextButton(
            onClick = onOpenThirdParty,
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.about_view_third_party))
        }
        Text(
            text = stringResource(R.string.about_tech),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DocumentText(text: String) {
    val scrollState = rememberScrollState()
    Box(modifier = Modifier.fillMaxSize()) {
        SelectionContainer {
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun UsageDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.menu_help)) },
        text = { Text(stringResource(R.string.usage)) },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(stringResource(R.string.help_confirm))
            }
        },
    )
}

private fun readAsset(context: Context, name: String): String =
    runCatching {
        context.assets.open(name).bufferedReader().use { it.readText() }
    }.getOrElse {
        context.getString(R.string.license_load_error)
    }
