package me.bmax.apatch.util

import android.os.Build
import android.system.Os
import android.util.Log
import com.topjohnwu.superuser.Shell

private const val TAG = "DeviceInfoUtils"

enum class RebootMode(val command: String) {
    NORMAL("reboot"),
    RECOVERY("reboot recovery"),
    BOOTLOADER("reboot bootloader"),
    DOWNLOAD("reboot download"),
    EDL("reboot edl"),
}

private fun getBooleanSystemProperty(key: String): Boolean {
    return try {
        val c = Class.forName("android.os.SystemProperties")
        val get = c.getMethod("getBoolean", String::class.java, Boolean::class.javaPrimitiveType)
        get.invoke(c, key, false) as Boolean
    } catch (e: Exception) {
        Log.w(TAG, "Failed to get system property $key", e)
        false
    }
}

fun isABDevice(): Boolean = getBooleanSystemProperty("ro.build.ab_update")

fun getKernelVersion(): String {
    val uname = Os.uname()
    return "${uname.release} ${uname.version}".trim()
}

fun getSystemVersion(): String {
    val preview = if (Build.VERSION.PREVIEW_SDK_INT != 0) " Preview" else ""
    return "${Build.VERSION.RELEASE}$preview (API ${Build.VERSION.SDK_INT})"
}

fun getDeviceInfo(): String {
    var manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
    if (!Build.BRAND.equals(Build.MANUFACTURER, ignoreCase = true)) {
        manufacturer += " " + Build.BRAND.replaceFirstChar { it.uppercase() }
    }
    return "$manufacturer ${Build.MODEL}".trim()
}

fun getAbiInfo(): String = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"

fun rebootDevice(mode: RebootMode = RebootMode.NORMAL) {
    Shell.cmd(mode.command).submit()
}
