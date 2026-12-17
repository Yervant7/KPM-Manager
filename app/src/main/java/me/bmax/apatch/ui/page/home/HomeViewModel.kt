package me.bmax.apatch.ui.page.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.bmax.apatch.APApplication
import me.bmax.apatch.services.KpmRootClient
import me.bmax.apatch.util.Version

class HomeViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var refreshJob: Job? = null

    fun refresh(state: APApplication.State) {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(kpState = state, isRefreshing = true) }

            val key = APApplication.superKey

            var kpVersion = ""
            var kpBuildTime = ""
            var kpmCount = 0

            if ((state == APApplication.State.KERNELPATCH_INSTALLED ||
                    state == APApplication.State.KERNELPATCH_NEED_REBOOT) &&
                key.isNotEmpty()
            ) {
                val verLong = KpmRootClient.getKernelPatchVersion(key)
                if (verLong > 0L) {
                    kpVersion = Version.uInt2String(verLong.toUInt())
                }
                val buildTime = KpmRootClient.getKernelPatchBuildTime(key)
                if (buildTime.isNotBlank() && !buildTime.startsWith("ERROR_")) {
                    kpBuildTime = buildTime
                }
                val count = runCatching { KpmRootClient.getModuleCount(key) }.getOrDefault(0L)
                if (count >= 0L) kpmCount = count.toInt()
            }

            _uiState.update {
                it.copy(
                    kpState = state,
                    kpVersion = kpVersion,
                    kpBuildTime = kpBuildTime,
                    kpmCount = kpmCount,
                    isRefreshing = false,
                )
            }
        }
    }
}
