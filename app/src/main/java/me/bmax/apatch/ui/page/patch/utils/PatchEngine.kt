package me.bmax.apatch.ui.page.patch.utils

import android.net.Uri
import android.system.Os
import android.util.Log
import com.topjohnwu.superuser.CallbackList
import com.topjohnwu.superuser.Shell
import com.topjohnwu.superuser.ShellUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.bmax.apatch.APApplication
import me.bmax.apatch.apApp
import me.bmax.apatch.ui.page.kpm.KPModel
import me.bmax.apatch.ui.page.patch.PatchMode
import me.bmax.apatch.ui.page.patch.PatchUiState
import me.bmax.apatch.util.SimpleIni
import me.bmax.apatch.util.Version
import java.io.File
import java.io.IOException

private const val TAG = "PatchEngine"

class PatchEngine(
    private val onLog: (String) -> Unit,
    private val onError: (String) -> Unit,
    private val onStateUpdate: (PatchUiState.() -> PatchUiState) -> Unit
) {
    val patchDir: File = File(apApp.filesDir, "patch")
    var srcBoot: File = File(patchDir, "boot.img")
        private set
    val kpimgFile: File
        get() = File(patchDir, "kpimg")

    var isPrepared: Boolean = false
        private set

    private data class ExecResult(
        val success: Boolean,
        val stdout: List<String>,
        val stderr: List<String>,
    )

    private fun runLocal(vararg args: String): ExecResult {
        val pb = ProcessBuilder(*args).apply {
            directory(patchDir)
            environment()["ASH_STANDALONE"] = "1"
        }
        val proc = pb.start()
        val out = mutableListOf<String>()
        val err = mutableListOf<String>()
        val outThread = Thread {
            proc.inputStream.bufferedReader().useLines { lines ->
                lines.forEach { out.add(it) }
            }
        }
        val errThread = Thread {
            proc.errorStream.bufferedReader().useLines { lines ->
                lines.forEach { err.add(it) }
            }
        }
        outThread.start()
        errThread.start()
        val code = proc.waitFor()
        outThread.join()
        errThread.join()
        return ExecResult(code == 0, out, err)
    }

    private fun requireRootShell(): Shell {
        val shell = Shell.getShell()
        if (!shell.isRoot) {
            throw IOException("Root access is required for direct boot.img extraction and flashing")
        }
        return shell
    }

    private fun runRoot(shell: Shell, vararg commands: String): ExecResult {
        val out = mutableListOf<String>()
        val err = mutableListOf<String>()
        val res = shell.newJob().add(*commands).to(out, err).exec()
        return ExecResult(res.isSuccess, out, err)
    }

    suspend fun prepareEnv() = withContext(Dispatchers.IO) {
        if (patchDir.exists() && !patchDir.deleteRecursively()) {
            // Previous root run may have created root-owned files inside patchDir
            runCatching {
                val shell = Shell.getShell()
                if (shell.isRoot) {
                    shell.newJob()
                        .add("rm -rf ${ShellUtils.escapedString(patchDir.absolutePath)}")
                        .exec()
                }
            }
        }
        patchDir.mkdirs()

        val execs = listOf("libkptools.so", "libbusybox.so", "libbootctl.so")
        val nativeDir = File(apApp.applicationInfo.nativeLibraryDir)
        val libs = nativeDir.listFiles { _, name -> execs.contains(name) } ?: emptyArray()

        for (lib in libs) {
            val name = lib.name.removePrefix("lib").removeSuffix(".so")
            val dest = File(patchDir, name)
            try {
                if (dest.exists()) dest.delete()
                Os.symlink(lib.absolutePath, dest.absolutePath)
            } catch (e: Exception) {
                Log.w(TAG, "Symlink failed for $name, falling back to copy: ${e.message}")
                lib.inputStream().buffered().use { input ->
                    dest.outputStream().buffered().use { output ->
                        input.copyTo(output)
                    }
                }
                dest.setExecutable(true, false)
            }
        }

        if (!File(patchDir, "kptools").exists()) {
            val msg = "kptools binary not found in ${nativeDir.absolutePath}"
            onError(msg)
            throw IOException(msg)
        }

        for (script in listOf("boot_patch.sh", "boot_extract.sh", "util_functions.sh")) {
            val dest = File(patchDir, script)
            apApp.assets.open(script).buffered().use { input ->
                dest.outputStream().buffered().use { output ->
                    input.copyTo(output)
                }
            }
            dest.setExecutable(true, false)
        }

        isPrepared = true
    }

    suspend fun selectAndParseKpimg(uri: Uri) = withContext(Dispatchers.IO) {
        val displayName = resolveDisplayName(apApp, uri)
        val target = kpimgFile
        if (target.exists()) target.delete()

        val input = apApp.contentResolver.openInputStream(uri)
            ?: throw IOException("Failed to open selected kpimg file")
        input.buffered().use { src ->
            target.outputStream().buffered().use { dst ->
                src.copyTo(dst)
            }
        }

        val res = runLocal(File(patchDir, "kptools").absolutePath, "-l", "-k", target.absolutePath)
        if (!res.success) {
            target.delete()
            val msg = res.stderr.joinToString("\n").ifBlank {
                res.stdout.joinToString("\n").ifBlank { "Invalid kpimg file" }
            }
            onError(msg)
            throw IOException(msg)
        }

        val ini = SimpleIni.parse(res.stdout.joinToString("\n"))
        val kpimg = ini["kpimg"]
        if (kpimg == null || kpimg["version"].isNullOrBlank()) {
            target.delete()
            val msg = "Selected file is not a valid KernelPatch kpimg"
            onError(msg)
            throw IOException(msg)
        }

        onStateUpdate {
            copy(
                kpimgSelected = true,
                kpimgName = displayName,
                kpimgInfo = KPModel.KPImgInfo(
                    version = kpimg["version"].orEmpty(),
                    compileTime = kpimg["compile_time"].orEmpty(),
                    config = kpimg["config"].orEmpty(),
                    superKey = kpimg["superkey"].orEmpty(),
                )
            )
        }
    }

    suspend fun copyAndParseBootimg(uri: Uri, currentSuperKey: String) = withContext(Dispatchers.IO) {
        val displayName = resolveDisplayName(apApp, uri)
        cleanupKernelArtifacts(useRoot = false)

        srcBoot = File(patchDir, "boot.img")
        if (srcBoot.exists()) srcBoot.delete()

        val input = apApp.contentResolver.openInputStream(uri)
            ?: throw IOException("Failed to open selected boot.img")
        input.buffered().use { src ->
            srcBoot.outputStream().buffered().use { dst ->
                src.copyTo(dst)
            }
        }

        onStateUpdate {
            copy(
                bootSelected = true,
                bootName = displayName,
                bootDev = srcBoot.absolutePath,
                bootSlot = ""
            )
        }

        parseBootimg(srcBoot.absolutePath, currentSuperKey, useRoot = false)
    }

    suspend fun extractAndParseBootimg(mode: PatchMode, currentSuperKey: String) =
        withContext(Dispatchers.IO) {
            val shell = requireRootShell()
            cleanupKernelArtifacts(useRoot = true)

            val scriptCmd = if (mode == PatchMode.INSTALL_TO_NEXT_SLOT) {
                "./busybox sh boot_extract.sh true"
            } else {
                "./busybox sh boot_extract.sh"
            }

            val res = runRoot(
                shell,
                "export ASH_STANDALONE=1",
                "cd ${ShellUtils.escapedString(patchDir.absolutePath)}",
                scriptCmd
            )
            if (!res.success) {
                val msg = res.stderr.joinToString("\n").ifBlank {
                    res.stdout.joinToString("\n").ifBlank { "boot_extract.sh failed" }
                }
                onError(msg)
                throw IOException(msg)
            }

            val outSlot = res.stdout.firstOrNull { it.startsWith("SLOT=") }
                ?.removePrefix("SLOT=").orEmpty()
            val outDevLine = res.stdout.firstOrNull { it.startsWith("BOOTIMAGE=") }
                ?: run {
                    val msg = "Could not locate boot partition (no BOOTIMAGE= output)"
                    onError(msg)
                    throw IOException(msg)
                }
            val outDev = outDevLine.removePrefix("BOOTIMAGE=").trim()
            srcBoot = File(outDev)

            onStateUpdate {
                copy(
                    bootSelected = true,
                    bootName = outDev,
                    bootSlot = outSlot,
                    bootDev = outDev
                )
            }

            parseBootimg(outDev, currentSuperKey, useRoot = true)
        }

    private fun cleanupKernelArtifacts(useRoot: Boolean) {
        val names = listOf("kernel", "kernel.ori", "new-boot.img")
        if (useRoot) {
            runCatching {
                val shell = Shell.getShell()
                if (shell.isRoot) {
                    val cd = "cd ${ShellUtils.escapedString(patchDir.absolutePath)}"
                    shell.newJob().add(cd, "rm -f kernel kernel.ori new-boot.img").exec()
                }
            }
        } else {
            names.forEach { File(patchDir, it).delete() }
        }
    }

    private fun parseBootimg(bootimg: String, currentSuperKey: String, useRoot: Boolean) {
        val kptools = File(patchDir, "kptools").absolutePath
        val unpackRes = if (useRoot) {
            val shell = requireRootShell()
            runRoot(
                shell,
                "cd ${ShellUtils.escapedString(patchDir.absolutePath)}",
                "./kptools unpacknolog ${ShellUtils.escapedString(bootimg)}"
            )
        } else {
            runLocal(kptools, "unpacknolog", bootimg)
        }

        if (!unpackRes.success) {
            val msg = unpackRes.stderr.joinToString("\n").ifBlank {
                unpackRes.stdout.joinToString("\n").ifBlank { "Failed to unpack boot image" }
            }
            onError(msg)
            onStateUpdate { copy(kimgInfo = KPModel.KImgInfo("", false)) }
            throw IOException(msg)
        }

        val infoRes = if (useRoot) {
            val shell = requireRootShell()
            runRoot(
                shell,
                "cd ${ShellUtils.escapedString(patchDir.absolutePath)}",
                "./kptools -l -i kernel"
            )
        } else {
            runLocal(kptools, "-l", "-i", File(patchDir, "kernel").absolutePath)
        }

        if (!infoRes.success) {
            val msg = infoRes.stderr.joinToString("\n").ifBlank { "Failed to inspect kernel image" }
            onError(msg)
            onStateUpdate { copy(kimgInfo = KPModel.KImgInfo("", false)) }
            throw IOException(msg)
        }

        val ini = SimpleIni.parse(infoRes.stdout.joinToString("\n"))
        val kernel = ini["kernel"]
        if (kernel == null) {
            val msg = "Invalid boot image: missing kernel section"
            onError(msg)
            onStateUpdate { copy(kimgInfo = KPModel.KImgInfo("", false)) }
            throw IOException(msg)
        }

        val isPatched = kernel["patched"].toBoolean()
        var validSuperKey = currentSuperKey
        val existedExtras = mutableListOf<KPModel.IExtraInfo>()

        if (isPatched) {
            val extractedKey = ini["kpimg"]?.get("superkey").orEmpty()
            if (validSuperKey.isEmpty() && checkSuperKeyValidation(extractedKey)) {
                validSuperKey = extractedKey
            }

            val kpmNum = kernel["extra_num"]?.toIntOrNull()
                ?: ini["extras"]?.get("num")?.toIntOrNull()
                ?: 0
            for (i in 0 until kpmNum) {
                val extra = ini["extra $i"] ?: break
                val typeStr = extra["type"]?.uppercase() ?: continue
                val type = runCatching { KPModel.ExtraType.valueOf(typeStr) }
                    .getOrDefault(KPModel.ExtraType.NONE)
                val event = extra["event"].orEmpty().ifEmpty {
                    KPModel.TriggerEvent.PRE_KERNEL_INIT.event
                }
                if (type == KPModel.ExtraType.KPM) {
                    existedExtras.add(
                        KPModel.KPMInfo(
                            type = type,
                            name = extra["name"].orEmpty(),
                            event = event,
                            args = extra["args"].orEmpty(),
                            version = extra["version"].orEmpty(),
                            license = extra["license"].orEmpty(),
                            author = extra["author"].orEmpty(),
                            description = extra["description"].orEmpty(),
                        )
                    )
                }
            }
        }

        onStateUpdate {
            copy(
                kimgInfo = KPModel.KImgInfo(kernel["banner"].orEmpty(), isPatched),
                superkey = validSuperKey,
                existedExtras = existedExtras,
            )
        }
    }

    suspend fun embedKPM(uri: Uri) = withContext(Dispatchers.IO) {
        val rand = (1..4).map { ('a'..'z').random() }.joinToString("")
        val kpmFileName = "$rand.kpm"
        val kpmFile = File(patchDir, kpmFileName)

        val input = apApp.contentResolver.openInputStream(uri)
            ?: throw IOException("Failed to open KPM file")
        input.buffered().use { src ->
            kpmFile.outputStream().buffered().use { dst ->
                src.copyTo(dst)
            }
        }

        val res = runLocal(File(patchDir, "kptools").absolutePath, "-l", "-M", kpmFile.absolutePath)
        if (!res.success) {
            kpmFile.delete()
            onError("Invalid KPM module")
            return@withContext
        }

        val ini = SimpleIni.parse(res.stdout.joinToString("\n"))
        val kpm = ini["kpm"]
        if (kpm == null) {
            kpmFile.delete()
            onError("Invalid KPM metadata")
            return@withContext
        }

        val info = KPModel.KPMInfo(
            type = KPModel.ExtraType.KPM,
            name = kpm["name"].orEmpty(),
            event = KPModel.TriggerEvent.PRE_KERNEL_INIT.event,
            args = "",
            version = kpm["version"].orEmpty(),
            license = kpm["license"].orEmpty(),
            author = kpm["author"].orEmpty(),
            description = kpm["description"].orEmpty(),
        )
        onStateUpdate {
            copy(
                newExtras = newExtras + info,
                newExtrasFileName = newExtrasFileName + kpmFileName,
            )
        }
    }

    suspend fun doPatch(state: PatchUiState, mode: PatchMode) = withContext(Dispatchers.IO) {
        if (!kpimgFile.exists() || state.kpimgInfo.version.isEmpty()) {
            onError("Please select a valid kpimg file first.")
            return@withContext
        }
        if (state.kimgInfo.banner.isEmpty()) {
            onError("No valid kernel image detected to patch.")
            return@withContext
        }
        if (!checkSuperKeyValidation(state.superkey)) {
            onError("Invalid SuperKey. Must be 8-63 characters with letters and digits.")
            return@withContext
        }

        val flashToDevice = mode == PatchMode.PATCH_AND_INSTALL || mode == PatchMode.INSTALL_TO_NEXT_SLOT
        val bootTarget = if (flashToDevice) state.bootDev else srcBoot.absolutePath

        val args = mutableListOf(
            "./busybox", "sh", "boot_patch.sh",
            state.superkey,
            bootTarget,
            if (flashToDevice) "true" else "false",
        )

        for (i in state.newExtrasFileName.indices) {
            args.addAll(listOf("-M", state.newExtrasFileName[i]))
            val extra = state.newExtras[i]
            if (extra.args.isNotEmpty()) args.addAll(listOf("-A", extra.args))
            if (extra.event.isNotEmpty()) args.addAll(listOf("-V", extra.event))
            args.addAll(listOf("-T", extra.type.desc))
        }

        for (extra in state.existedExtras) {
            args.addAll(listOf("-E", extra.name))
            if (extra.args.isNotEmpty()) args.addAll(listOf("-A", extra.args))
            if (extra.event.isNotEmpty()) args.addAll(listOf("-V", extra.event))
            args.addAll(listOf("-T", extra.type.desc))
        }

        onLog("****************************")
        val success: Boolean

        if (flashToDevice) {
            val shell = requireRootShell()
            val logCallback = object : CallbackList<String>(null) {
                override fun onAddElement(e: String) {
                    onLog(e)
                }
            }
            val cmdLine = args.joinToString(" ") { ShellUtils.escapedString(it) }
            val result = shell.newJob().add(
                "export ASH_STANDALONE=1",
                "cd ${ShellUtils.escapedString(patchDir.absolutePath)}",
                cmdLine
            ).to(logCallback, logCallback).exec()
            success = result.isSuccess
        } else {
            val localArgs = listOf(File(patchDir, "busybox").absolutePath) + args.drop(1)
            val pb = ProcessBuilder(localArgs).apply {
                directory(patchDir)
                environment()["ASH_STANDALONE"] = "1"
                redirectErrorStream(true)
            }
            val proc = pb.start()
            try {
                proc.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach(onLog)
                }
                success = proc.waitFor() == 0
            } finally {
                if (proc.isAlive) proc.destroy()
            }
        }

        if (!success) {
            onError("Patch failed.")
            onLog("****************************")
            return@withContext
        }

        if (mode == PatchMode.PATCH_AND_INSTALL) {
            onLog("- Reboot to finish the installation.")
            onStateUpdate { copy(needReboot = true) }
            APApplication.markNeedReboot()
        } else if (mode == PatchMode.INSTALL_TO_NEXT_SLOT) {
            val shell = requireRootShell()
            val logCallback = object : CallbackList<String>(null) {
                override fun onAddElement(e: String) {
                    onLog(e)
                }
            }
            val cd = "cd ${ShellUtils.escapedString(patchDir.absolutePath)}"
            onLog("- Switching active boot slot...")
            val halRes = shell.newJob().add(cd, "chmod 0755 ./bootctl", "./bootctl hal-info")
                .to(logCallback, logCallback).exec()
            if (halRes.isSuccess) {
                val currOut = runRoot(shell, cd, "./bootctl get-current-slot").stdout.joinToString("")
                val targetSlot = if (currOut.contains("0")) 1 else 0
                val sw = shell.newJob().add(cd, "./bootctl set-active-boot-slot $targetSlot")
                    .to(logCallback, logCallback).exec()
                if (sw.isSuccess) {
                    onLog("- Switched active slot to $targetSlot")
                } else {
                    onLog("[X] Failed to switch slot automatically")
                }
            } else {
                onLog("[X] Boot HAL unavailable; switch slot manually if needed")
            }
            onLog("- Reboot to finish the installation.")
            onStateUpdate { copy(needReboot = true) }
            APApplication.markNeedReboot()
        } else {
            val newBootFile = File(patchDir, "new-boot.img")
            val kpVer = Version.formatKpVersionHex(state.kpimgInfo.version)
            val apVer = Version.getManagerVersion().second
            val rand = (1..4).map { ('a'..'z').random() }.joinToString("")
            val outFilename = "apatch_patched_${apVer}_${kpVer}_${rand}.img"

            val savedPath = savePatchedBootToDownloads(apApp, newBootFile, outFilename)
            if (savedPath != null) {
                onLog("- Output file written to:")
                onLog("  $savedPath")
                onStateUpdate { copy(outputPath = savedPath) }
            } else {
                onError("Failed to save patched boot.img to Downloads")
            }
        }
        onLog("****************************")
    }
}
