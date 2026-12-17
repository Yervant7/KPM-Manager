package me.bmax.apatch.ui.page.home

import android.widget.Toast
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import me.bmax.apatch.APApplication
import me.bmax.apatch.R
import me.bmax.apatch.ui.page.patch.PatchMode
import me.bmax.apatch.ui.page.patch.utils.sanitizeSuperKeyInput
import me.bmax.apatch.util.RebootMode
import me.bmax.apatch.util.rebootDevice
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.window.WindowDialog

@Composable
fun HomeScreen(
    bottomPadding: Dp,
    onOpenPatch: (PatchMode) -> Unit,
    onOpenKpmTab: () -> Unit,
    viewModel: HomeViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val kpState by APApplication.kpStateLiveData.observeAsState(APApplication.State.CHECKING_ROOT)
    val scrollBehavior = MiuixScrollBehavior()
    val layoutDirection = LocalLayoutDirection.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showSuperKeyDialog by remember { mutableStateOf(false) }
    var showRebootDialog by remember { mutableStateOf(false) }
    val invalidKeyMsg = stringResource(R.string.superkey_invalid)

    LaunchedEffect(kpState) {
        viewModel.refresh(kpState)
    }

    LifecycleResumeEffect(kpState) {
        viewModel.refresh(kpState)
        onPauseOrDispose { }
    }

    val hasRoot = kpState == APApplication.State.NEED_SUPERKEY ||
        kpState == APApplication.State.KERNELPATCH_INSTALLED ||
        kpState == APApplication.State.KERNELPATCH_NEED_REBOOT

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = stringResource(R.string.app_name),
                scrollBehavior = scrollBehavior,
                actions = {
                    if (hasRoot) {
                        IconButton(onClick = { showSuperKeyDialog = true }) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                tint = colorScheme.onSurface,
                                contentDescription = stringResource(R.string.superkey_title)
                            )
                        }
                        IconButton(onClick = { showRebootDialog = true }) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                tint = colorScheme.onSurface,
                                contentDescription = stringResource(R.string.reboot)
                            )
                        }
                    } else {
                        IconButton(onClick = { APApplication.initializeSession() }) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                tint = colorScheme.onSurface,
                                contentDescription = stringResource(R.string.retry)
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .overScrollVertical()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 12.dp,
                bottom = bottomPadding + 16.dp,
                start = innerPadding.calculateStartPadding(layoutDirection) + 12.dp,
                end = innerPadding.calculateEndPadding(layoutDirection) + 12.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                StatusSummaryRow(
                    state = uiState,
                    onStatusClick = {
                        when (uiState.kpState) {
                            APApplication.State.NEED_SUPERKEY -> showSuperKeyDialog = true
                            APApplication.State.KERNELPATCH_NEED_REBOOT -> showRebootDialog = true
                            APApplication.State.NO_ROOT -> onOpenPatch(PatchMode.PATCH_ONLY)
                            APApplication.State.CHECKING_ROOT -> APApplication.initializeSession()
                            APApplication.State.KERNELPATCH_INSTALLED -> viewModel.refresh(kpState)
                        }
                    },
                    onKpmClick = onOpenKpmTab,
                )
            }

            item {
                InstallPatchCard(
                    hasRoot = hasRoot,
                    isAbDevice = uiState.isAbDevice,
                    onSelectBootPatch = { onOpenPatch(PatchMode.PATCH_ONLY) },
                    onDirectInstall = { onOpenPatch(PatchMode.PATCH_AND_INSTALL) },
                    onNextSlotInstall = { onOpenPatch(PatchMode.INSTALL_TO_NEXT_SLOT) },
                )
            }

            item {
                SystemInfoCard(state = uiState)
            }
        }
    }

    if (showSuperKeyDialog) {
        HomeSuperKeyDialog(
            onDismiss = { showSuperKeyDialog = false },
            onConfirm = { key ->
                showSuperKeyDialog = false
                scope.launch {
                    val ok = APApplication.applySuperKey(key, persist = true)
                    if (!ok) {
                        Toast.makeText(context, invalidKeyMsg, Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onClear = {
                showSuperKeyDialog = false
                APApplication.clearSuperKey()
            }
        )
    }

    if (showRebootDialog) {
        RebootOptionsDialog(
            onDismiss = { showRebootDialog = false },
            onReboot = { mode ->
                showRebootDialog = false
                rebootDevice(mode)
            }
        )
    }
}

@Composable
private fun StatusSummaryRow(
    state: HomeUiState,
    onStatusClick: () -> Unit,
    onKpmClick: () -> Unit,
) {
    val isDark = isSystemInDarkTheme()
    val statusBg = when (state.kpState) {
        APApplication.State.KERNELPATCH_INSTALLED ->
            if (isDark) Color(0xFF1A3825) else Color(0xFFDFFAE4)
        APApplication.State.KERNELPATCH_NEED_REBOOT ->
            colorScheme.tertiaryContainer
        APApplication.State.NEED_SUPERKEY ->
            colorScheme.secondaryContainer
        else -> colorScheme.surfaceVariant
    }

    val statusTitle = when (state.kpState) {
        APApplication.State.KERNELPATCH_INSTALLED -> stringResource(R.string.home_working)
        APApplication.State.KERNELPATCH_NEED_REBOOT -> stringResource(R.string.home_need_reboot)
        APApplication.State.NEED_SUPERKEY -> stringResource(R.string.home_need_superkey)
        APApplication.State.CHECKING_ROOT -> stringResource(R.string.home_checking_root)
        APApplication.State.NO_ROOT -> stringResource(R.string.home_not_installed)
    }

    val statusSubtitle = when (state.kpState) {
        APApplication.State.KERNELPATCH_INSTALLED ->
            if (state.kpVersion.isNotEmpty()) "KernelPatch ${state.kpVersion}" else "KernelPatch"
        APApplication.State.KERNELPATCH_NEED_REBOOT -> stringResource(R.string.home_tap_to_reboot)
        APApplication.State.NEED_SUPERKEY -> stringResource(R.string.home_tap_to_auth)
        APApplication.State.CHECKING_ROOT -> stringResource(R.string.checking_root)
        APApplication.State.NO_ROOT -> stringResource(R.string.home_tap_to_patch)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(
            modifier = Modifier
                .weight(1.4f)
                .fillMaxHeight(),
            colors = CardDefaults.defaultColors(color = statusBg),
            onClick = onStatusClick,
            showIndication = true,
            pressFeedbackType = PressFeedbackType.Sink,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = statusTitle,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                )
                Text(
                    text = statusSubtitle,
                    style = MiuixTheme.textStyles.body2,
                    color = colorScheme.onSurfaceVariantSummary,
                )
                if (state.kpBuildTime.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = state.kpBuildTime,
                        fontSize = 12.sp,
                        color = colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        }

        Card(
            modifier = Modifier
                .weight(0.9f)
                .fillMaxHeight(),
            onClick = onKpmClick,
            showIndication = true,
            pressFeedbackType = PressFeedbackType.Sink,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.home_kpm_loaded),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = colorScheme.onSurfaceVariantSummary,
                )
                Text(
                    text = state.kpmCount.toString(),
                    fontSize = 28.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun InstallPatchCard(
    hasRoot: Boolean,
    isAbDevice: Boolean,
    onSelectBootPatch: () -> Unit,
    onDirectInstall: () -> Unit,
    onNextSlotInstall: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.home_install_section),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.primary,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp)
            )

            BasicComponent(
                title = stringResource(R.string.home_patch_boot_file),
                summary = stringResource(R.string.home_patch_boot_file_summary),
                onClick = onSelectBootPatch,
            )

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp),
                thickness = 0.5.dp,
                color = colorScheme.outline.copy(alpha = 0.4f)
            )

            BasicComponent(
                title = stringResource(R.string.home_patch_direct),
                summary = if (hasRoot) {
                    stringResource(R.string.home_patch_direct_summary)
                } else {
                    stringResource(R.string.home_patch_direct_no_root)
                },
                enabled = hasRoot,
                onClick = onDirectInstall,
            )

            if (isAbDevice) {
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.5.dp,
                    color = colorScheme.outline.copy(alpha = 0.4f)
                )
                BasicComponent(
                    title = stringResource(R.string.home_patch_next_slot),
                    summary = if (hasRoot) {
                        stringResource(R.string.home_patch_next_slot_summary)
                    } else {
                        stringResource(R.string.home_patch_direct_no_root)
                    },
                    enabled = hasRoot,
                    onClick = onNextSlotInstall,
                )
            }
        }
    }
}

