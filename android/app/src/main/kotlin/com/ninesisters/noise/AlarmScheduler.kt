package com.ninesisters.noise

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import java.util.Calendar
import java.util.Date

object AlarmScheduler {
    private const val TAG = "NoiseAlarm"
    private const val REQUEST_CODE_FIRE = 2001
    private const val REQUEST_CODE_SHOW = 2002
    private const val REQUEST_CODE_COUNTDOWN = 2003

    fun canScheduleExact(context: Context): Boolean {
        val am = context.getSystemService(AlarmManager::class.java)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun scheduleDailyTime(context: Context, hour: Int, minute: Int): Long? {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (!after(now)) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        return scheduleAt(context, target.timeInMillis, hour, minute, isTest = false)
    }

    fun scheduleTestInSeconds(context: Context, delaySeconds: Int): Long? {
        val triggerMs = System.currentTimeMillis() + delaySeconds * 1000L
        val cal = Calendar.getInstance().apply { timeInMillis = triggerMs }
        return scheduleAt(
            context,
            triggerMs,
            cal.get(Calendar.HOUR_OF_DAY),
            cal.get(Calendar.MINUTE),
            isTest = true,
        )
    }

    fun scheduleAt(
        context: Context,
        triggerAtMs: Long,
        hour: Int,
        minute: Int,
        isTest: Boolean = false,
    ): Long? {
        if (!canScheduleExact(context)) {
            Log.w(TAG, "Cannot schedule exact alarm: SCHEDULE_EXACT_ALARM not granted")
            return null
        }

        val am = context.getSystemService(AlarmManager::class.java)
        val firePendingIntent = buildFirePendingIntent(context)
        val showPendingIntent = buildShowPendingIntent(context)

        am.cancel(firePendingIntent)

        return try {
            val info = AlarmManager.AlarmClockInfo(triggerAtMs, showPendingIntent)
            am.setAlarmClock(info, firePendingIntent)

            AlarmStore.saveAlarm(
                context = context,
                enabled = true,
                triggerAtMs = triggerAtMs,
                hour = hour,
                minute = minute,
                isTest = isTest,
            )
            Log.i(TAG, "Scheduled setAlarmClock via SCHEDULE_EXACT_ALARM for ${Date(triggerAtMs)} (isTest=$isTest)")
            NoiseAudioService.onStateChanged?.invoke()
            triggerAtMs
        } catch (se: SecurityException) {
            Log.e(TAG, "SecurityException scheduling exact alarm", se)
            null
        }
    }

    fun cancel(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java)
        am.cancel(buildFirePendingIntent(context))
        AlarmStore.clearAlarm(context)
        Log.i(TAG, "Cancelled alarm")
        NoiseAudioService.onStateChanged?.invoke()
    }

    fun scheduleCountdownStop(context: Context, fadeStartMs: Long) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = buildCountdownPendingIntent(context)
        am.cancel(pi)

        val triggerMs = fadeStartMs.coerceAtLeast(System.currentTimeMillis() + 250L)
        try {
            if (canScheduleExact(context)) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
            }
            Log.i(TAG, "Scheduled OS countdown stop backup for ${Date(triggerMs)}")
        } catch (t: Throwable) {
            Log.w(TAG, "Could not schedule exact countdown alarm, falling back: ${t.message}")
            try {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
            } catch (_: Throwable) {
            }
        }
    }

    fun cancelCountdownStop(context: Context) {
        try {
            val am = context.getSystemService(AlarmManager::class.java)
            am.cancel(buildCountdownPendingIntent(context))
        } catch (_: Throwable) {
        }
    }

    fun rescheduleIfSaved(context: Context) {
        if (AlarmStore.isAlarmEnabled(context)) {
            val triggerMs = AlarmStore.getAlarmTriggerMs(context)
            val hour = AlarmStore.getAlarmHour(context)
            val minute = AlarmStore.getAlarmMinute(context)
            val isTest = AlarmStore.isTestAlarm(context)
            if (triggerMs > System.currentTimeMillis()) {
                scheduleAt(context, triggerMs, hour, minute, isTest)
            } else {
                AlarmStore.clearAlarm(context)
            }
        }
    }

    private fun buildFirePendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_ALARM_FIRED
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_FIRE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun buildShowPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            context,
            REQUEST_CODE_SHOW,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun buildCountdownPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, CountdownReceiver::class.java).apply {
            action = CountdownReceiver.ACTION_COUNTDOWN_EXPIRED
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_COUNTDOWN,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
