package me.bmax.apatch.ui.page.patch

import android.app.Activity.RESULT_OK
import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.DocumentsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import me.bmax.apatch.R
import me.bmax.apatch.ui.page.patch.utils.SuperKeyValidationError
import me.bmax.apatch.ui.page.patch.utils.validateSuperKey
import me.bmax.apatch.util.RebootMode
import me.bmax.apatch.util.Version
import me.bmax.apatch.util.rebootDevice
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.utils.overScrollVertical

@Composable
fun PatchScreen(
    mode: PatchMode,
    onBack: () -> Unit,
    viewModel: PatchesViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val log by viewModel.log.collectAsStateWithLifecycle()
    val scrollBehavior = MiuixScrollBehavior()
    val layoutDirection = LocalLayoutDirection.current

    var superKeyVisible by remember { mutableStateOf(false) }

    LaunchedEffect(mode) {
        viewModel.initMode(mode)
    }

    BackHandler(enabled = !uiState.isPatching) {
        onBack()
    }

    val kpimgPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != RESULT_OK) return@rememberLauncherForActivityResult
        result.data?.data?.let { viewModel.selectKpimg(it) }
    }

    val bootPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != RESULT_OK) return@rememberLauncherForActivityResult
        result.data?.data?.let { viewModel.selectBootimg(it) }
    }

    val kpmPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != RESULT_OK) return@rememberLauncherForActivityResult
        result.data?.data?.let { viewModel.embedKPM(it) }
    }

    val titleRes = when (mode) {
        PatchMode.PATCH_ONLY -> R.string.patch_title_file
        PatchMode.PATCH_AND_INSTALL -> R.string.patch_title_direct
        PatchMode.INSTALL_TO_NEXT_SLOT -> R.string.patch_title_next_slot
    }

    val superKeyText = viewModel.superKeyInput
    val superKeyError = if (superKeyText.isEmpty()) null else validateSuperKey(superKeyText)
    val isSuperKeyValid = superKeyText.isNotEmpty() && superKeyError == null
    val canStart = uiState.canStartPatch && isSuperKeyValid

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            SmallTopAppBar(
                title = stringResource(titleRes),
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    IconButton(
                        onClick = { if (!uiState.isPatching) onBack() },
                        enabled = !uiState.isPatching,
                    ) {
                        Icon(
                            imageVector = MiuixIcons.Back,
                            contentDescription = null,
                            tint = colorScheme.onSurface,
                        )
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
                bottom = innerPadding.calculateBottomPadding() + 24.dp,
                start = innerPadding.calculateStartPadding(layoutDirection) + 12.dp,
                end = innerPadding.calculateEndPadding(layoutDirection) + 12.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 1. Error card
            if (uiState.error.isNotEmpty()) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.patch_error_title),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colorScheme.error,
                            )
                            Text(
                                text = uiState.error,
                                style = MiuixTheme.textStyles.body2,
                                color = colorScheme.error,
                            )
                        }
                    }
                }
            }

            // 2. Select kpimg card (required)
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.patch_kpimg_title),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurface,
                        )
                        if (uiState.kpimgSelected && uiState.kpimgInfo.version.isNotEmpty()) {
                            val formattedVer = Version.formatKpVersionHex(uiState.kpimgInfo.version)
                            Text(
                                text = uiState.kpimgName,
                                style = MiuixTheme.textStyles.body2,
                                fontWeight = FontWeight.Medium,
                                color = colorScheme.onSurface,
                            )
                            Text(
                                text = "${stringResource(R.string.patch_kpimg_version)}: $formattedVer",
                                style = MiuixTheme.textStyles.body2,
                                color = colorScheme.onSurfaceVariantSummary,
                            )
                            if (uiState.kpimgInfo.compileTime.isNotEmpty()) {
                                Text(
                                    text = "${stringResource(R.string.patch_kpimg_compile_time)}: ${uiState.kpimgInfo.compileTime}",
                                    style = MiuixTheme.textStyles.body2,
                                    color = colorScheme.onSurfaceVariantSummary,
                                )
                            }
                            if (uiState.kpimgInfo.config.isNotEmpty()) {
                                Text(
                                    text = "${stringResource(R.string.patch_kpimg_config)}: ${uiState.kpimgInfo.config}",
                                    style = MiuixTheme.textStyles.body2,
                                    color = colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        } else {
                            Text(
                                text = stringResource(R.string.patch_kpimg_required),
                                style = MiuixTheme.textStyles.body2,
                                color = colorScheme.onSurfaceVariantSummary,
                            )
                        }
                        TextButton(
                            text = if (uiState.kpimgSelected) {
                                stringResource(R.string.patch_change_kpimg)
                            } else {
                                stringResource(R.string.patch_select_kpimg)
                            },
                            onClick = { launchAnyFilePicker(kpimgPicker) },
                            enabled = !uiState.isRunning && !uiState.isPatching,
                            modifier = Modifier.fillMaxWidth(),
                            colors = if (uiState.kpimgSelected) {
                                ButtonDefaults.textButtonColors()
                            } else {
                                ButtonDefaults.textButtonColorsPrimary()
                            },
                        )
                    }
                }
            }

            // 3. Boot image card (file picker OR root extraction)
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.patch_boot_title),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurface,
                        )

                        if (uiState.isRunning && uiState.kimgInfo.banner.isEmpty() && mode != PatchMode.PATCH_ONLY) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator()
                                Text(
                                    text = stringResource(R.string.patch_boot_extracting),
                                    style = MiuixTheme.textStyles.body2,
                                    color = colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        } else if (uiState.bootDev.isNotEmpty()) {
                            if (uiState.bootSlot.isNotEmpty()) {
                                Text(
                                    text = "${stringResource(R.string.patch_boot_slot)}: ${uiState.bootSlot}",
                                    style = MiuixTheme.textStyles.body2,
                                    color = colorScheme.onSurfaceVariantSummary,
                                )
                            }
                            Text(
                                text = "${stringResource(R.string.patch_boot_dev)}: ${uiState.bootName.ifEmpty { uiState.bootDev }}",
                                style = MiuixTheme.textStyles.body2,
                                color = colorScheme.onSurfaceVariantSummary,
                            )
                        } else if (mode == PatchMode.PATCH_ONLY) {
                            Text(
                                text = stringResource(R.string.patch_boot_required),
                                style = MiuixTheme.textStyles.body2,
                                color = colorScheme.onSurfaceVariantSummary,
                            )
                        }

                        if (uiState.kimgInfo.banner.isNotEmpty()) {
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = colorScheme.outline.copy(alpha = 0.4f)
                            )
                            Text(
                                text = stringResource(R.string.patch_kernel_title),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = colorScheme.onSurface,
                            )
                            Text(
                                text = uiState.kimgInfo.banner,
                                style = MiuixTheme.textStyles.body2,
                                color = colorScheme.onSurfaceVariantSummary,
                            )
                            Text(
                                text = if (uiState.kimgInfo.patched) {
                                    stringResource(R.string.patch_kernel_patched)
                                } else {
                                    stringResource(R.string.patch_kernel_unpatched)
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = colorScheme.primary,
                            )
                        }

                        if (mode == PatchMode.PATCH_ONLY) {
                            TextButton(
                                text = if (uiState.bootSelected) {
                                    stringResource(R.string.patch_change_boot)
                                } else {
                                    stringResource(R.string.patch_select_boot)
                                },
                                onClick = { launchAnyFilePicker(bootPicker) },
                                enabled = !uiState.isRunning && !uiState.isPatching,
                                modifier = Modifier.fillMaxWidth(),
                                colors = if (uiState.bootSelected) {
                                    ButtonDefaults.textButtonColors()
                                } else {
                                    ButtonDefaults.textButtonColorsPrimary()
                                },
                            )
                        } else {
                            TextButton(
                                text = stringResource(R.string.patch_boot_retry_extract),
                                onClick = { viewModel.extractRootBootimg() },
                                enabled = !uiState.isRunning && !uiState.isPatching,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }

            // 4. SuperKey card (required)
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.patch_superkey_title),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colorScheme.onSurface,
                            )
                            Text(
                                text = "${superKeyText.length}/63",
                                fontSize = 12.sp,
                                color = if (superKeyError != null) {
                                    colorScheme.error
                                } else {
                                    colorScheme.onSurfaceVariantSummary
                                },
                            )
                        }
                        TextField(
                            value = superKeyText,
                            onValueChange = { viewModel.setSuperKey(it) },
                            label = stringResource(R.string.patch_superkey_hint),
                            singleLine = true,
                            enabled = !uiState.isPatching,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.None,
                                autoCorrectEnabled = false,
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done,
                            ),
                            visualTransformation = if (superKeyVisible) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        superKeyError?.let { err ->
                            val errRes = when (err) {
                                SuperKeyValidationError.TOO_SHORT -> R.string.patch_superkey_err_short
                                SuperKeyValidationError.TOO_LONG -> R.string.patch_superkey_err_long
                                SuperKeyValidationError.NON_ASCII -> R.string.patch_superkey_err_ascii
                                SuperKeyValidationError.FORBIDDEN_CHAR -> R.string.patch_superkey_err_forbidden
                                SuperKeyValidationError.MISSING_LETTER_OR_DIGIT -> R.string.patch_superkey_err_alnum
                            }
                            Text(
                                text = stringResource(errRes),
                                fontSize = 12.sp,
                                color = colorScheme.error,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            TextButton(
                                text = if (superKeyVisible) {
                                    stringResource(R.string.patch_superkey_hide)
                                } else {
                                    stringResource(R.string.patch_superkey_show)
                                },
                                onClick = { superKeyVisible = !superKeyVisible },
                                enabled = !uiState.isPatching,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                text = stringResource(R.string.patch_superkey_random),
                                onClick = {
                                    viewModel.randomizeSuperKey()
                                    superKeyVisible = true
                                },
                                enabled = !uiState.isPatching,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            // 5. Optional KPM embedding card
            if (uiState.kimgInfo.banner.isNotEmpty()) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.patch_embedded_kpms),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colorScheme.onSurface,
                            )
                            uiState.existedExtras.forEach { extra ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = extra.name,
                                            fontWeight = FontWeight.Medium,
                                            color = colorScheme.onSurface,
                                        )
                                        Text(
                                            text = extra.event,
                                            fontSize = 12.sp,
                                            color = colorScheme.onSurfaceVariantSummary,
                                        )
                                    }
                                    IconButton(
                                        onClick = { viewModel.removeExistedExtra(extra) },
                                        enabled = !uiState.isPatching,
                                    ) {
                                        Icon(
                                            imageVector = MiuixIcons.Delete,
                                            contentDescription = null,
                                            tint = colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                            uiState.newExtras.forEachIndexed { idx, extra ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = extra.name,
                                            fontWeight = FontWeight.Medium,
                                            color = colorScheme.onSurface,
                                        )
                                        Text(
                                            text = extra.event,
                                            fontSize = 12.sp,
                                            color = colorScheme.onSurfaceVariantSummary,
                                        )
                                    }
                                    IconButton(
                                        onClick = { viewModel.removeNewExtra(idx) },
                                        enabled = !uiState.isPatching,
                                    ) {
                                        Icon(
                                            imageVector = MiuixIcons.Delete,
                                            contentDescription = null,
                                            tint = colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                            TextButton(
                                text = stringResource(R.string.patch_embed_kpm),
                                onClick = { launchAnyFilePicker(kpmPicker) },
                                enabled = !uiState.isRunning && !uiState.isPatching,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }

            // 6. Start Patch / Reboot button
            item {
                if (uiState.needReboot) {
                    TextButton(
                        text = stringResource(R.string.reboot),
                        onClick = { rebootDevice(RebootMode.NORMAL) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                    )
                } else {
                    val actionLabel = when {
                        uiState.isPatching -> stringResource(R.string.patch_patching)
                        mode == PatchMode.PATCH_ONLY -> stringResource(R.string.patch_start)
                        else -> stringResource(R.string.patch_start_install)
                    }
                    TextButton(
                        text = actionLabel,
                        onClick = { viewModel.startPatch() },
                        enabled = canStart,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                    )
                }
            }

            // 7. Output path card
            if (uiState.outputPath.isNotEmpty()) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.patch_done),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colorScheme.primary,
                            )
                            Text(
                                text = stringResource(R.string.patch_output_saved, uiState.outputPath),
                                style = MiuixTheme.textStyles.body2,
                                color = colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            // 8. Patch log output
            if (log.isNotEmpty()) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.patch_log_title),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colorScheme.onSurface,
                            )
                            SelectionContainer {
                                Text(
                                    text = log,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    color = colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Launches the system SAF document picker rooted at Internal Storage > Download so files without
 * an extension (such as `kpimg` or `kpimg-android`) remain visible and selectable.
 */
private fun launchAnyFilePicker(launcher: ActivityResultLauncher<Intent>) {
    val openDocIntent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
        addCategory(Intent.CATEGORY_OPENABLE)
        type = "*/*"
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        putExtra(
            DocumentsContract.EXTRA_INITIAL_URI,
            DocumentsContract.buildDocumentUri(
                "com.android.externalstorage.documents",
                "primary:Download"
            )
        )
    }
    try {
        launcher.launch(openDocIntent)
    } catch (_: ActivityNotFoundException) {
        val fallbackIntent = Intent(Intent.ACTION_GET_CONTENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        launcher.launch(fallbackIntent)
    }
}
