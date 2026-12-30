package com.ninesisters.noise

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.util.Log

class CountdownReceiver : BroadcastReceiver() {
    companion object {
        private const val TAG = "NoiseCountdown"
        const val ACTION_COUNTDOWN_EXPIRED = "com.ninesisters.noise.ACTION_COUNTDOWN_EXPIRED"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        Log.i(TAG, "CountdownReceiver fired! isPlaying=${NoiseAudioService.isPlaying}")

        val pm = context.getSystemService(PowerManager::class.java)
        val wakeLock = pm.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "noise:CountdownReceiverWakeLock",
        )
        wakeLock.acquire(15_000L)

        try {
            if (!NoiseAudioService.isPlaying) {
                // Service isn't actively playing in this process; ensure persisted flags are cleared
                // so a delayed OS restart can never resume playback past the deadline.
                AlarmStore.clearCountdown(context)
                AlarmStore.setWasPlaying(context, false)
                return
            }

            // Service is already running in foreground; send fade-out stop safely.
            val serviceIntent = Intent(context, NoiseAudioService::class.java).apply {
                action = NoiseAudioService.ACTION_COUNTDOWN_FADE_STOP
            }
            context.startService(serviceIntent)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to deliver countdown stop to NoiseAudioService", t)
        } finally {
            if (wakeLock.isHeld) {
                wakeLock.release()
            }
        }
    }
}
