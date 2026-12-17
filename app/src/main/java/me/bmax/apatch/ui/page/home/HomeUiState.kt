package me.bmax.apatch.ui.page.home

import android.os.Build
import me.bmax.apatch.APApplication
import me.bmax.apatch.util.Version
import me.bmax.apatch.util.getAbiInfo
import me.bmax.apatch.util.getDeviceInfo
import me.bmax.apatch.util.getKernelVersion
import me.bmax.apatch.util.getSystemVersion
import me.bmax.apatch.util.isABDevice

data class HomeUiState(
    val kpState: APApplication.State = APApplication.State.CHECKING_ROOT,
    val kpVersion: String = "",
    val kpBuildTime: String = "",
    val kpmCount: Int = 0,
    val managerVersion: String = run {
        val (name, code) = Version.getManagerVersion()
        "$name ($code)"
    },
    val deviceInfo: String = getDeviceInfo(),
    val kernelVersion: String = getKernelVersion(),
    val androidVersion: String = getSystemVersion(),
    val fingerprint: String = Build.FINGERPRINT,
    val abi: String = getAbiInfo(),
    val isAbDevice: Boolean = isABDevice(),
    val isRefreshing: Boolean = false,
)
