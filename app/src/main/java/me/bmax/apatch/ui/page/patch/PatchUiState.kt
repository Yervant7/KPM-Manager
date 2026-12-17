package me.bmax.apatch.ui.page.patch

import me.bmax.apatch.ui.page.kpm.KPModel

data class PatchUiState(
    val mode: PatchMode = PatchMode.PATCH_ONLY,
    val isRunning: Boolean = false,
    val isPatching: Boolean = false,
    val isPatchDone: Boolean = false,
    val needReboot: Boolean = false,
    val kpimgSelected: Boolean = false,
    val kpimgName: String = "",
    val kpimgInfo: KPModel.KPImgInfo = KPModel.KPImgInfo(),
    val bootSelected: Boolean = false,
    val bootName: String = "",
    val bootSlot: String = "",
    val bootDev: String = "",
    val kimgInfo: KPModel.KImgInfo = KPModel.KImgInfo(),
    val superkey: String = "",
    val existedExtras: List<KPModel.IExtraInfo> = emptyList(),
    val newExtras: List<KPModel.IExtraInfo> = emptyList(),
    val newExtrasFileName: List<String> = emptyList(),
    val outputPath: String = "",
    val error: String = "",
) {
    val canStartPatch: Boolean
        get() = !isRunning &&
            !isPatching &&
            kpimgSelected &&
            kpimgInfo.version.isNotEmpty() &&
            kimgInfo.banner.isNotEmpty() &&
            superkey.isNotEmpty()
}
