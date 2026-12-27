package com.responseapi.singbridge

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumExtendedFloatingActionButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class StartAction(
    val label: String,
    val iconRes: Int,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MainScreen() {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val scrollState = rememberScrollState()
    val logText = rememberLogSnapshot()
    val subscriptions = remember {
        mutableStateListOf<SubscriptionEntry>().apply {
            addAll(SubscriptionStore.load(context))
        }
    }
    var showErrors by remember { mutableStateOf(false) }
    var showLogs by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    var port by remember { mutableIntStateOf(ConverterService.activePort) }
    var lastError by remember { mutableStateOf(ConverterService.lastError) }
    var batteryExempt by remember { mutableStateOf(isBatteryExempt(context)) }
    var lastCount by remember { mutableIntStateOf(subscriptions.size) }
    val motionEnabled = remember {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) > 0f
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { }

    LaunchedEffect(Unit) {
        while (true) {
            port = ConverterService.activePort
            lastError = ConverterService.lastError
            batteryExempt = isBatteryExempt(context)
            delay(1000)
        }
    }

    LaunchedEffect(subscriptions.size) {
        if (subscriptions.size > lastCount) {
            delay(320)
            scrollState.animateScrollTo(scrollState.maxValue)
        }
        lastCount = subscriptions.size
    }

    val serviceState = when {
        port > 0 -> ServiceUiState.Running
        lastError != null -> ServiceUiState.Error
        else -> ServiceUiState.Stopped
    }
    val selectedCount = subscriptions.count { it.enabled }
    val hasEmptySelected = subscriptions.any { it.enabled && it.url.isBlank() }
    val startAction = StartAction(
        label = when {
            serviceState == ServiceUiState.Running -> stringResource(R.string.btn_stop)
            selectedCount > 1 && !hasEmptySelected ->
                stringResource(R.string.btn_merge, selectedCount)
            else -> stringResource(R.string.btn_start)
        },
        iconRes = if (serviceState == ServiceUiState.Running) {
            R.drawable.ic_stop
        } else {
            R.drawable.ic_play_arrow
        },
    )
    val openRepository: () -> Unit = {
        runCatching {
            uriHandler.openUri(context.getString(R.string.about_repo_url))
        }.onFailure {
            Toast.makeText(context, R.string.repo_unavailable, Toast.LENGTH_SHORT).show()
        }
    }
    val copyAddress: () -> Unit = {
        val active = ConverterService.activePort
        if (active > 0) {
            copyToClipboard(
                context,
                "singbridge-address",
                context.getString(R.string.service_address, active),
            )
        }
    }
    val copyLogs: () -> Unit = {
        copyToClipboard(context, "singbridge-log", AppLog.snapshot())
    }

    fun showMessage(message: String) {
        scope.launch {
            snackbarHostState.showSnackbar(message)
        }
    }

    fun toggleService() {
        if (ConverterService.activePort > 0) {
            context.startService(
                Intent(context, ConverterService::class.java)
                    .setAction(ConverterService.ACTION_STOP)
            )
            return
        }
        val enabled = subscriptions.filter { it.enabled }
        if (enabled.isEmpty()) {
            showMessage(context.getString(R.string.error_no_subscription))
            return
        }
        if (enabled.any { it.url.isBlank() }) {
            showErrors = true
            showMessage(context.getString(R.string.error_empty_subscription))
            return
        }
        showErrors = false
        SubscriptionStore.save(context, subscriptions)
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        context.startForegroundService(
            Intent(context, ConverterService::class.java)
                .setAction(ConverterService.ACTION_START)
        )
    }

    fun addSubscription() {
        showErrors = false
        subscriptions.add(SubscriptionStore.newEntry())
        SubscriptionStore.save(context, subscriptions)
    }

    fun removeSubscription(id: Long) {
        val index = subscriptions.indexOfFirst { it.id == id }
        if (index <= 0) {
            return
        }
        subscriptions.removeAt(index)
        SubscriptionStore.save(context, subscriptions)
    }

    fun updateSubscription(id: Long, transform: (SubscriptionEntry) -> SubscriptionEntry) {
        val index = subscriptions.indexOfFirst { it.id == id }
        if (index < 0) {
            return
        }
        val current = subscriptions[index]
        val updated = transform(current)
        if (updated != current) {
            subscriptions[index] = updated
            SubscriptionStore.save(context, subscriptions)
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(
                            dimensionResource(R.dimen.small_spacing)
                        ),
                    ) {
                        BrandMark()
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLargeEmphasized,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showLogs = true },
                        shapes = IconButtonDefaults.shapes(),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_description),
                            contentDescription = stringResource(R.string.log_title),
                        )
                    }
                    IconButton(
                        onClick = { showAbout = true },
                        shapes = IconButtonDefaults.shapes(),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_info),
                            contentDescription = stringResource(R.string.about_title),
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            shapes = IconButtonDefaults.shapes(),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_more_vert),
                                contentDescription = stringResource(R.string.menu_more),
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_help)) },
                                onClick = {
                                    menuExpanded = false
                                    showHelp = true
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        stringResource(
                                            if (batteryExempt) {
                                                R.string.battery_exempt
                                            } else {
                                                R.string.battery_ask
                                            }
                                        )
                                    )
                                },
                                enabled = !batteryExempt,
                                onClick = {
                                    menuExpanded = false
                                    requestBatteryExemption(context)
                                },
                            )
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            MediumExtendedFloatingActionButton(
                onClick = { toggleService() },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                AnimatedContent(
                    targetState = startAction,
                    label = "serviceAction",
                ) { current ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(
                            dimensionResource(R.dimen.small_spacing)
                        ),
                    ) {
                        Icon(
                            painter = painterResource(current.iconRes),
                            contentDescription = null,
                        )
                        Text(current.label)
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(max = dimensionResource(R.dimen.content_max_width))
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(
                        start = dimensionResource(R.dimen.screen_padding),
                        top = dimensionResource(R.dimen.item_spacing),
                        end = dimensionResource(R.dimen.screen_padding),
                    ),
            ) {
                ServiceHero(
                    state = serviceState,
                    port = port,
                    error = lastError,
                    motionEnabled = motionEnabled,
                    onCopyAddress = copyAddress,
                )
                Spacer(
                    modifier = Modifier.height(
                        dimensionResource(R.dimen.section_spacing)
                    )
                )
                SubscriptionPanel(
                    subscriptions = subscriptions,
                    selectedCount = selectedCount,
                    showErrors = showErrors,
                    onUrlChange = { id, value ->
                        updateSubscription(id) { it.copy(url = value) }
                    },
                    onEnabledChange = { id, checked ->
                        updateSubscription(id) { it.copy(enabled = checked) }
                    },
                    onAdd = { addSubscription() },
                    onRemove = { id -> removeSubscription(id) },
                )
                Spacer(
                    modifier = Modifier.height(
                        dimensionResource(R.dimen.section_spacing)
                    )
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            role = Role.Button,
                            onClick = openRepository,
                        )
                        .padding(
                            vertical = dimensionResource(R.dimen.item_spacing)
                        ),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = stringResource(R.string.footer_caption),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                Spacer(
                    modifier = Modifier.height(
                        dimensionResource(R.dimen.fab_clearance)
                    )
                )
            }
        }
    }

    if (showLogs) {
        LogSheet(
            logText = logText,
            onDismiss = { showLogs = false },
            onCopy = copyLogs,
        )
    }
    if (showAbout) {
        AboutSheet(
            onDismiss = { showAbout = false },
            onOpenRepository = openRepository,
        )
    }
    if (showHelp) {
        UsageDialog(onDismiss = { showHelp = false })
    }
}

@Composable
private fun rememberLogSnapshot(): String {
    val state = remember { mutableStateOf(AppLog.snapshot()) }
    DisposableEffect(Unit) {
        val listener: (String) -> Unit = { snapshot ->
            state.value = snapshot
        }
        AppLog.addListener(listener)
        onDispose {
            AppLog.removeListener(listener)
        }
    }
    return state.value
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    manager.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, R.string.copied, Toast.LENGTH_SHORT).show()
}

private fun isBatteryExempt(context: Context): Boolean {
    val manager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    return manager.isIgnoringBatteryOptimizations(context.packageName)
}

@SuppressLint("BatteryLife")
private fun requestBatteryExemption(context: Context) {
    if (isBatteryExempt(context)) {
        return
    }
    runCatching {
        context.startActivity(
            Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:${context.packageName}"),
            )
        )
    }
}
