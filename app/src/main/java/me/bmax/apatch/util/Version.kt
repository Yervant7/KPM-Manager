package me.bmax.apatch.util

import androidx.core.content.pm.PackageInfoCompat
import me.bmax.apatch.BuildConfig
import me.bmax.apatch.apApp

object Version {

    fun uInt2String(ver: UInt): String {
        return "%d.%d.%d".format(
            ver.and(0xff0000u).shr(16).toInt(),
            ver.and(0x00ff00u).shr(8).toInt(),
            ver.and(0x0000ffu).toInt()
        )
    }

    fun formatKpVersionHex(raw: String): String {
        val trimmed = raw.trim()
        val hex = if (trimmed.startsWith("0x", ignoreCase = true)) trimmed.substring(2) else trimmed
        val parsed = hex.toUIntOrNull(16) ?: return trimmed
        return uInt2String(parsed)
    }

    fun buildKPVString(): String = BuildConfig.buildKPV

    fun getManagerVersion(): Pair<String, Long> {
        val packageInfo = apApp.packageManager.getPackageInfo(apApp.packageName, 0)
        val versionCode = PackageInfoCompat.getLongVersionCode(packageInfo)
        return Pair(packageInfo.versionName ?: "unknown", versionCode)
    }
}
