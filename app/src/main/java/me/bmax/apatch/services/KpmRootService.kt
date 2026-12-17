package me.bmax.apatch.services

import android.content.Intent
import android.os.Bundle
import android.os.IBinder
import android.os.Process
import com.topjohnwu.superuser.ipc.RootService
import me.bmax.apatch.IKpmRootService
import me.bmax.apatch.Natives

/**
 * Runs in a root (`uid=0`) process via libsu's [RootService] so that every
 * KernelPatch supercall executes with root privileges.
 */
class KpmRootService : RootService() {

    override fun onCreate() {
        super.onCreate()
        Natives.load(applicationInfo.nativeLibraryDir)
    }

    override fun onBind(intent: Intent): IBinder = object : IKpmRootService.Stub() {
        override fun isRoot(): Boolean = Process.myUid() == 0

        override fun isReady(superKey: String): Boolean {
            Natives.load(applicationInfo.nativeLibraryDir)
            return Natives.nativeReady(superKey)
        }

        override fun getKernelPatchVersion(superKey: String): Long =
            Natives.nativeKernelPatchVersion(superKey)

        override fun getKernelPatchBuildTime(superKey: String): String =
            Natives.nativeKernelPatchBuildTime(superKey)

        override fun getModuleCount(superKey: String): Long =
            Natives.nativeKernelPatchModuleNum(superKey)

        override fun listModules(superKey: String): String =
            Natives.nativeKernelPatchModuleList(superKey)

        override fun getModuleInfo(superKey: String, moduleName: String): String =
            Natives.nativeKernelPatchModuleInfo(superKey, moduleName)

        override fun loadModule(superKey: String, modulePath: String, args: String): Long =
            Natives.nativeLoadKernelPatchModule(superKey, modulePath, args)

        override fun unloadModule(superKey: String, moduleName: String): Long =
            Natives.nativeUnloadKernelPatchModule(superKey, moduleName)

        override fun controlModule(
            superKey: String,
            moduleName: String,
            controlArg: String
        ): Bundle {
            val res = Natives.nativeControlKernelPatchModule(superKey, moduleName, controlArg)
            return Bundle().apply {
                putLong(KEY_RC, res.rc)
                putString(KEY_OUT_MSG, res.outMsg)
            }
        }
    }

    companion object {
        const val KEY_RC = "rc"
        const val KEY_OUT_MSG = "outMsg"
    }
}