@Composable
private fun SystemInfoCard(state: HomeUiState) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = stringResource(R.string.home_system_info),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.primary,
            )

            InfoItem(
                title = stringResource(R.string.home_kp_version),
                value = state.kpVersion.ifEmpty { stringResource(R.string.home_not_installed) }
            )
            if (state.kpBuildTime.isNotEmpty()) {
                InfoItem(
                    title = stringResource(R.string.home_kp_build_time),
                    value = state.kpBuildTime
                )
            }
            InfoItem(
                title = stringResource(R.string.home_manager_version),
                value = state.managerVersion
            )
            InfoItem(
                title = stringResource(R.string.home_device_info),
                value = state.deviceInfo
            )
            InfoItem(
                title = stringResource(R.string.home_kernel),
                value = state.kernelVersion
            )
            InfoItem(
                title = stringResource(R.string.home_system_version),
                value = state.androidVersion
            )
            InfoItem(
                title = stringResource(R.string.home_abi),
                value = state.abi
            )
            InfoItem(
                title = stringResource(R.string.home_ab_slot),
                value = if (state.isAbDevice) {
                    stringResource(R.string.home_ab_supported)
                } else {
                    stringResource(R.string.home_ab_unsupported)
                }
            )
            InfoItem(
                title = stringResource(R.string.home_fingerprint),
                value = state.fingerprint
            )
        }
    }
}

