package me.bmax.apatch.services

import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.util.Log
import com.topjohnwu.superuser.Shell
import com.topjohnwu.superuser.ipc.RootService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import me.bmax.apatch.IKpmRootService
import me.bmax.apatch.Natives
import me.bmax.apatch.apApp
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Manages the connection to [KpmRootService] and routes every KernelPatch
 * supercall through the `uid=0` root process.
 */
object KpmRootClient {
    private const val TAG = "KpmRootClient"
    private const val BIND_TIMEOUT_MS = 15_000L

    private val connectMutex = Mutex()

    @Volatile
    private var service: IKpmRootService? = null

    @Volatile
    private var onDisconnect: (() -> Unit)? = null

    fun setDisconnectListener(listener: () -> Unit) {
        onDisconnect = listener
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val svc = IKpmRootService.Stub.asInterface(binder)
            service = svc
            pendingBind?.complete(svc)
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            pendingBind?.complete(null)
            onDisconnect?.invoke()
        }
    }

    @Volatile
    private var pendingBind: CompletableDeferred<IKpmRootService?>? = null

    /**
     * Ensures a root shell is available (via the device's `su` provider) and
     * binds [KpmRootService]. Returns `null` if root access was not granted.
     */
    suspend fun ensureConnected(): IKpmRootService? = connectMutex.withLock {
        service?.takeIf { it.asBinder().pingBinder() }?.let { return@withLock it }

        val shell = suspendCancellableCoroutine { cont ->
            Shell.getShell { s ->
                if (cont.isActive) cont.resume(s)
            }
        }
        if (!shell.isRoot) {
            runCatching { shell.close() }
            return@withLock null
        }

        val deferred = CompletableDeferred<IKpmRootService?>()
        pendingBind = deferred

        withContext(Dispatchers.Main.immediate) {
            val intent = Intent(apApp, KpmRootService::class.java)
            RootService.bind(intent, connection)
        }

        val bound = withTimeoutOrNull(BIND_TIMEOUT_MS) { deferred.await() }
        pendingBind = null
        if (bound == null) {
            Log.e(TAG, "Timed out binding KpmRootService")
            return@withLock null
        }
        val isUid0 = runCatching { bound.isRoot }.getOrDefault(false)
        if (!isUid0) {
            Log.e(TAG, "KpmRootService is not running as root")
            return@withLock null
        }
        bound
    }

    private suspend fun requireService(): IKpmRootService =
        ensureConnected() ?: throw IllegalStateException("Root service unavailable")

    suspend fun isReady(superKey: String): Boolean = withContext(Dispatchers.IO) {
        val svc = ensureConnected() ?: return@withContext false
        runCatching { svc.isReady(superKey) }.getOrDefault(false)
    }

    suspend fun getKernelPatchVersion(superKey: String): Long = withContext(Dispatchers.IO) {
        runCatching { requireService().getKernelPatchVersion(superKey) }.getOrDefault(0L)
    }

    suspend fun getKernelPatchBuildTime(superKey: String): String = withContext(Dispatchers.IO) {
        runCatching { requireService().getKernelPatchBuildTime(superKey) }.getOrDefault("")
    }

    suspend fun getModuleCount(superKey: String): Long = withContext(Dispatchers.IO) {
        requireService().getModuleCount(superKey)
    }

    suspend fun listModules(superKey: String): String = withContext(Dispatchers.IO) {
        requireService().listModules(superKey)
    }

    suspend fun getModuleInfo(superKey: String, moduleName: String): String =
        withContext(Dispatchers.IO) {
            requireService().getModuleInfo(superKey, moduleName)
        }

    suspend fun loadModule(superKey: String, modulePath: String, args: String): Long =
        withContext(Dispatchers.IO) {
            requireService().loadModule(superKey, modulePath, args)
        }

    suspend fun unloadModule(superKey: String, moduleName: String): Long =
        withContext(Dispatchers.IO) {
            requireService().unloadModule(superKey, moduleName)
        }

    suspend fun controlModule(
        superKey: String,
        moduleName: String,
        controlArg: String
    ): Natives.KPMCtlRes = withContext(Dispatchers.IO) {
        val bundle = requireService().controlModule(superKey, moduleName, controlArg)
        Natives.KPMCtlRes(
            bundle.getLong(KpmRootService.KEY_RC, -1L),
            bundle.getString(KpmRootService.KEY_OUT_MSG)
        )
    }
}
