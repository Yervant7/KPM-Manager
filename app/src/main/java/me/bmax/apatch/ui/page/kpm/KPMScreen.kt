package me.bmax.apatch.ui.page.kpm

import android.app.Activity.RESULT_OK
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import me.bmax.apatch.APApplication
import me.bmax.apatch.R
import me.bmax.apatch.ui.page.patch.utils.sanitizeSuperKeyInput
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.FloatingActionButton
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Add
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.window.WindowDialog

@Composable
fun KPModuleScreen(
    bottomPadding: Dp = 0.dp,
    viewModel: KPModuleViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val scrollBehavior = MiuixScrollBehavior()
    val layoutDirection = LocalLayoutDirection.current

    val state by APApplication.kpStateLiveData.observeAsState(APApplication.State.CHECKING_ROOT)

    LifecycleResumeEffect(state) {
        if (state == APApplication.State.KERNELPATCH_INSTALLED ||
            state == APApplication.State.KERNELPATCH_NEED_REBOOT
        ) {
            viewModel.loadIfNeeded()
        }
        onPauseOrDispose { }
    }

    var unloadTarget by remember { mutableStateOf<KPModel.KPMInfo?>(null) }
    var showKeyDialog by remember { mutableStateOf(false) }
    var verifyingKey by remember { mutableStateOf(false) }

    val loadOk = stringResource(R.string.kpm_load_toast_succ)
    val loadFail = stringResource(R.string.kpm_load_toast_failed)
    val controlMsg = stringResource(R.string.kpm_control_outMsg)
    val controlOk = stringResource(R.string.kpm_control_ok)
    val controlFail = stringResource(R.string.kpm_control_failed)
    val invalidKeyMsg = stringResource(R.string.superkey_invalid)

    val loadLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != RESULT_OK) return@rememberLauncherForActivityResult
        val uri = result.data?.data ?: return@rememberLauncherForActivityResult
        scope.launch {
            val rc = viewModel.loadModule(uri)
            Toast.makeText(
                context, if (rc == 0) loadOk else "$loadFail: $rc",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = stringResource(R.string.kpm),
                scrollBehavior = scrollBehavior,
                actions = {
                    if (state == APApplication.State.KERNELPATCH_INSTALLED ||
                        state == APApplication.State.KERNELPATCH_NEED_REBOOT
                    ) {
                        IconButton(onClick = { showKeyDialog = true }) {
                            Icon(
                                imageVector = MiuixIcons.Settings,
                                tint = colorScheme.onSurface,
                                contentDescription = stringResource(R.string.superkey_title)
                            )
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (state == APApplication.State.KERNELPATCH_INSTALLED ||
                state == APApplication.State.KERNELPATCH_NEED_REBOOT
            ) {
                FloatingActionButton(
                    onClick = {
                        val intent = Intent(Intent.ACTION_GET_CONTENT).apply { type = "*/*" }
                        loadLauncher.launch(intent)
                    },
                    containerColor = colorScheme.primary,
                    modifier = Modifier.padding(bottom = bottomPadding + 16.dp)
                ) {
                    Icon(
                        imageVector = MiuixIcons.Add,
                        contentDescription = stringResource(R.string.kpm_load),
                        tint = colorScheme.onPrimary
                    )
                }
            }
        }
    ) { innerPadding ->
        when (state) {
            APApplication.State.CHECKING_ROOT -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.checking_root),
                            style = MiuixTheme.textStyles.body2,
                            color = colorScheme.onSurfaceVariantSummary
                        )
                    }
                }
                return@Scaffold
            }

            APApplication.State.NO_ROOT -> {
                RootRequiredCard(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = 20.dp),
                    onRetry = { APApplication.initializeSession() }
                )
                return@Scaffold
            }

            APApplication.State.NEED_SUPERKEY -> {
                SuperKeyAuthCard(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = 20.dp),
                    busy = verifyingKey,
                    onSubmit = { key ->
                        scope.launch {
                            verifyingKey = true
                            val ok = APApplication.applySuperKey(key, persist = true)
                            verifyingKey = false
                            if (ok) {
                                viewModel.fetchModuleList()
                            } else {
                                Toast.makeText(context, invalidKeyMsg, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                )
                return@Scaffold
            }

            APApplication.State.KERNELPATCH_INSTALLED,
            APApplication.State.KERNELPATCH_NEED_REBOOT -> Unit
        }

        Column(modifier = Modifier.padding(top = innerPadding.calculateTopPadding())) {
            TextField(
                value = uiState.search,
                onValueChange = viewModel::updateSearch,
                label = stringResource(R.string.search_modules),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            )
            PullToRefresh(
                isRefreshing = uiState.isRefreshing,
                contentPadding = PaddingValues(),
                refreshTexts = listOf(
                    stringResource(R.string.refresh_pulling),
                    stringResource(R.string.refresh_release),
                    stringResource(R.string.refresh_refresh),
                    stringResource(R.string.refresh_complete)
                ),
                onRefresh = { viewModel.fetchModuleList() }
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .overScrollVertical()
                        .nestedScroll(scrollBehavior.nestedScrollConnection),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(
                        top = 4.dp,
                        bottom = innerPadding.calculateBottomPadding() + bottomPadding + 96.dp,
                        start = innerPadding.calculateStartPadding(layoutDirection) + 12.dp,
                        end = innerPadding.calculateEndPadding(layoutDirection) + 12.dp
                    )
                ) {
                    if (uiState.filteredModules.isEmpty()) {
                        item {
                            val msg = when {
                                uiState.error != null -> uiState.error?.message
                                    ?: stringResource(R.string.list_load_failed)
                                !uiState.hasLoaded -> stringResource(R.string.loading)
                                else -> stringResource(R.string.kpm_apm_empty)
                            }
                            Box(
                                modifier = Modifier.fillParentMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                if (!uiState.isRefreshing) {
                                    Text(msg, textAlign = TextAlign.Center)
                                }
                            }
                        }
                    } else {
                        items(
                            uiState.filteredModules,
                            key = { it.name }
                        ) { module ->
                            KPModuleItem(
                                module = module,
                                onUnload = { unloadTarget = module },
                                onControl = { viewModel.openControlDialog(module) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showKeyDialog) {
        SuperKeyDialog(
            onDismiss = { showKeyDialog = false },
            onConfirm = { key ->
                showKeyDialog = false
                scope.launch {
                    if (APApplication.applySuperKey(key, persist = true)) {
                        viewModel.fetchModuleList()
                    } else {
                        Toast.makeText(context, invalidKeyMsg, Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onClear = {
                showKeyDialog = false
                APApplication.clearSuperKey()
            }
        )
    }

    unloadTarget?.let { module ->
        WindowDialog(
            show = true,
            title = stringResource(R.string.kpm),
            summary = stringResource(R.string.kpm_unload_confirm).format(module.name),
            onDismissRequest = { unloadTarget = null }
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                TextButton(
                    text = stringResource(android.R.string.cancel),
                    onClick = { unloadTarget = null },
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(20.dp))
                TextButton(
                    text = stringResource(R.string.kpm_unload),
                    onClick = {
                        unloadTarget = null
                        scope.launch { viewModel.uninstallModule(module) }
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary()
                )
            }
        }
    }

    val target = uiState.controlTarget
    if (uiState.showControlDialog && target != null) {
        KPMControlDialog(
            onDismiss = { viewModel.closeControlDialog() },
            onConfirm = { param ->
                scope.launch {
                    val result = viewModel.controlModule(target.name, param)
                    val head = if (result.rc >= 0) controlOk else controlFail
                    Toast.makeText(
                        context, "$head\n$controlMsg: ${result.outMsg}", Toast.LENGTH_SHORT
                    ).show()
                }
            }
        )
    }
}

@Composable
private fun RootRequiredCard(
    modifier: Modifier = Modifier,
    onRetry: () -> Unit
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(R.string.root_required_title),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.root_required_message),
                    style = MiuixTheme.textStyles.body2,
                    color = colorScheme.onSurfaceVariantSummary
                )
                Spacer(modifier = Modifier.height(12.dp))
                TextButton(
                    text = stringResource(R.string.retry),
                    onClick = onRetry,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.textButtonColorsPrimary()
                )
            }
        }
    }
}

@Composable
private fun SuperKeyAuthCard(
    modifier: Modifier = Modifier,
    busy: Boolean,
    onSubmit: (String) -> Unit
) {
    var key by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(R.string.superkey_title),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.superkey_prompt),
                    style = MiuixTheme.textStyles.body2,
                    color = colorScheme.onSurfaceVariantSummary
                )
                Spacer(modifier = Modifier.height(12.dp))
                TextField(
                    value = key,
                    onValueChange = { key = sanitizeSuperKeyInput(it) },
                    label = stringResource(R.string.superkey_hint),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                    ),
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TextButton(
                        text = if (visible) stringResource(R.string.patch_superkey_hide) else stringResource(R.string.patch_superkey_show),
                        onClick = { visible = !visible },
                        enabled = !busy,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        text = stringResource(android.R.string.ok),
                        onClick = { onSubmit(key) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        enabled = !busy && key.isNotBlank()
                    )
                }
            }
        }
    }
}

