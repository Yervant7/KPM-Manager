package me.bmax.apatch.ui.page.patch

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import me.bmax.apatch.APApplication
import me.bmax.apatch.ui.page.kpm.KPModel
import me.bmax.apatch.ui.page.patch.utils.PatchEngine
import me.bmax.apatch.ui.page.patch.utils.checkSuperKeyValidation
import me.bmax.apatch.ui.page.patch.utils.generateRandomSuperKey
import me.bmax.apatch.ui.page.patch.utils.sanitizeSuperKeyInput

class PatchesViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(PatchUiState())
    val uiState: StateFlow<PatchUiState> = _uiState.asStateFlow()

    /** Synchronous Compose state for the SuperKey TextField to avoid async StateFlow IME glitches. */
    var superKeyInput by mutableStateOf("")
        private set

    private val _log = MutableStateFlow("")
    val log: StateFlow<String> = _log.asStateFlow()

    private val actionMutex = Mutex()
    private val logBuilder = StringBuilder()

    private val patchEngine by lazy {
        PatchEngine(
            onLog = { line ->
                synchronized(logBuilder) {
                    if (logBuilder.isNotEmpty()) logBuilder.append('\n')
                    logBuilder.append(line)
                    _log.value = logBuilder.toString()
                }
            },
            onError = { errMsg ->
                _uiState.update { state ->
                    val combined = if (state.error.isBlank()) errMsg else "${state.error}\n$errMsg"
                    state.copy(error = combined)
                }
            },
            onStateUpdate = { updateBlock ->
                val prevKey = _uiState.value.superkey
                _uiState.update(updateBlock)
                val newKey = _uiState.value.superkey
                if (newKey != prevKey) {
                    viewModelScope.launch(Dispatchers.Main.immediate) {
                        superKeyInput = newKey
                    }
                }
            }
        )
    }

    private var activeMode: PatchMode? = null

    fun initMode(mode: PatchMode) {
        if (activeMode == mode && patchEngine.isPrepared) return
        activeMode = mode
        viewModelScope.launch(Dispatchers.IO) {
            actionMutex.withLock {
                synchronized(logBuilder) { logBuilder.clear() }
                _log.value = ""
                val initialKey = APApplication.superKey.takeIf { checkSuperKeyValidation(it) }.orEmpty()
                withContext(Dispatchers.Main.immediate) {
                    superKeyInput = initialKey
                }
                _uiState.value = PatchUiState(
                    mode = mode,
                    isRunning = true,
                    superkey = initialKey,
                )
                try {
                    patchEngine.prepareEnv()
                    if (mode == PatchMode.PATCH_AND_INSTALL || mode == PatchMode.INSTALL_TO_NEXT_SLOT) {
                        patchEngine.extractAndParseBootimg(mode, initialKey)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _uiState.update { it.copy(error = e.message ?: "Initialization failed") }
                } finally {
                    _uiState.update { it.copy(isRunning = false) }
                }
            }
        }
    }

    fun selectKpimg(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            actionMutex.withLock {
                _uiState.update { it.copy(isRunning = true, error = "") }
                try {
                    if (!patchEngine.isPrepared) patchEngine.prepareEnv()
                    patchEngine.selectAndParseKpimg(uri)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _uiState.update {
                        it.copy(
                            kpimgSelected = false,
                            kpimgName = "",
                            kpimgInfo = KPModel.KPImgInfo(),
                            error = e.message ?: "Failed to load kpimg"
                        )
                    }
                } finally {
                    _uiState.update { it.copy(isRunning = false) }
                }
            }
        }
    }

    fun selectBootimg(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            actionMutex.withLock {
                _uiState.update {
                    it.copy(
                        isRunning = true,
                        error = "",
                        kimgInfo = KPModel.KImgInfo(),
                        existedExtras = emptyList()
                    )
                }
                try {
                    if (!patchEngine.isPrepared) patchEngine.prepareEnv()
                    patchEngine.copyAndParseBootimg(uri, _uiState.value.superkey)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _uiState.update { it.copy(error = e.message ?: "Failed to load boot.img") }
                } finally {
                    _uiState.update { it.copy(isRunning = false) }
                }
            }
        }
    }

    fun extractRootBootimg() {
        val mode = _uiState.value.mode
        viewModelScope.launch(Dispatchers.IO) {
            actionMutex.withLock {
                _uiState.update {
                    it.copy(
                        isRunning = true,
                        error = "",
                        kimgInfo = KPModel.KImgInfo(),
                        existedExtras = emptyList()
                    )
                }
                try {
                    if (!patchEngine.isPrepared) patchEngine.prepareEnv()
                    patchEngine.extractAndParseBootimg(mode, _uiState.value.superkey)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _uiState.update { it.copy(error = e.message ?: "Failed to obtain boot.img via root") }
                } finally {
                    _uiState.update { it.copy(isRunning = false) }
                }
            }
        }
    }

    fun embedKPM(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            actionMutex.withLock {
                _uiState.update { it.copy(isRunning = true, error = "") }
                try {
                    if (!patchEngine.isPrepared) patchEngine.prepareEnv()
                    patchEngine.embedKPM(uri)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _uiState.update { it.copy(error = e.message ?: "Failed to embed KPM") }
                } finally {
                    _uiState.update { it.copy(isRunning = false) }
                }
            }
        }
    }

    fun setSuperKey(rawKey: String) {
        val clean = sanitizeSuperKeyInput(rawKey)
        superKeyInput = clean
        _uiState.update { it.copy(superkey = clean) }
    }

    fun randomizeSuperKey() {
        val generated = generateRandomSuperKey()
        superKeyInput = generated
        _uiState.update { it.copy(superkey = generated) }
    }

    fun removeExistedExtra(extra: KPModel.IExtraInfo) {
        _uiState.update { it.copy(existedExtras = it.existedExtras - extra) }
    }

    fun removeNewExtra(index: Int) {
        _uiState.update { state ->
            if (index !in state.newExtras.indices) return@update state
            state.copy(
                newExtras = state.newExtras.toMutableList().apply { removeAt(index) },
                newExtrasFileName = state.newExtrasFileName.toMutableList().apply { removeAt(index) }
            )
        }
    }

    fun startPatch() {
        val snapshot = _uiState.value
        viewModelScope.launch(Dispatchers.IO) {
            actionMutex.withLock {
                synchronized(logBuilder) { logBuilder.clear() }
                _log.value = ""
                _uiState.update {
                    it.copy(
                        isPatching = true,
                        isPatchDone = false,
                        outputPath = "",
                        error = ""
                    )
                }
                try {
                    patchEngine.doPatch(snapshot, snapshot.mode)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val msg = e.message ?: "Patch failed"
                    synchronized(logBuilder) {
                        if (logBuilder.isNotEmpty()) logBuilder.append('\n')
                        logBuilder.append("Error: ").append(msg)
                        _log.value = logBuilder.toString()
                    }
                    _uiState.update { it.copy(error = msg) }
                } finally {
                    _uiState.update { it.copy(isPatching = false, isPatchDone = true) }
                }
            }
        }
    }
}
