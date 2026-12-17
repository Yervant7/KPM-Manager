package me.bmax.apatch

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.util.Log
import android.widget.Toast
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import me.bmax.apatch.services.KpmRootClient
import me.bmax.apatch.util.SuperKeyStore
import kotlin.system.exitProcess

lateinit var apApp: APApplication

const val TAG = "KPM"

class APApplication : Application() {

    enum class State {
        CHECKING_ROOT,
        NO_ROOT,
        NEED_SUPERKEY,
        KERNELPATCH_INSTALLED,
        KERNELPATCH_NEED_REBOOT,
    }

    companion object {
        const val DEFAULT_SCONTEXT = "u:r:untrusted_app:s0"

        private const val SP_NAME = "config"
        lateinit var sharedPreferences: SharedPreferences

        private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val initMutex = Mutex()

        private val _kpStateLiveData = MutableLiveData(State.CHECKING_ROOT)
        val kpStateLiveData: LiveData<State> = _kpStateLiveData

        /** The SuperKey provided by the user; empty until authenticated. */
        @Volatile
        var superKey: String = ""
            private set

        /**
         * Ensures root access (via the device's `su` method) and binds [KpmRootClient],
         * then checks any persisted SuperKey inside the root process.
         */
        fun initializeSession() {
            appScope.launch {
                initMutex.withLock {
                    _kpStateLiveData.postValue(State.CHECKING_ROOT)
                    val svc = KpmRootClient.ensureConnected()
                    if (svc == null) {
                        superKey = ""
                        _kpStateLiveData.postValue(State.NO_ROOT)
                        return@withLock
                    }

                    val savedKey = SuperKeyStore.load(sharedPreferences)
                    if (!savedKey.isNullOrEmpty() && KpmRootClient.isReady(savedKey)) {
                        superKey = savedKey
                        _kpStateLiveData.postValue(State.KERNELPATCH_INSTALLED)
                    } else {
                        superKey = ""
                        _kpStateLiveData.postValue(State.NEED_SUPERKEY)
                    }
                }
            }
        }

        /**
         * Authenticates [key] against KernelPatch from the `uid=0` root process.
         * When accepted, persists it encrypted if [persist] is true.
         */
        suspend fun applySuperKey(key: String, persist: Boolean): Boolean {
            val svc = KpmRootClient.ensureConnected()
            if (svc == null) {
                superKey = ""
                _kpStateLiveData.postValue(State.NO_ROOT)
                return false
            }

            val ready = key.isNotEmpty() && KpmRootClient.isReady(key)
            if (ready) {
                superKey = key
                if (persist) SuperKeyStore.save(sharedPreferences, key)
                _kpStateLiveData.postValue(State.KERNELPATCH_INSTALLED)
            }
            Log.d(TAG, "superkey accepted: $ready")
            return ready
        }

        fun clearSuperKey() {
            superKey = ""
            SuperKeyStore.clear(sharedPreferences)
            _kpStateLiveData.postValue(State.NEED_SUPERKEY)
        }

        fun markNeedReboot() {
            _kpStateLiveData.postValue(State.KERNELPATCH_NEED_REBOOT)
        }

        fun hasRootAccess(): Boolean {
            val st = _kpStateLiveData.value
            return st == State.NEED_SUPERKEY ||
                st == State.KERNELPATCH_INSTALLED ||
                st == State.KERNELPATCH_NEED_REBOOT
        }
    }

    override fun onCreate() {
        super.onCreate()
        apApp = this

        if (Build.SUPPORTED_ABIS.none { it == "arm64-v8a" }) {
            Toast.makeText(applicationContext, "Unsupported architecture!", Toast.LENGTH_LONG)
                .show()
            Thread.sleep(5000)
            exitProcess(0)
        }

        Shell.enableVerboseLogging = BuildConfig.DEBUG
        Shell.setDefaultBuilder(Shell.Builder.create().setTimeout(10))

        sharedPreferences = getSharedPreferences(SP_NAME, Context.MODE_PRIVATE)
        KpmRootClient.setDisconnectListener { initializeSession() }
        initializeSession()
    }
}