@Composable
private fun SuperKeyDialog(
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
private fun KPMControlDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var controlParam by remember { mutableStateOf("") }

    WindowDialog(
        show = true,
        title = stringResource(R.string.kpm_control_dialog_title),
        summary = stringResource(R.string.kpm_control_dialog_content),
        onDismissRequest = onDismiss
    ) {
        TextField(
            value = controlParam,
            label = stringResource(R.string.kpm_control_paramters),
            onValueChange = { controlParam = it }
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            TextButton(
                text = stringResource(android.R.string.cancel),
                onClick = onDismiss,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(20.dp))
            TextButton(
                text = stringResource(android.R.string.ok),
                onClick = {
                    onDismiss()
                    onConfirm(controlParam)
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.textButtonColorsPrimary(),
                enabled = controlParam.isNotBlank()
            )
        }
    }
}

@Composable
private fun ChipLabel(text: String) {
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = colorScheme.tertiaryContainer
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            lineHeight = 14.sp,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
            color = colorScheme.onTertiaryContainer,
            maxLines = 1
        )
    }
}

@Composable
private fun ActionButton(
    icon: ImageVector,
    textRes: Int,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        minHeight = 35.dp,
        minWidth = 35.dp,
        backgroundColor = colorScheme.secondaryContainer
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(textRes),
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp
            )
        }
    }
}