@Composable
private fun InfoItem(title: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title,
            fontSize = MiuixTheme.textStyles.headline1.fontSize,
            fontWeight = FontWeight.Medium,
            color = colorScheme.onSurface,
        )
        Text(
            text = value,
            fontSize = MiuixTheme.textStyles.body2.fontSize,
            color = colorScheme.onSurfaceVariantSummary,
        )
    }
}

@Composable
private fun HomeSuperKeyDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    onClear: () -> Unit
) {
    var key by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }

    WindowDialog(
        show = true,
        title = stringResource(R.string.superkey_title),
        summary = stringResource(R.string.superkey_prompt),
        onDismissRequest = onDismiss
    ) {
        TextField(
            value = key,
            label = stringResource(R.string.superkey_hint),
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
            ),
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            onValueChange = { key = sanitizeSuperKeyInput(it) }
        )
        Spacer(modifier = Modifier.height(8.dp))
        TextButton(
            text = if (visible) stringResource(R.string.patch_superkey_hide) else stringResource(R.string.patch_superkey_show),
            onClick = { visible = !visible },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            TextButton(
                text = stringResource(R.string.superkey_clear),
                onClick = onClear,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(12.dp))
            TextButton(
                text = stringResource(android.R.string.cancel),
                onClick = onDismiss,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(12.dp))
            TextButton(
                text = stringResource(android.R.string.ok),
                onClick = { onConfirm(key) },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.textButtonColorsPrimary(),
                enabled = key.isNotBlank()
            )
        }
    }
}

@Composable
private fun RebootOptionsDialog(
    onDismiss: () -> Unit,
    onReboot: (RebootMode) -> Unit,
) {
    WindowDialog(
        show = true,
        title = stringResource(R.string.reboot),
        summary = stringResource(R.string.reboot_confirm),
        onDismissRequest = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(
                text = stringResource(R.string.reboot),
                onClick = { onReboot(RebootMode.NORMAL) },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.textButtonColorsPrimary(),
            )
            TextButton(
                text = stringResource(R.string.reboot_recovery),
                onClick = { onReboot(RebootMode.RECOVERY) },
                modifier = Modifier.fillMaxWidth(),
            )
            TextButton(
                text = stringResource(R.string.reboot_bootloader),
                onClick = { onReboot(RebootMode.BOOTLOADER) },
                modifier = Modifier.fillMaxWidth(),
            )
            TextButton(
                text = stringResource(R.string.reboot_download),
                onClick = { onReboot(RebootMode.DOWNLOAD) },
                modifier = Modifier.fillMaxWidth(),
            )
            TextButton(
                text = stringResource(android.R.string.cancel),
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
