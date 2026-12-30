package com.ninesisters.noise

import android.Manifest
import android.app.NotificationManager
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.EventChannel
import io.flutter.plugin.common.MethodChannel

class MainActivity : FlutterActivity() {
    companion object {
        private const val METHOD_CHANNEL = "com.ninesisters.noise/engine"
        private const val EVENT_CHANNEL = "com.ninesisters.noise/state"
        private const val REQ_POST_NOTIFICATIONS = 4001
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var eventSink: EventChannel.EventSink? = null

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)

        NoiseAudioService.onStateChanged = {
            pushStateToFlutter()
        }

        EventChannel(flutterEngine.dartExecutor.binaryMessenger, EVENT_CHANNEL).setStreamHandler(
            object : EventChannel.StreamHandler {
                override fun onListen(arguments: Any?, events: EventChannel.EventSink?) {
                    eventSink = events
                    pushStateToFlutter()
                }

                override fun onCancel(arguments: Any?) {
                    eventSink = null
                }
            },
        )

        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, METHOD_CHANNEL)
            .setMethodCallHandler { call, result ->
                when (call.method) {
                    "getState" -> result.success(buildStateMap())
                    "togglePlay" -> {
                        if (NoiseAudioService.isPlaying) {
                            NoiseAudioService.stop(this)
                        } else {
                            NoiseAudioService.start(this)
                        }
                        result.success(buildStateMap())
                    }
                    "setPreview" -> {
                        val delta = call.argument<Boolean>("delta") ?: false
                        val theta = call.argument<Boolean>("theta") ?: false
                        NoiseAudioService.setPreview(this, delta, theta)
                        result.success(buildStateMap())
                    }
                    "startPlay" -> {
                        NoiseAudioService.start(this)
                        result.success(buildStateMap())
                    }
                    "stopPlay" -> {
                        NoiseAudioService.stop(this)
                        result.success(buildStateMap())
                    }
                    "setMix" -> {
                        val mix = (call.argument<Double>("mix") ?: 0.0).toFloat()
                        NoiseAudioService.updateMix(this, mix)
                        result.success(buildStateMap())
                    }
                    "setNoiseLevel" -> {
                        val level = (call.argument<Double>("level") ?: 1.0).toFloat()
                        NoiseAudioService.updateNoiseLevel(this, level)
                        result.success(buildStateMap())
                    }
                    "setBinaural34" -> {
                        val level = (call.argument<Double>("level") ?: 0.0).toFloat()
                        NoiseAudioService.updateBinaural34(this, level)
                        result.success(buildStateMap())
                    }
                    "setBinaural54" -> {
                        val level = (call.argument<Double>("level") ?: 0.0).toFloat()
                        NoiseAudioService.updateBinaural54(this, level)
                        result.success(buildStateMap())
                    }
                    "setCarrier34" -> {
                        val hz = (call.argument<Double>("hz") ?: 147.0).toFloat()
                        NoiseAudioService.updateCarrier34(this, hz)
                        result.success(buildStateMap())
                    }
                    "setCarrier54" -> {
                        val hz = (call.argument<Double>("hz") ?: 104.0).toFloat()
                        NoiseAudioService.updateCarrier54(this, hz)
                        result.success(buildStateMap())
                    }
                    "setVolume" -> {
                        val volume = (call.argument<Double>("volume") ?: 0.75).toFloat()
                        NoiseAudioService.updateVolume(this, volume)
                        result.success(buildStateMap())
                    }
                    "setFadeIn" -> {
                        val seconds = call.argument<Int>("seconds") ?: 8
                        NoiseAudioService.updateFadeInSec(this, seconds)
                        result.success(buildStateMap())
                    }
                    "setFadeOut" -> {
                        val seconds = call.argument<Int>("seconds") ?: 8
                        NoiseAudioService.updateFadeOutSec(this, seconds)
                        result.success(buildStateMap())
                    }
                    "setCountdown" -> {
                        val seconds = call.argument<Int>("seconds") ?: 0
                        NoiseAudioService.setCountdown(this, seconds * 1000L)
                        result.success(buildStateMap())
                    }
                    "setAlarm" -> {
                        val hour = call.argument<Int>("hour") ?: 7
                        val minute = call.argument<Int>("minute") ?: 0
                        val triggerMs = AlarmScheduler.scheduleDailyTime(this, hour, minute)
                        if (triggerMs == null) {
                            result.error(
                                "EXACT_ALARM_PERMISSION_REQUIRED",
                                "Allow Alarms & reminders permission first.",
                                null,
                            )
                        } else {
                            result.success(
                                buildStateMap().toMutableMap().apply {
                                    put("scheduledTriggerMs", triggerMs)
                                },
                            )
                        }
                    }
                    "scheduleTestAlarm" -> {
                        val delaySeconds = call.argument<Int>("delaySeconds") ?: 15
                        val triggerMs = AlarmScheduler.scheduleTestInSeconds(this, delaySeconds)
                        if (triggerMs == null) {
                            result.error(
                                "EXACT_ALARM_PERMISSION_REQUIRED",
                                "Allow Alarms & reminders permission first.",
                                null,
                            )
                        } else {
                            result.success(
                                buildStateMap().toMutableMap().apply {
                                    put("scheduledTriggerMs", triggerMs)
                                },
                            )
                        }
                    }
                    "cancelAlarm" -> {
                        AlarmScheduler.cancel(this)
                        result.success(buildStateMap())
                    }
                    "requestAddQuickSettingsTile" -> {
                        requestAddQuickSettingsTile(result)
                    }
                    "requestNotifications" -> {
                        requestNotificationPermission()
                        result.success(true)
                    }
                    "openExactAlarmSettings" -> {
                        openExactAlarmSettings()
                        result.success(true)
                    }
                    "requestIgnoreBatteryOptimizations" -> {
                        requestIgnoreBatteryOptimizations()
                        result.success(true)
                    }
                    else -> result.notImplemented()
                }
            }
    }

    override fun onResume() {
        super.onResume()
        pushStateToFlutter()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_POST_NOTIFICATIONS) {
            pushStateToFlutter()
        }
    }

    private fun pushStateToFlutter() {
        mainHandler.post {
            eventSink?.success(buildStateMap())
        }
    }

    private fun buildStateMap(): Map<String, Any> {
        val nm = getSystemService(NotificationManager::class.java)
        val pm = getSystemService(PowerManager::class.java)

        val notificationsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED && nm.areNotificationsEnabled()
        } else {
            nm.areNotificationsEnabled()
        }

        val exactAlarmGranted = AlarmScheduler.canScheduleExact(this)
        val batteryUnrestricted = pm.isIgnoringBatteryOptimizations(packageName)

        return mapOf(
            "isPlaying" to NoiseAudioService.isPlaying,
            "isFadingOut" to NoiseAudioService.isFadingOut,
            "previewDelta" to NoiseAudioService.previewDelta,
            "previewTheta" to NoiseAudioService.previewTheta,
            "mix" to AlarmStore.getMix(this).toDouble(),
            "noiseLevel" to AlarmStore.getNoiseLevel(this).toDouble(),
            "binaural34" to AlarmStore.getBinaural34(this).toDouble(),
            "binaural54" to AlarmStore.getBinaural54(this).toDouble(),
            "carrier34" to AlarmStore.getCarrier34(this).toDouble(),
            "carrier54" to AlarmStore.getCarrier54(this).toDouble(),
            "volume" to AlarmStore.getVolume(this).toDouble(),
            "fadeInSec" to AlarmStore.getFadeInSec(this),
            "fadeOutSec" to AlarmStore.getFadeOutSec(this),
            "countdownRemainingMs" to NoiseAudioService.getRemainingCountdownMs(this),
            "alarmEnabled" to AlarmStore.isAlarmEnabled(this),
            "alarmTriggerMs" to AlarmStore.getAlarmTriggerMs(this),
            "alarmHour" to AlarmStore.getAlarmHour(this),
            "alarmMinute" to AlarmStore.getAlarmMinute(this),
            "alarmIsTest" to AlarmStore.isTestAlarm(this),
            "lastAlarmFiredMs" to AlarmStore.getLastFiredMs(this),
            "notificationsGranted" to notificationsGranted,
            "exactAlarmGranted" to exactAlarmGranted,
            "batteryUnrestricted" to batteryUnrestricted,
        )
    }

    private fun requestAddQuickSettingsTile(result: MethodChannel.Result) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                val sbm = getSystemService(StatusBarManager::class.java)
                sbm.requestAddTileService(
                    ComponentName(this, NoiseTileService::class.java),
                    "Noise",
                    Icon.createWithResource(this, R.drawable.ic_noise_tile),
                    mainExecutor,
                ) { code ->
                    val status = when (code) {
                        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> "added"
                        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "already_added"
                        else -> "not_added"
                    }
                    result.success(status)
                }
                return
            } catch (_: Throwable) {
            }
        }
        result.success("manual")
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_POST_NOTIFICATIONS)
                return
            }
        }
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        }
        startActivity(intent)
    }

    private fun openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                    data = Uri.parse("package:$packageName")
                }
                startActivity(intent)
                return
            } catch (_: Throwable) {
            }
        }
        openAppDetailsSettings()
    }

    private fun requestIgnoreBatteryOptimizations() {
        // Play-compliant: open Noise's App Info page (tap Battery usage -> Allow background activity)
        openAppDetailsSettings()
    }

    private fun openAppDetailsSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:$packageName")
        }
        startActivity(intent)
    }
}