@Composable
private fun KPModuleItem(
    module: KPModel.KPMInfo,
    onUnload: () -> Unit,
    onControl: () -> Unit,
) {
    Card(pressFeedbackType = PressFeedbackType.Sink) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = module.name,
                        fontSize = 17.sp,
                        fontWeight = FontWeight(550),
                        color = colorScheme.onSurface,
                        modifier = Modifier.weight(1f, false)
                    )
                    if (module.loadSource == "embedded") {
                        Spacer(Modifier.width(6.dp))
                        ChipLabel(stringResource(R.string.kpm_embedded))
                    }
                }
                val summaryColor = colorScheme.onSurfaceVariantSummary
                Text(
                    text = "${stringResource(R.string.kpm_version)}: ${module.version}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight(550),
                    color = summaryColor
                )
                Text(
                    text = "${stringResource(R.string.kpm_author)}: ${module.author}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight(550),
                    color = summaryColor
                )
                if (module.args.isNotBlank()) {
                    Text(
                        text = "${stringResource(R.string.kpm_args)}: ${module.args}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight(550),
                        color = summaryColor
                    )
                }
            }

            Text(
                text = module.description,
                modifier = Modifier.padding(horizontal = 16.dp),
                fontSize = 14.sp,
                color = colorScheme.onSurfaceVariantSummary,
                overflow = TextOverflow.Ellipsis,
                maxLines = 4
            )

            HorizontalDivider(
                modifier = Modifier
                    .padding(vertical = 8.dp)
                    .padding(horizontal = 16.dp),
                thickness = 0.5.dp,
                color = colorScheme.outline.copy(alpha = 0.5f)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                ActionButton(MiuixIcons.Settings, R.string.kpm_control, onControl)
                if (module.loadSource != "embedded") {
                    Spacer(modifier = Modifier.width(12.dp))
                    ActionButton(MiuixIcons.Delete, R.string.kpm_unload, onUnload)
                }
            }
        }
    }
}
