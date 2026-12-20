package com.opensab.app.source.ai

import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import android.os.StatFs
import com.opensab.domain.ai.DeviceAiHardware

/** Reads the local phone's RAM, 64-bit ARM ABI, free storage, and metered network status. */
fun interface DeviceAiHardwareReader {
    fun read(): DeviceAiHardware
}

class AndroidDeviceAiHardwareReader(
    private val context: Context,
) : DeviceAiHardwareReader {

    override fun read(): DeviceAiHardware {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        val totalRam = if (am != null) {
            am.getMemoryInfo(memInfo)
            memInfo.totalMem
        } else {
            0L
        }

        val freeStorage = try {
            StatFs(context.filesDir.absolutePath).availableBytes
        } catch (_: Exception) {
            0L
        }

        val isArm64 = Build.SUPPORTED_64_BIT_ABIS.any { it.equals("arm64-v8a", ignoreCase = true) }

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val isMetered = try {
            cm?.isActiveNetworkMetered ?: false
        } catch (_: Exception) {
            false
        }

        return DeviceAiHardware(
            totalRamBytes = totalRam,
            availableStorageBytes = freeStorage,
            isArm64 = isArm64,
            isMeteredNetwork = isMetered,
        )
    }
}
