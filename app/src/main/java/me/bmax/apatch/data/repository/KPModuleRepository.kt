package me.bmax.apatch.data.repository

import android.net.Uri
import me.bmax.apatch.Natives
import me.bmax.apatch.ui.page.kpm.KPModel

interface KPModuleRepository {
    suspend fun listModules(): List<KPModel.KPMInfo>

    suspend fun loadModule(uri: Uri, args: String = ""): Int

    suspend fun unloadModule(name: String): Boolean

    suspend fun controlModule(name: String, param: String): Natives.KPMCtlRes
}
