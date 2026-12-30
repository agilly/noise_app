package com.ninesisters.noise

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        Log.i("NoiseAlarm", "BootReceiver received ${intent?.action}; checking saved alarm")
        AlarmScheduler.rescheduleIfSaved(context)
    }
}
