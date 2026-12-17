package me.bmax.apatch.data.repository

import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.bmax.apatch.APApplication
import me.bmax.apatch.Natives
import me.bmax.apatch.apApp
import me.bmax.apatch.services.KpmRootClient
import me.bmax.apatch.ui.page.kpm.KPModel
import java.io.File
import java.io.IOException

object KPModuleRepositoryImpl : KPModuleRepository {
    private const val TAG = "KPModuleRepo"

    override suspend fun listModules(): List<KPModel.KPMInfo> = withContext(Dispatchers.IO) {
        val key = APApplication.superKey
        val num = KpmRootClient.getModuleCount(key)
        check(num >= 0) { "KernelPatch query failed: $num" }
        val names = if (num > 0) KpmRootClient.listModules(key) else ""

        names.split('\n').map(String::trim).filter(String::isNotBlank).map { kernelName ->
            val lines = KpmRootClient.getModuleInfo(key, kernelName).split('\n')
            fun value(k: String) =
                lines.firstOrNull { it.startsWith("$k=") }?.removePrefix("$k=") ?: ""

            KPModel.KPMInfo(
                type = KPModel.ExtraType.KPM,
                name = value("name").ifBlank { kernelName },
                event = value("load_event"),
                args = value("args"),
                version = value("version"),
                license = value("license"),
                author = value("author"),
                description = value("description"),
                loadSource = value("load_source").ifBlank {
                    if (value("embedded") == "1") "embedded" else ""
                },
            )
        }
    }

    override suspend fun loadModule(uri: Uri, args: String): Int = withContext(Dispatchers.IO) {
        val kpmDir = File(apApp.cacheDir, "kpm").apply {
            deleteRecursively()
            mkdirs()
        }
        val rand = (1..4).map { ('a'..'z').random() }.joinToString("")
        val kpmFile = File(kpmDir, "$rand.kpm")

        try {
            val inputStream = apApp.contentResolver.openInputStream(uri)
                ?: throw IOException("Failed to open URI")
            inputStream.buffered().use { input ->
                kpmFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            kpmFile.setReadable(true, false)
            KpmRootClient.loadModule(APApplication.superKey, kpmFile.absolutePath, args).toInt()
        } catch (e: Exception) {
            Log.e(TAG, "Load kpm error", e)
            -1
        } finally {
            kpmFile.delete()
        }
    }

    override suspend fun unloadModule(name: String): Boolean = withContext(Dispatchers.IO) {
        KpmRootClient.unloadModule(APApplication.superKey, name) == 0L
    }

    override suspend fun controlModule(name: String, param: String): Natives.KPMCtlRes =
        withContext(Dispatchers.IO) {
            KpmRootClient.controlModule(APApplication.superKey, name, param)
        }
}
