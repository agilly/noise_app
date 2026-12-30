package com.ninesisters.noise

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.util.Log

class AlarmReceiver : BroadcastReceiver() {
    companion object {
        private const val TAG = "NoiseAlarm"
        const val ACTION_ALARM_FIRED = "com.ninesisters.noise.ACTION_ALARM_FIRED"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        Log.i(TAG, "AlarmReceiver triggered! Starting delayed-start noise playback...")

        val pm = context.getSystemService(PowerManager::class.java)
        val wakeLock = pm.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "noise:AlarmReceiverWakeLock",
        )
        wakeLock.acquire(15_000L)

        try {
            AlarmStore.clearAlarm(context)
            AlarmStore.recordAlarmFired(context)
            NoiseAudioService.startFromAlarm(context)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to start NoiseAudioService from alarm", t)
        } finally {
            if (wakeLock.isHeld) {
                wakeLock.release()
            }
        }
    }
}
