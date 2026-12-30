package com.ninesisters.noise

import android.content.Context

object AlarmStore {
    private const val PREFS_NAME = "noise_prefs"
    private const val KEY_MIX = "noise_mix"
    private const val KEY_NOISE_LEVEL = "noise_level"
    private const val KEY_BINAURAL_34 = "binaural_34_level"
    private const val KEY_BINAURAL_54 = "binaural_54_level"
    private const val KEY_CARRIER_34 = "carrier_34_hz"
    private const val KEY_CARRIER_54 = "carrier_54_hz"
    private const val KEY_VOLUME = "noise_volume"
    private const val KEY_FADE_IN_SEC = "fade_in_sec"
    private const val KEY_FADE_OUT_SEC = "fade_out_sec"
    private const val KEY_COUNTDOWN_END_MS = "countdown_end_ms"
    private const val KEY_WAS_PLAYING = "was_playing"
    private const val KEY_ALARM_ENABLED = "alarm_enabled"
    private const val KEY_ALARM_TRIGGER_MS = "alarm_trigger_ms"
    private const val KEY_ALARM_HOUR = "alarm_hour"
    private const val KEY_ALARM_MINUTE = "alarm_minute"
    private const val KEY_ALARM_IS_TEST = "alarm_is_test"
    private const val KEY_LAST_FIRED_MS = "alarm_last_fired_ms"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // 0.0f = 100% Brown, 1.0f = 100% Green
    fun getMix(context: Context): Float = prefs(context).getFloat(KEY_MIX, 0.0f).coerceIn(0f, 1f)

    fun setMix(context: Context, mix: Float) {
        prefs(context).edit().putFloat(KEY_MIX, mix.coerceIn(0f, 1f)).apply()
    }

    fun getNoiseLevel(context: Context): Float =
        prefs(context).getFloat(KEY_NOISE_LEVEL, 1.0f).coerceIn(0f, 1f)

    fun setNoiseLevel(context: Context, level: Float) {
        prefs(context).edit().putFloat(KEY_NOISE_LEVEL, level.coerceIn(0f, 1f)).apply()
    }

    fun getBinaural34(context: Context): Float =
        prefs(context).getFloat(KEY_BINAURAL_34, 0.0f).coerceIn(0f, 1f)

    fun setBinaural34(context: Context, level: Float) {
        prefs(context).edit().putFloat(KEY_BINAURAL_34, level.coerceIn(0f, 1f)).apply()
    }

    fun getBinaural54(context: Context): Float =
        prefs(context).getFloat(KEY_BINAURAL_54, 0.0f).coerceIn(0f, 1f)

    fun setBinaural54(context: Context, level: Float) {
        prefs(context).edit().putFloat(KEY_BINAURAL_54, level.coerceIn(0f, 1f)).apply()
    }

    fun getCarrier34(context: Context): Float =
        prefs(context).getFloat(KEY_CARRIER_34, 147.0f).coerceIn(50f, 300f)

    fun setCarrier34(context: Context, hz: Float) {
        prefs(context).edit().putFloat(KEY_CARRIER_34, hz.coerceIn(50f, 300f)).apply()
    }

    fun getCarrier54(context: Context): Float =
        prefs(context).getFloat(KEY_CARRIER_54, 104.0f).coerceIn(50f, 300f)

    fun setCarrier54(context: Context, hz: Float) {
        prefs(context).edit().putFloat(KEY_CARRIER_54, hz.coerceIn(50f, 300f)).apply()
    }

    fun getVolume(context: Context): Float = prefs(context).getFloat(KEY_VOLUME, 0.75f).coerceIn(0f, 1f)

    fun setVolume(context: Context, volume: Float) {
        prefs(context).edit().putFloat(KEY_VOLUME, volume.coerceIn(0f, 1f)).apply()
    }

    fun getFadeInSec(context: Context): Int = prefs(context).getInt(KEY_FADE_IN_SEC, 8).coerceIn(0, 30)

    fun setFadeInSec(context: Context, seconds: Int) {
        prefs(context).edit().putInt(KEY_FADE_IN_SEC, seconds.coerceIn(0, 30)).apply()
    }

    fun getFadeOutSec(context: Context): Int = prefs(context).getInt(KEY_FADE_OUT_SEC, 8).coerceIn(0, 30)

    fun setFadeOutSec(context: Context, seconds: Int) {
        prefs(context).edit().putInt(KEY_FADE_OUT_SEC, seconds.coerceIn(0, 30)).apply()
    }

    fun getCountdownEndMs(context: Context): Long =
        prefs(context).getLong(KEY_COUNTDOWN_END_MS, 0L)

    fun setCountdownEndMs(context: Context, endMs: Long) {
        prefs(context).edit().putLong(KEY_COUNTDOWN_END_MS, endMs.coerceAtLeast(0L)).commit()
    }

    fun clearCountdown(context: Context) {
        prefs(context).edit().putLong(KEY_COUNTDOWN_END_MS, 0L).commit()
    }

    fun getWasPlaying(context: Context): Boolean =
        prefs(context).getBoolean(KEY_WAS_PLAYING, false)

    fun setWasPlaying(context: Context, playing: Boolean) {
        prefs(context).edit().putBoolean(KEY_WAS_PLAYING, playing).commit()
    }

    fun saveAlarm(
        context: Context,
        enabled: Boolean,
        triggerAtMs: Long,
        hour: Int,
        minute: Int,
        isTest: Boolean = false,
    ) {
        prefs(context).edit()
            .putBoolean(KEY_ALARM_ENABLED, enabled)
            .putLong(KEY_ALARM_TRIGGER_MS, triggerAtMs)
            .putInt(KEY_ALARM_HOUR, hour)
            .putInt(KEY_ALARM_MINUTE, minute)
            .putBoolean(KEY_ALARM_IS_TEST, isTest)
            .apply()
    }

    fun clearAlarm(context: Context) {
        prefs(context).edit()
            .putBoolean(KEY_ALARM_ENABLED, false)
            .putLong(KEY_ALARM_TRIGGER_MS, 0L)
            .putBoolean(KEY_ALARM_IS_TEST, false)
            .apply()
    }

    fun isAlarmEnabled(context: Context): Boolean {
        val p = prefs(context)
        if (!p.getBoolean(KEY_ALARM_ENABLED, false)) return false
        val triggerMs = p.getLong(KEY_ALARM_TRIGGER_MS, 0L)
        return triggerMs > System.currentTimeMillis()
    }

    fun getAlarmTriggerMs(context: Context): Long = prefs(context).getLong(KEY_ALARM_TRIGGER_MS, 0L)
    fun getAlarmHour(context: Context): Int = prefs(context).getInt(KEY_ALARM_HOUR, 7)
    fun getAlarmMinute(context: Context): Int = prefs(context).getInt(KEY_ALARM_MINUTE, 0)
    fun isTestAlarm(context: Context): Boolean = prefs(context).getBoolean(KEY_ALARM_IS_TEST, false)

    fun recordAlarmFired(context: Context) {
        prefs(context).edit()
            .putLong(KEY_LAST_FIRED_MS, System.currentTimeMillis())
            .apply()
    }

    fun getLastFiredMs(context: Context): Long = prefs(context).getLong(KEY_LAST_FIRED_MS, 0L)
}
