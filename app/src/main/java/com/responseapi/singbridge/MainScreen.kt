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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private data class StartAction(
    val label: String,
    val iconRes: Int,
)

@Composable
fun MainScreen() {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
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
    var toastText by remember { mutableStateOf<String?>(null) }
    var toastToken by remember { mutableIntStateOf(0) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { }

    val lifecycleOwner = context as? LifecycleOwner
    DisposableEffect(lifecycleOwner) {
        val owner = lifecycleOwner ?: return@DisposableEffect onDispose {}
        var job: Job? = null
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    job = scope.launch {
                        while (isActive) {
                            port = ConverterService.activePort
                            lastError = ConverterService.lastError
                            batteryExempt = isBatteryExempt(context)
                            delay(1000)
                        }
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    job?.cancel()
                    job = null
                }
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            job?.cancel()
            owner.lifecycle.removeObserver(observer)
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
        toastToken += 1
        val token = toastToken
        toastText = message
        scope.launch {
            delay(1800)
            if (toastToken == token) {
                toastText = null
            }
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

    val palette = LocalSmartisan.current
    val collapseThresholdPx = with(LocalDensity.current) {
        dimensionResource(R.dimen.s_collapse_threshold).toPx()
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.page),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .statusBarsPadding()
                .padding(top = dimensionResource(R.dimen.s_appbar_height))
                .imePadding(),
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = dimensionResource(R.dimen.content_max_width))
                    .fillMaxWidth()
                    .padding(
                        start = dimensionResource(R.dimen.screen_padding),
                        end = dimensionResource(R.dimen.screen_padding),
                    ),
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = smartisanType().largeTitle,
                    color = palette.text,
                    modifier = Modifier.padding(
                        top = dimensionResource(R.dimen.small_spacing),
                        bottom = dimensionResource(R.dimen.item_spacing),
                    ),
                )
                ServiceHero(
                    state = serviceState,
                    port = port,
                    error = lastError,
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
                val footerInteraction = remember { MutableInteractionSource() }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = footerInteraction,
                            indication = null,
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
                        style = smartisanType().caption,
                        color = palette.textTertiary,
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
        SmartisanTopBar(
            title = stringResource(R.string.app_name),
            collapsed = scrollState.value > collapseThresholdPx,
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            SmartisanIconButton(
                iconRes = R.drawable.ic_description,
                contentDescription = stringResource(R.string.log_title),
                onClick = { showLogs = true },
            )
            SmartisanIconButton(
                iconRes = R.drawable.ic_info,
                contentDescription = stringResource(R.string.about_title),
                onClick = { showAbout = true },
            )
            Box {
                SmartisanIconButton(
                    iconRes = R.drawable.ic_more,
                    contentDescription = stringResource(R.string.menu_more),
                    onClick = { menuExpanded = true },
                )
                SmartisanMenu(
                    expanded = menuExpanded,
                    onDismiss = { menuExpanded = false },
                ) {
                    SmartisanMenuItem(
                        text = stringResource(R.string.menu_help),
                        iconRes = R.drawable.ic_description,
                        onClick = {
                            menuExpanded = false
                            showHelp = true
                        },
                    )
                    SmartisanMenuDivider()
                    SmartisanMenuItem(
                        text = stringResource(
                            if (batteryExempt) {
                                R.string.battery_exempt
                            } else {
                                R.string.battery_ask
                            }
                        ),
                        iconRes = R.drawable.ic_info,
                        enabled = !batteryExempt,
                        onClick = {
                            menuExpanded = false
                            requestBatteryExemption(context)
                        },
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(palette.barMaterial)
                .navigationBarsPadding()
                .imePadding()
                .padding(
                    horizontal = dimensionResource(R.dimen.screen_padding),
                    vertical = dimensionResource(R.dimen.item_spacing),
                ),
        ) {
            Box(
                modifier = Modifier.widthIn(max = dimensionResource(R.dimen.content_max_width)),
            ) {
                SmartisanPrimaryButton(
                    text = startAction.label,
                    iconRes = startAction.iconRes,
                    enabled = true,
                    onClick = { toggleService() },
                )
            }
        }
        toastText?.let { message ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .padding(bottom = dimensionResource(R.dimen.s_toast_offset)),
                contentAlignment = Alignment.BottomCenter,
            ) {
                SmartisanToast(text = message)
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
