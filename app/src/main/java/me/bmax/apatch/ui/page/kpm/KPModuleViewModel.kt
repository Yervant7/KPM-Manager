package me.bmax.apatch.ui.page.kpm

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.bmax.apatch.Natives
import me.bmax.apatch.data.repository.KPModuleRepository
import me.bmax.apatch.data.repository.KPModuleRepositoryImpl
import java.text.Collator
import java.util.Locale

class KPModuleViewModel(
    private val moduleRepo: KPModuleRepository = KPModuleRepositoryImpl
) : ViewModel() {

    private val _uiState = MutableStateFlow(KPModuleUiState())
    val uiState = _uiState.asStateFlow()

    private var fetchJob: Job? = null
    private var searchJob: Job? = null

    private val collator = Collator.getInstance(Locale.getDefault())
    private val nameComparator = compareBy(collator, KPModel.KPMInfo::name)

    /** Recomputes the single visible list held in [KPModuleUiState]. */
    private fun KPModuleUiState.withVisibleModules(): KPModuleUiState {
        val trimmed = search.trim()
        val visible = modules.filter {
            trimmed.isEmpty() ||
                    it.name.contains(trimmed, true) ||
                    it.author.contains(trimmed, true) ||
                    it.description.contains(trimmed, true)
        }
        return copy(filteredModules = visible)
    }

    fun loadIfNeeded() {
        val state = _uiState.value
        if (state.isRefreshing) return
        if (!state.hasLoaded || state.error != null) fetchModuleList()
    }

    fun fetchModuleList() {
        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true, error = null) }
            try {
                withContext(Dispatchers.IO) { refreshModuleList() }
                _uiState.update { it.copy(isRefreshing = false, hasLoaded = true, error = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("KPM", "fetchModuleList failed", e)
                _uiState.update { it.copy(isRefreshing = false, hasLoaded = false, error = e) }
            }
        }
    }

    private suspend fun refreshModuleList() {
        val modules = moduleRepo.listModules().sortedWith(nameComparator)
        _uiState.update {
            it.copy(modules = modules, hasLoaded = true, error = null).withVisibleModules()
        }
    }

    suspend fun loadModule(uri: Uri): Int = runBusy("Load failed") {
        val rc = moduleRepo.loadModule(uri, "")
        refreshModuleList()
        rc
    } ?: -1

    suspend fun uninstallModule(module: KPModel.KPMInfo): Boolean {
        if (module.loadSource == "embedded") return false
        return runBusy("Unload failed") {
            val ok = moduleRepo.unloadModule(module.name)
            refreshModuleList()
            ok
        } ?: false
    }

    private suspend fun <T> runBusy(errorTag: String, block: suspend () -> T): T? {
        _uiState.update { it.copy(isRefreshing = true) }
        return try {
            withContext(Dispatchers.IO) { block() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("KPM", errorTag, e)
            null
        } finally {
            _uiState.update { it.copy(isRefreshing = false) }
        }
    }

    fun openControlDialog(module: KPModel.KPMInfo) {
        _uiState.update { it.copy(controlTarget = module, showControlDialog = true) }
    }

    fun closeControlDialog() {
        _uiState.update { it.copy(showControlDialog = false) }
    }

    fun updateSearch(query: String) {
        _uiState.update { it.copy(search = query) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(200)
            _uiState.update { it.withVisibleModules() }
        }
    }

    suspend fun controlModule(name: String, param: String): Natives.KPMCtlRes =
        withContext(Dispatchers.IO) { moduleRepo.controlModule(name, param) }
}
