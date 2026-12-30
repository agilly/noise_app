package com.ninesisters.noise

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tanh

class NoiseAudioService : Service() {

    companion object {
        private const val TAG = "NoiseAudioService"
        private const val CHANNEL_ID = "noise_playback_v1"
        private const val NOTIFICATION_ID = 1001

        const val ACTION_START = "com.ninesisters.noise.ACTION_START_NOISE"
        const val ACTION_START_PREVIEW = "com.ninesisters.noise.ACTION_START_PREVIEW"
        const val ACTION_START_FROM_ALARM = "com.ninesisters.noise.ACTION_START_FROM_ALARM"
        const val ACTION_STOP = "com.ninesisters.noise.ACTION_STOP_NOISE"
        const val ACTION_PAUSE_IMMEDIATE = "com.ninesisters.noise.ACTION_PAUSE_NOISE_IMMEDIATE"
        const val ACTION_STOP_IMMEDIATE = "com.ninesisters.noise.ACTION_STOP_NOISE_IMMEDIATE"
        const val ACTION_COUNTDOWN_FADE_STOP = "com.ninesisters.noise.ACTION_COUNTDOWN_FADE_STOP"
        const val ACTION_DISMISS_PLAYER = "com.ninesisters.noise.ACTION_DISMISS_PLAYER"
        const val ACTION_SET_COUNTDOWN = "com.ninesisters.noise.ACTION_SET_COUNTDOWN"
        const val EXTRA_COUNTDOWN_MS = "countdown_ms"

        @Volatile
        var isPlaying: Boolean = false
            private set

        @Volatile
        var isFadingOut: Boolean = false
            private set

        @Volatile
        var previewDelta: Boolean = false
            private set

        @Volatile
        var previewTheta: Boolean = false
            private set

        val isPreviewing: Boolean
            get() = previewDelta || previewTheta

        @Volatile
        var mix: Float = 0.0f

        @Volatile
        var noiseLevel: Float = 1.0f

        @Volatile
        var binaural34: Float = 0.0f

        @Volatile
        var binaural54: Float = 0.0f

        @Volatile
        var carrier34: Float = 147.0f

        @Volatile
        var carrier54: Float = 104.0f

        @Volatile
        var volume: Float = 0.75f

        @Volatile
        var fadeInSec: Int = 8

        @Volatile
        var fadeOutSec: Int = 8

        @Volatile
        var countdownEndMs: Long = 0L
            private set

        @Volatile
        var onStateChanged: (() -> Unit)? = null

        @Volatile
        private var instance: NoiseAudioService? = null

        private fun loadPrefs(context: Context) {
            mix = AlarmStore.getMix(context)
            noiseLevel = AlarmStore.getNoiseLevel(context)
            binaural34 = AlarmStore.getBinaural34(context)
            binaural54 = AlarmStore.getBinaural54(context)
            carrier34 = AlarmStore.getCarrier34(context)
            carrier54 = AlarmStore.getCarrier54(context)
            volume = AlarmStore.getVolume(context)
            fadeInSec = AlarmStore.getFadeInSec(context)
            fadeOutSec = AlarmStore.getFadeOutSec(context)
            countdownEndMs = AlarmStore.getCountdownEndMs(context)
        }

        fun start(context: Context) {
            previewDelta = false
            previewTheta = false
            loadPrefs(context)
            val intent = Intent(context, NoiseAudioService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun setPreview(context: Context, delta: Boolean, theta: Boolean) {
            loadPrefs(context)
            previewDelta = delta
            previewTheta = theta
            if (delta || theta) {
                val intent = Intent(context, NoiseAudioService::class.java).apply {
                    action = ACTION_START_PREVIEW
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } else {
                val intent = Intent(context, NoiseAudioService::class.java).apply {
                    action = ACTION_PAUSE_IMMEDIATE
                }
                context.startService(intent)
            }
            onStateChanged?.invoke()
        }

        fun startFromAlarm(context: Context) {
            previewDelta = false
            previewTheta = false
            loadPrefs(context)
            val intent = Intent(context, NoiseAudioService::class.java).apply {
                action = ACTION_START_FROM_ALARM
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            previewDelta = false
            previewTheta = false
            countdownEndMs = 0L
            AlarmStore.clearCountdown(context)
            AlarmStore.setWasPlaying(context, false)
            AlarmScheduler.cancelCountdownStop(context)
            val intent = Intent(context, NoiseAudioService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        fun updateMix(context: Context, newMix: Float) {
            mix = newMix.coerceIn(0f, 1f)
            AlarmStore.setMix(context, mix)
            onStateChanged?.invoke()
            instance?.scheduleArtworkRefresh()
            NoiseTileService.requestSync(context)
        }

        fun updateNoiseLevel(context: Context, level: Float) {
            noiseLevel = level.coerceIn(0f, 1f)
            AlarmStore.setNoiseLevel(context, noiseLevel)
            onStateChanged?.invoke()
            instance?.scheduleArtworkRefresh()
            NoiseTileService.requestSync(context)
        }

        fun updateBinaural34(context: Context, level: Float) {
            binaural34 = level.coerceIn(0f, 1f)
            AlarmStore.setBinaural34(context, binaural34)
            onStateChanged?.invoke()
            instance?.scheduleArtworkRefresh()
            NoiseTileService.requestSync(context)
        }

        fun updateBinaural54(context: Context, level: Float) {
            binaural54 = level.coerceIn(0f, 1f)
            AlarmStore.setBinaural54(context, binaural54)
            onStateChanged?.invoke()
            instance?.scheduleArtworkRefresh()
            NoiseTileService.requestSync(context)
        }

        fun updateCarrier34(context: Context, hz: Float) {
            carrier34 = hz.coerceIn(50f, 300f)
            AlarmStore.setCarrier34(context, carrier34)
            onStateChanged?.invoke()
        }

        fun updateCarrier54(context: Context, hz: Float) {
            carrier54 = hz.coerceIn(50f, 300f)
            AlarmStore.setCarrier54(context, carrier54)
            onStateChanged?.invoke()
        }

        fun updateVolume(context: Context, newVolume: Float) {
            volume = newVolume.coerceIn(0f, 1f)
            AlarmStore.setVolume(context, volume)
            onStateChanged?.invoke()
        }

        fun updateFadeInSec(context: Context, seconds: Int) {
            fadeInSec = seconds.coerceIn(0, 30)
            AlarmStore.setFadeInSec(context, fadeInSec)
            onStateChanged?.invoke()
        }

        fun updateFadeOutSec(context: Context, seconds: Int) {
            fadeOutSec = seconds.coerceIn(0, 30)
            AlarmStore.setFadeOutSec(context, fadeOutSec)
            val end = AlarmStore.getCountdownEndMs(context)
            if (end > System.currentTimeMillis()) {
                AlarmScheduler.scheduleCountdownStop(context, end - fadeOutSec * 1000L)
            }
            onStateChanged?.invoke()
        }

        fun setCountdown(context: Context, durationMs: Long) {
            if (durationMs <= 0L) {
                countdownEndMs = 0L
                AlarmStore.clearCountdown(context)
                AlarmScheduler.cancelCountdownStop(context)
                onStateChanged?.invoke()
                return
            }
            loadPrefs(context)
            val endMs = System.currentTimeMillis() + durationMs
            countdownEndMs = endMs
            AlarmStore.setCountdownEndMs(context, endMs)
            val fadeOutMs = fadeOutSec * 1000L
            AlarmScheduler.scheduleCountdownStop(context, endMs - fadeOutMs)
            if (!isPlaying) {
                start(context)
            } else {
                onStateChanged?.invoke()
            }
        }

        fun getRemainingCountdownMs(context: Context? = null): Long {
            val end = if (countdownEndMs > 0L) {
                countdownEndMs
            } else if (context != null && isPlaying) {
                AlarmStore.getCountdownEndMs(context)
            } else {
                0L
            }
            if (end <= 0L) return 0L
            val rem = end - System.currentTimeMillis()
            return if (rem > 0L) rem else 0L
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var audioThread: Thread? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var mediaSession: MediaSession? = null
    private var cachedArtwork: Bitmap? = null
    private var cachedArtworkKey: String = ""

    private val artworkRefreshRunnable = Runnable {
        refreshMediaNotification()
    }

    @Volatile
    private var stopRequested = false

    @Volatile
    private var immediateStartRequested = false

    @Volatile
    private var immediateStopRequested = false

    @Volatile
    private var dismissAfterStop = false

    @Volatile
    private var serviceDestroyed = false

    @Volatile
    private var audioLoopRunning = false

    @Volatile
    private var startedByAlarm = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        ensureMediaSession()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        loadPrefs(this)
        ensureMediaSession()

        // Handle OS process restart (START_STICKY delivers intent == null):
        // Never blindly resume if user was paused OR if a persisted countdown has already expired!
        if (intent == null) {
            val wasPlaying = AlarmStore.getWasPlaying(this)
            val savedEndMs = AlarmStore.getCountdownEndMs(this)
            val now = System.currentTimeMillis()
            if (!wasPlaying || (savedEndMs > 0L && now >= savedEndMs)) {
                Log.i(TAG, "OS restart ignored (wasPlaying=$wasPlaying, savedEndMs=$savedEndMs, now=$now)")
                countdownEndMs = 0L
                AlarmStore.clearCountdown(this)
                AlarmStore.setWasPlaying(this, false)
                AlarmScheduler.cancelCountdownStop(this)
                stopSelf()
                return START_NOT_STICKY
            }
            Log.i(TAG, "Resuming after OS restart with persisted countdownEndMs=$savedEndMs")
            previewDelta = false
            previewTheta = false
            countdownEndMs = savedEndMs
            if (savedEndMs > 0L) {
                AlarmScheduler.scheduleCountdownStop(this, savedEndMs - fadeOutSec * 1000L)
            }
            startPlayback(fromAlarm = false, immediate = false)
            return START_STICKY
        }

        when (intent.action) {
            ACTION_STOP -> {
                previewDelta = false
                previewTheta = false
                dismissAfterStop = false
                requestFadeOutStop(immediate = true)
                return START_NOT_STICKY
            }
            ACTION_PAUSE_IMMEDIATE -> {
                previewDelta = false
                previewTheta = false
                dismissAfterStop = false
                requestFadeOutStop(immediate = true)
                return START_NOT_STICKY
            }
            ACTION_STOP_IMMEDIATE -> {
                previewDelta = false
                previewTheta = false
                dismissAfterStop = true
                requestFadeOutStop(immediate = true)
                return START_NOT_STICKY
            }
            ACTION_COUNTDOWN_FADE_STOP -> {
                Log.i(TAG, "Countdown fade-out stop triggered by OS backup alarm")
                previewDelta = false
                previewTheta = false
                dismissAfterStop = false
                requestFadeOutStop(immediate = false)
                return START_NOT_STICKY
            }
            ACTION_DISMISS_PLAYER -> {
                previewDelta = false
                previewTheta = false
                dismissAfterStop = true
                requestFadeOutStop(immediate = true)
                return START_NOT_STICKY
            }
            ACTION_SET_COUNTDOWN -> {
                val dur = intent.getLongExtra(EXTRA_COUNTDOWN_MS, 0L)
                if (dur > 0L) {
                    val endMs = System.currentTimeMillis() + dur
                    countdownEndMs = endMs
                    AlarmStore.setCountdownEndMs(this, endMs)
                    AlarmScheduler.scheduleCountdownStop(this, endMs - fadeOutSec * 1000L)
                    if (!isPlaying) {
                        previewDelta = false
                        previewTheta = false
                        startPlayback(fromAlarm = false, immediate = false)
                    }
                } else {
                    countdownEndMs = 0L
                    AlarmStore.clearCountdown(this)
                    AlarmScheduler.cancelCountdownStop(this)
                }
                onStateChanged?.invoke()
            }
            ACTION_START_FROM_ALARM -> {
                previewDelta = false
                previewTheta = false
                countdownEndMs = 0L
                AlarmStore.clearCountdown(this)
                AlarmScheduler.cancelCountdownStop(this)
                Log.i(TAG, "Starting noise playback from scheduled alarm (fadeIn=${fadeInSec}s)")
                startPlayback(fromAlarm = true, immediate = false)
            }
            ACTION_START_PREVIEW -> {
                startPlayback(fromAlarm = false, immediate = true)
            }
            else -> {
                previewDelta = false
                previewTheta = false
                startPlayback(fromAlarm = false, immediate = false)
            }
        }
        return START_STICKY
    }

    private fun scheduleArtworkRefresh() {
        mainHandler.removeCallbacks(artworkRefreshRunnable)
        mainHandler.postDelayed(artworkRefreshRunnable, 180L)
    }

    private fun getOrRenderArtwork(): Bitmap {
        val nLvl = if (isPreviewing) 0f else noiseLevel
        val b34 = if (isPreviewing) (if (previewDelta) max(0.35f, binaural34) else 0f) else binaural34
        val b54 = if (isPreviewing) (if (previewTheta) max(0.35f, binaural54) else 0f) else binaural54
        val key = "${(nLvl * 50).toInt()}_${(mix * 50).toInt()}_${(b34 * 50).toInt()}_${(b54 * 50).toInt()}"
        val existing = cachedArtwork
        if (existing != null && !existing.isRecycled && key == cachedArtworkKey) {
            return existing
        }
        val rendered = MixArtworkRenderer.render(
            noiseLevel = nLvl,
            mix = mix,
            binaural34 = b34,
            binaural54 = b54,
            sizePx = 512,
        )
        cachedArtwork = rendered
        cachedArtworkKey = key
        return rendered
    }

    private fun ensureMediaSession() {
        if (mediaSession != null) return
        mediaSession = MediaSession(this, "NoiseMediaSession").apply {
            setCallback(
                object : MediaSession.Callback() {
                    override fun onPlay() {
                        previewDelta = false
                        previewTheta = false
                        dismissAfterStop = false
                        startPlayback(fromAlarm = false, immediate = false)
                    }

                    override fun onPause() {
                        previewDelta = false
                        previewTheta = false
                        dismissAfterStop = false
                        requestFadeOutStop(immediate = true)
                    }

                    override fun onStop() {
                        previewDelta = false
                        previewTheta = false
                        dismissAfterStop = true
                        requestFadeOutStop(immediate = true)
                    }
                },
            )
            isActive = true
        }
    }

    private fun updateMediaSessionState(playing: Boolean) {
        val session = mediaSession ?: return
        val subtitle = buildMixSummary()
        val artwork = getOrRenderArtwork()
        val metadata = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, "Noise")
            .putString(
                MediaMetadata.METADATA_KEY_ARTIST,
                when {
                    isFadingOut -> "Fading out… · $subtitle"
                    startedByAlarm && playing -> "Alarm · $subtitle"
                    else -> subtitle
                },
            )
            .putString(MediaMetadata.METADATA_KEY_ALBUM, "Nine Sisters")
            .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, artwork)
            .putBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON, artwork)
            .build()
        session.setMetadata(metadata)

        val actions = PlaybackState.ACTION_PLAY or
            PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_STOP

        val state = PlaybackState.Builder()
            .setActions(actions)
            .setState(
                if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                PlaybackState.PLAYBACK_POSITION_UNKNOWN,
                if (playing) 1.0f else 0.0f,
            )
            .build()
        session.setPlaybackState(state)
    }

    private fun refreshMediaNotification() {
        if (serviceDestroyed) return
        try {
            updateMediaSessionState(isPlaying)
            val nm = getSystemService(NotificationManager::class.java)
            nm.notify(NOTIFICATION_ID, buildNotification(ongoing = isPlaying || isFadingOut))
        } catch (_: Throwable) {
        }
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        try {
            val pm = getSystemService(PowerManager::class.java)
            wakeLock = pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "noise:NoisePlaybackWakeLock",
            ).apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to acquire playback wake lock: ${t.message}")
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Throwable) {
        }
        wakeLock = null
    }

    private fun startPlayback(fromAlarm: Boolean, immediate: Boolean = false) {
        serviceDestroyed = false
        dismissAfterStop = false
        startedByAlarm = fromAlarm
        acquireWakeLock()
        ensureMediaSession()
        ensureNotificationChannel()

        stopRequested = false
        immediateStartRequested = immediate
        immediateStopRequested = false
        isFadingOut = false
        isPlaying = true
        if (!isPreviewing) {
            AlarmStore.setWasPlaying(this, true)
        }

        updateMediaSessionState(playing = true)
        val notification = buildNotification(ongoing = true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        onStateChanged?.invoke()
        NoiseTileService.requestSync(this)

        if (audioLoopRunning && audioThread?.isAlive == true) {
            return
        }

        audioLoopRunning = true
        audioThread = Thread({ runAudioLoop() }, "NoiseDspThread").apply {
            priority = Thread.MAX_PRIORITY
            start()
        }
    }

    private fun requestFadeOutStop(immediate: Boolean) {
        countdownEndMs = 0L
        AlarmStore.clearCountdown(this)
        AlarmStore.setWasPlaying(this, false)
        AlarmScheduler.cancelCountdownStop(this)
        if (audioThread?.isAlive != true) {
            isPlaying = false
            isFadingOut = false
            releaseWakeLock()
            updateMediaSessionState(playing = false)
            onStateChanged?.invoke()
            NoiseTileService.requestSync(this)
            if (dismissAfterStop) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            } else {
                stopForeground(STOP_FOREGROUND_DETACH)
                refreshMediaNotification()
            }
            return
        }
        stopRequested = true
        immediateStopRequested = immediate
        isPlaying = false
        isFadingOut = !immediate
        refreshMediaNotification()
        onStateChanged?.invoke()
        NoiseTileService.requestSync(this)
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(artworkRefreshRunnable)
        instance = null
        serviceDestroyed = true
        stopRequested = true
        immediateStopRequested = true
        isPlaying = false
        isFadingOut = false
        countdownEndMs = 0L
        releaseWakeLock()
        try {
            mediaSession?.isActive = false
            mediaSession?.release()
        } catch (_: Throwable) {
        }
        mediaSession = null
        onStateChanged?.invoke()
        NoiseTileService.requestSync(this)
        super.onDestroy()
    }

    private fun runAudioLoop() {
        val sampleRate = 44100
        val twoPi = 2.0 * PI
        val invSampleRate = 1.0 / sampleRate
        val minBufBytes = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        val bufferFrames = max(2048, minBufBytes / 4)
        val pcmBuffer = ShortArray(bufferFrames * 2)

        val audioTrack = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build(),
            )
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(max(minBufBytes * 2, pcmBuffer.size * 2))
            .build()

        var seedL = System.nanoTime() xor 0x9E3779B97F4A7C15UL.toLong()
        var seedR = (System.nanoTime() * 31L) xor 0xBF58476D1CE4E5B9UL.toLong()
        if (seedL == 0L) seedL = 1L
        if (seedR == 0L) seedR = 2L

        var brownL = 0.0
        var brownR = 0.0
        var dcPrevInL = 0.0
        var dcPrevOutL = 0.0
        var dcPrevInR = 0.0
        var dcPrevOutR = 0.0
        val dcAlpha = 0.9968

        val f0 = 500.0
        val q = 0.80
        val w0 = twoPi * f0 * invSampleRate
        val sinW0 = sin(w0)
        val cosW0 = cos(w0)
        val alpha = sinW0 / (2.0 * q)
        val a0 = 1.0 + alpha
        val b0 = alpha / a0
        val b2 = -alpha / a0
        val a1 = (-2.0 * cosW0) / a0
        val a2 = (1.0 - alpha) / a0

        var gX1L = 0.0; var gX2L = 0.0; var gY1L = 0.0; var gY2L = 0.0
        var gX1R = 0.0; var gX2R = 0.0; var gY1R = 0.0; var gY2R = 0.0

        var p34L = 0.0
        var p34R = 0.0
        var p54L = 0.0
        var p54R = 0.0
        var lfo34 = 0.0
        var lfo54 = PI * 0.5
        val lfo34Inc = twoPi * 0.11 * invSampleRate
        val lfo54Inc = twoPi * 0.075 * invSampleRate

        var currentMix = mix.toDouble()
        var currentNoiseLevel = noiseLevel.toDouble()
        var currentBin34 = binaural34.toDouble()
        var currentBin54 = binaural54.toDouble()
        var currentCarrier34 = carrier34.toDouble()
        var currentCarrier54 = carrier54.toDouble()
        var currentVol = volume.toDouble()
        var envelope = 0.0

        try {
            audioTrack.play()
            var lastCountdownBroadcastMs = 0L

            while (!serviceDestroyed) {
                val now = System.currentTimeMillis()
                val endMs = countdownEndMs
                val configuredFadeOutSec = max(0.05, fadeOutSec.toDouble())
                val configuredFadeInSec = max(0.05, fadeInSec.toDouble())

                if (endMs > 0L && !stopRequested) {
                    val remaining = endMs - now
                    val fadeOutMs = (configuredFadeOutSec * 1000.0).toLong()
                    if (remaining <= fadeOutMs) {
                        stopRequested = true
                        immediateStopRequested = false
                        isPlaying = false
                        isFadingOut = true
                        countdownEndMs = 0L
                        AlarmStore.clearCountdown(this)
                        AlarmStore.setWasPlaying(this, false)
                        AlarmScheduler.cancelCountdownStop(this)
                        refreshMediaNotification()
                        onStateChanged?.invoke()
                        NoiseTileService.requestSync(this)
                    } else if (now - lastCountdownBroadcastMs >= 1000L) {
                        lastCountdownBroadcastMs = now
                        onStateChanged?.invoke()
                    }
                }

                val inPreview = isPreviewing
                val targetMix = mix.toDouble()
                val targetNoiseLevel = if (inPreview) 0.0 else noiseLevel.toDouble()
                val targetBin34 = if (inPreview) {
                    if (previewDelta) max(0.35, binaural34.toDouble()) else 0.0
                } else {
                    binaural34.toDouble()
                }
                val targetBin54 = if (inPreview) {
                    if (previewTheta) max(0.35, binaural54.toDouble()) else 0.0
                } else {
                    binaural54.toDouble()
                }
                val targetCarrier34 = carrier34.toDouble()
                val targetCarrier54 = carrier54.toDouble()
                val targetVol = volume.toDouble()

                val shuttingDown = stopRequested
                val fadeInDuration = if (immediateStartRequested || inPreview) 0.02 else configuredFadeInSec
                val fadeInStep = 1.0 / (sampleRate * max(0.02, fadeInDuration))
                val fadeOutDuration = if (immediateStopRequested) 0.02 else configuredFadeOutSec
                val fadeOutStep = 1.0 / (sampleRate * max(0.02, fadeOutDuration))

                for (i in 0 until bufferFrames) {
                    currentMix += (targetMix - currentMix) * 0.0005
                    currentNoiseLevel += (targetNoiseLevel - currentNoiseLevel) * 0.0006
                    currentBin34 += (targetBin34 - currentBin34) * 0.0006
                    currentBin54 += (targetBin54 - currentBin54) * 0.0006
                    currentCarrier34 += (targetCarrier34 - currentCarrier34) * 0.0004
                    currentCarrier54 += (targetCarrier54 - currentCarrier54) * 0.0004
                    currentVol += (targetVol - currentVol) * 0.0008

                    if (shuttingDown) {
                        envelope = max(0.0, envelope - fadeOutStep)
                    } else {
                        envelope = min(1.0, envelope + fadeInStep)
                    }

                    val perceptualEnv = envelope * envelope

                    var layerL = 0.0
                    var layerR = 0.0

                    if (currentNoiseLevel > 0.0001) {
                        seedL = seedL xor (seedL ushr 12)
                        seedL = seedL xor (seedL shl 25)
                        seedL = seedL xor (seedL ushr 27)
                        val whiteL = (((seedL * 0x2545F4914F6CDD1DL) ushr 11) * (1.0 / (1L shl 53))) * 2.0 - 1.0

                        seedR = seedR xor (seedR ushr 12)
                        seedR = seedR xor (seedR shl 25)
                        seedR = seedR xor (seedR ushr 27)
                        val whiteR = (((seedR * 0x2545F4914F6CDD1DL) ushr 11) * (1.0 / (1L shl 53))) * 2.0 - 1.0

                        val wL = whiteL * 0.92 + whiteR * 0.08
                        val wR = whiteR * 0.92 + whiteL * 0.08

                        brownL = (brownL + 0.022 * wL) / 1.022
                        val dcOutL = brownL - dcPrevInL + dcAlpha * dcPrevOutL
                        dcPrevInL = brownL
                        dcPrevOutL = dcOutL
                        val brownSampleL = dcOutL * 3.4

                        brownR = (brownR + 0.022 * wR) / 1.022
                        val dcOutR = brownR - dcPrevInR + dcAlpha * dcPrevOutR
                        dcPrevInR = brownR
                        dcPrevOutR = dcOutR
                        val brownSampleR = dcOutR * 3.4

                        val gOutL = b0 * wL + b2 * gX2L - a1 * gY1L - a2 * gY2L
                        gX2L = gX1L; gX1L = wL; gY2L = gY1L; gY1L = gOutL
                        val greenSampleL = gOutL * 2.8

                        val gOutR = b0 * wR + b2 * gX2R - a1 * gY1R - a2 * gY2R
                        gX2R = gX1R; gX1R = wR; gY2R = gY1R; gY1R = gOutR
                        val greenSampleR = gOutR * 2.8

                        val angle = currentMix * (PI * 0.5)
                        val brownGain = cos(angle)
                        val greenGain = sin(angle)

                        val nGain = currentNoiseLevel * 0.55
                        layerL += (brownSampleL * brownGain + greenSampleL * greenGain) * nGain
                        layerR += (brownSampleR * brownGain + greenSampleR * greenGain) * nGain
                    }

                    if (currentBin34 > 0.0001) {
                        p34L += twoPi * (currentCarrier34 - 1.7) * invSampleRate
                        p34R += twoPi * (currentCarrier34 + 1.7) * invSampleRate
                        if (p34L >= twoPi) p34L -= twoPi
                        if (p34R >= twoPi) p34R -= twoPi

                        lfo34 += lfo34Inc
                        if (lfo34 >= twoPi) lfo34 -= twoPi
                        val env34 = 0.68 + 0.32 * (0.5 + 0.5 * sin(lfo34))

                        val g34 = currentBin34 * env34 * 0.28
                        layerL += (sin(p34L) * 0.88 + sin(p34L * 2.0) * 0.12) * g34
                        layerR += (sin(p34R) * 0.88 + sin(p34R * 2.0) * 0.12) * g34
                    }

                    if (currentBin54 > 0.0001) {
                        p54L += twoPi * (currentCarrier54 - 2.7) * invSampleRate
                        p54R += twoPi * (currentCarrier54 + 2.7) * invSampleRate
                        if (p54L >= twoPi) p54L -= twoPi
                        if (p54R >= twoPi) p54R -= twoPi

                        lfo54 += lfo54Inc
                        if (lfo54 >= twoPi) lfo54 -= twoPi
                        val env54 = 0.68 + 0.32 * (0.5 + 0.5 * sin(lfo54))

                        val g54 = currentBin54 * env54 * 0.28
                        layerL += (sin(p54L) * 0.88 + sin(p54L * 2.0) * 0.12) * g54
                        layerR += (sin(p54R) * 0.88 + sin(p54R * 2.0) * 0.12) * g54
                    }

                    val masterGain = currentVol * perceptualEnv
                    val outL = tanh(layerL * masterGain)
                    val outR = tanh(layerR * masterGain)

                    pcmBuffer[i * 2] = (outL * 32767.0).toInt().coerceIn(-32768, 32767).toShort()
                    pcmBuffer[i * 2 + 1] = (outR * 32767.0).toInt().coerceIn(-32768, 32767).toShort()
                }

                audioTrack.write(pcmBuffer, 0, pcmBuffer.size)

                if (shuttingDown && envelope <= 0.0) {
                    audioLoopRunning = false
                    pcmBuffer.fill(0)
                    audioTrack.write(pcmBuffer, 0, pcmBuffer.size)
                    break
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Audio synthesis loop error", t)
        } finally {
            audioLoopRunning = false
            try {
                audioTrack.stop()
                audioTrack.release()
            } catch (_: Throwable) {
            }
            val restarted = !stopRequested && !serviceDestroyed
            if (!restarted) {
                isPlaying = false
                isFadingOut = false
                countdownEndMs = 0L
                AlarmStore.clearCountdown(this)
                AlarmStore.setWasPlaying(this, false)
                AlarmScheduler.cancelCountdownStop(this)
                releaseWakeLock()
                onStateChanged?.invoke()
                NoiseTileService.requestSync(this)

                if (dismissAfterStop || serviceDestroyed) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                } else {
                    stopForeground(STOP_FOREGROUND_DETACH)
                    refreshMediaNotification()
                }
            }
        }
    }

    private fun buildMixSummary(): String {
        val parts = mutableListOf<String>()
        if (noiseLevel > 0.01f && !isPreviewing) {
            val pctGreen = (mix * 100).toInt()
            parts.add(
                when {
                    pctGreen <= 2 -> "Brown"
                    pctGreen >= 98 -> "Green"
                    else -> "${100 - pctGreen}% Brown / $pctGreen% Green"
                },
            )
        }
        val dActive = if (isPreviewing) previewDelta else binaural34 > 0.01f
        val tActive = if (isPreviewing) previewTheta else binaural54 > 0.01f
        if (dActive) parts.add("3.4 Hz")
        if (tActive) parts.add("5.4 Hz")
        return if (parts.isEmpty()) "Noise" else parts.joinToString(" · ")
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Noise Playback",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Media player controls for brown, green & binaural noise"
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(ongoing: Boolean): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val toggleIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, NoiseAudioService::class.java).apply {
                action = if (isPlaying) ACTION_STOP else ACTION_START
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val dismissIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, NoiseAudioService::class.java).apply {
                action = ACTION_DISMISS_PLAYER
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val mixText = buildMixSummary()
        val contentText = when {
            isFadingOut -> "Fading out… · $mixText"
            startedByAlarm && isPlaying -> "Alarm · $mixText"
            isPlaying -> mixText
            else -> "Paused · $mixText"
        }

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        val mediaStyle = Notification.MediaStyle()
            .setShowActionsInCompactView(0)
        mediaSession?.sessionToken?.let { token ->
            mediaStyle.setMediaSession(token)
        }

        val playPauseIcon = Icon.createWithResource(
            this,
            if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
        )
        val playPauseLabel = if (isPlaying) "Pause" else "Play"
        val stopIcon = Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel)

        return builder
            .setContentTitle("Noise")
            .setContentText(contentText)
            .setSmallIcon(R.drawable.ic_noise_tile)
            .setLargeIcon(getOrRenderArtwork())
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(openIntent)
            .setDeleteIntent(dismissIntent)
            .setOngoing(ongoing)
            .setStyle(mediaStyle)
            .addAction(
                Notification.Action.Builder(
                    playPauseIcon,
                    playPauseLabel,
                    toggleIntent,
                ).build(),
            )
            .addAction(
                Notification.Action.Builder(
                    stopIcon,
                    "Stop",
                    dismissIntent,
                ).build(),
            )
            .build()
    }
}
