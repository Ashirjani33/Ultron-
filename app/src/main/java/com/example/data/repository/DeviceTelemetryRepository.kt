package com.example.data.repository

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import com.example.data.model.DeviceTelemetry
import java.net.Inet4Address
import java.util.Locale

class DeviceTelemetryRepository(private val context: Context) {
    private val appContext = context.applicationContext

    fun snapshot(): DeviceTelemetry {
        val batteryIntent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 100
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 280) ?: 280
        val tempC = tempTenths / 10f

        val activityManager = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memInfo)
        val totalRamMb = memInfo.totalMem / (1024L * 1024L)
        val availRamMb = memInfo.availMem / (1024L * 1024L)
        val usedRamMb = (totalRamMb - availRamMb).coerceAtLeast(0L)

        val stat = StatFs(Environment.getDataDirectory().path)
        val totalStorageGb = (stat.totalBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)).toFloat()
        val freeStorageGb = (stat.availableBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)).toFloat()

        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = cm?.activeNetwork
        val caps = cm?.getNetworkCapabilities(activeNetwork)
        val linkProps = cm?.getLinkProperties(activeNetwork)

        val networkType = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi Uplink"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular Data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Connected"
        }

        val ipAddress = linkProps?.linkAddresses
            ?.map { it.address }
            ?.firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
            ?.hostAddress ?: "127.0.0.1"

        val linkSpeed = caps?.linkDownstreamBandwidthKbps?.div(1000) ?: 0

        val uptimeSec = SystemClock.elapsedRealtime() / 1000L
        val hrs = uptimeSec / 3600L
        val mins = (uptimeSec % 3600L) / 60L
        val secs = uptimeSec % 60L
        val uptimeStr = String.format(Locale.US, "%02d:%02d:%02d", hrs, mins, secs)

        return DeviceTelemetry(
            batteryPercent = pct,
            isCharging = isCharging,
            batteryTempC = tempC,
            ramUsedMb = usedRamMb,
            ramTotalMb = totalRamMb,
            storageFreeGb = freeStorageGb,
            storageTotalGb = totalStorageGb,
            networkType = networkType,
            ipAddress = ipAddress,
            linkSpeedMbps = linkSpeed,
            uptimeFormatted = uptimeStr
        )
    }
}
