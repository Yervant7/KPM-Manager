package me.bmax.apatch

import android.os.Parcelable
import androidx.annotation.Keep
import androidx.compose.runtime.Immutable
import dalvik.annotation.optimization.FastNative
import kotlinx.parcelize.Parcelize

object Natives {
    @Volatile
    private var loaded = false

    fun load(nativeLibDir: String? = null) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            try {
                System.loadLibrary("apjni")
            } catch (e: UnsatisfiedLinkError) {
                if (nativeLibDir != null) {
                    System.load("$nativeLibDir/libapjni.so")
                } else {
                    throw e
                }
            }
            loaded = true
        }
    }

    @Immutable
    @Parcelize
    @Keep
    data class Profile(
        var uid: Int = 0,
        var toUid: Int = 0,
        var scontext: String = APApplication.DEFAULT_SCONTEXT,
    ) : Parcelable

    @Keep
    class KPMCtlRes {
        var rc: Long = 0
        var outMsg: String? = null

        constructor()

        constructor(rc: Long, outMsg: String?) {
            this.rc = rc
            this.outMsg = outMsg
        }
    }

    @FastNative
    private external fun nativeSu(superKey: String, toUid: Int, scontext: String?): Long

    @FastNative
    external fun nativeReady(superKey: String): Boolean

    @FastNative
    private external fun nativeSuUids(superKey: String): IntArray

    @FastNative
    external fun nativeKernelPatchVersion(superKey: String): Long

    @FastNative
    external fun nativeKernelPatchBuildTime(superKey: String): String

    external fun nativeLoadKernelPatchModule(
        superKey: String, modulePath: String, args: String
    ): Long

    external fun nativeUnloadKernelPatchModule(superKey: String, moduleName: String): Long

    @FastNative
    external fun nativeKernelPatchModuleNum(superKey: String): Long

    @FastNative
    external fun nativeKernelPatchModuleList(superKey: String): String

    @FastNative
    external fun nativeKernelPatchModuleInfo(superKey: String, moduleName: String): String

    external fun nativeControlKernelPatchModule(
        superKey: String, modName: String, jctlargs: String
    ): KPMCtlRes

    @FastNative
    private external fun nativeGrantSu(
        superKey: String, uid: Int, toUid: Int, scontext: String?
    ): Long

    @FastNative
    private external fun nativeRevokeSu(superKey: String, uid: Int): Long

    @FastNative
    private external fun nativeSetUidExclude(superKey: String, uid: Int, exclude: Int): Int

    @FastNative
    private external fun nativeGetUidExclude(superKey: String, uid: Int): Int

    @FastNative
    private external fun nativeSuProfile(superKey: String, uid: Int): Profile

    @Keep
    @FastNative
    private external fun nativeControlFeature(superKey: String, featureName: String, state: Int): Long
}
