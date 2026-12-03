package com.premraj.safeshake.core

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager

object BatteryPolicy {
    fun percent(level: Int, scale: Int): Int? = if (level < 0 || scale <= 0 || level > scale) null else (level.toLong() * 100 / scale).toInt()
    fun low(percent: Int?, charging: Boolean): Boolean = percent != null && percent <= 15 && !charging
}
data class BatteryStatus(val percent: Int?, val charging: Boolean, val saver: Boolean) {
    companion object {
        fun read(context: Context): BatteryStatus {
            val state = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val charging = state?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)?.let { it != 0 } ?: false
            return BatteryStatus(BatteryPolicy.percent(state?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1,
                state?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1), charging,
                context.getSystemService(PowerManager::class.java).isPowerSaveMode)
        }
    }
}
