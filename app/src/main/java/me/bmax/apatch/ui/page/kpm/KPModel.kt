package me.bmax.apatch.ui.page.kpm

import android.os.Parcelable
import androidx.annotation.Keep
import androidx.compose.runtime.Immutable
import kotlinx.parcelize.Parcelize

object KPModel {

    enum class ExtraType(val desc: String) {
        NONE("none"),
        KPM("kpm"),
        SHELL("shell"),
        EXEC("exec"),
        RAW("raw"),
        ANDROID_RC("android_rc");
    }

    enum class TriggerEvent(val event: String) {
        PRE_KERNEL_INIT("pre-kernel-init"),
        POST_KERNEL_INIT("post-kernel-init"),
        PRE_EXEC_INIT("pre-exec-init"),
    }

    interface IExtraInfo : Parcelable {
        var type: ExtraType
        var name: String
        var event: String
        var args: String
    }

    @Immutable
    @Parcelize
    @Keep
    data class KPMInfo(
        override var type: ExtraType,
        override var name: String,
        override var event: String,
        override var args: String,
        var version: String,
        var license: String,
        var author: String,
        var description: String,
        /** file, embedded, or empty when the kernel did not report a source. */
        var loadSource: String = "",
    ) : IExtraInfo

    @Immutable
    @Keep
    data class KPImgInfo(
        val version: String = "",
        val compileTime: String = "",
        val config: String = "",
        val superKey: String = "",
    )

    @Immutable
    @Keep
    data class KImgInfo(
        val banner: String = "",
        val patched: Boolean = false,
    )
}
