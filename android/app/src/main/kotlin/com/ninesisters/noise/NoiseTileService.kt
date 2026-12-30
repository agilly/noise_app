package com.ninesisters.noise

import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.Log

class NoiseTileService : TileService() {

    companion object {
        private const val TAG = "NoiseTile"

        fun requestSync(context: Context) {
            try {
                requestListeningState(
                    context.applicationContext,
                    ComponentName(context.applicationContext, NoiseTileService::class.java),
                )
            } catch (t: Throwable) {
                Log.w(TAG, "requestListeningState failed: ${t.message}")
            }
        }
    }

    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        if (NoiseAudioService.isPlaying) {
            NoiseAudioService.stop(this)
        } else {
            NoiseAudioService.start(this)
        }
        updateTile()
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        val playing = NoiseAudioService.isPlaying
        val fadingOut = NoiseAudioService.isFadingOut

        tile.state = if (playing) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Noise"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                fadingOut -> "Fading out…"
                playing -> buildShortSummary()
                else -> "Paused"
            }
        }
        tile.updateTile()
    }

    private fun buildShortSummary(): String {
        val noiseLevel = AlarmStore.getNoiseLevel(this)
        val mix = AlarmStore.getMix(this)
        val b34 = AlarmStore.getBinaural34(this)
        val b54 = AlarmStore.getBinaural54(this)

        val parts = mutableListOf<String>()
        if (noiseLevel > 0.01f) {
            val greenPct = (mix * 100).toInt()
            parts.add(
                when {
                    greenPct <= 2 -> "Brown"
                    greenPct >= 98 -> "Green"
                    else -> "Mix"
                },
            )
        }
        if (b34 > 0.01f) parts.add("3.4Hz")
        if (b54 > 0.01f) parts.add("5.4Hz")
        return if (parts.isEmpty()) "Playing" else parts.joinToString(" · ")
    }
}
