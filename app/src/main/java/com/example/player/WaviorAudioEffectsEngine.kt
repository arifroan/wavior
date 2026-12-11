package com.example.player

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import androidx.media3.common.C

data class EqBand(
    val index: Int,
    val frequencyLabel: String,
    val levelDb: Float
)

data class EqualizerUiState(
    val enabled: Boolean = false,
    val presetName: String = "Flat",
    val bassBoostStrength: Int = 0, // 0..1000
    val bands: List<EqBand> = defaultBands(),
    val hardwareAttached: Boolean = false
) {
    companion object {
        val presetNames = listOf("Flat", "Bass Boost", "Vocal", "Electronic", "Cinema", "Custom")

        val presetGains: Map<String, List<Float>> = mapOf(
            "Flat" to listOf(0f, 0f, 0f, 0f, 0f),
            "Bass Boost" to listOf(6.5f, 4.0f, 0.5f, 1.0f, 2.0f),
            "Vocal" to listOf(-2.0f, 1.5f, 5.0f, 3.5f, 0.5f),
            "Electronic" to listOf(5.5f, 2.5f, -1.0f, 3.5f, 5.0f),
            "Cinema" to listOf(4.5f, 2.0f, 3.0f, 2.5f, 4.0f)
        )

        fun defaultBands(): List<EqBand> = listOf(
            EqBand(0, "60 Hz", 0f),
            EqBand(1, "230 Hz", 0f),
            EqBand(2, "910 Hz", 0f),
            EqBand(3, "3.6 kHz", 0f),
            EqBand(4, "14 kHz", 0f)
        )
    }
}

class WaviorAudioEffectsEngine {
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var attachedSessionId: Int = C.AUDIO_SESSION_ID_UNSET

    fun attachToSession(audioSessionId: Int, currentState: EqualizerUiState): EqualizerUiState {
        if (audioSessionId == C.AUDIO_SESSION_ID_UNSET || audioSessionId == 0) {
            return currentState
        }
        if (attachedSessionId == audioSessionId && equalizer != null) {
            applyState(currentState)
            return currentState.copy(hardwareAttached = true)
        }
        release()
        attachedSessionId = audioSessionId
        var attached = false
        var updatedBands = currentState.bands

        runCatching {
            val eq = Equalizer(0, audioSessionId)
            val numBands = eq.numberOfBands.toInt().coerceIn(1, 5)
            updatedBands = List(5) { idx ->
                val hwBand = idx.coerceAtMost(numBands - 1).toShort()
                val freqHz = eq.getCenterFreq(hwBand) / 1000
                val label = if (freqHz >= 1000) {
                    val khz = freqHz / 1000f
                    if (khz % 1f == 0f) "${khz.toInt()} kHz" else String.format("%.1f kHz", khz)
                } else {
                    "$freqHz Hz"
                }
                EqBand(
                    index = idx,
                    frequencyLabel = label,
                    levelDb = currentState.bands.getOrNull(idx)?.levelDb ?: 0f
                )
            }
            equalizer = eq
            attached = true
        }

        runCatching {
            bassBoost = BassBoost(0, audioSessionId)
        }

        val next = currentState.copy(bands = updatedBands, hardwareAttached = attached)
        applyState(next)
        return next
    }

    fun applyState(state: EqualizerUiState) {
        runCatching {
            equalizer?.let { eq ->
                eq.enabled = state.enabled
                val range = eq.bandLevelRange
                val minMb = range[0].toInt()
                val maxMb = range[1].toInt()
                val hwCount = eq.numberOfBands.toInt()
                state.bands.forEachIndexed { idx, band ->
                    if (idx < hwCount) {
                        val millibels = (band.levelDb * 100f).toInt().coerceIn(minMb, maxMb).toShort()
                        eq.setBandLevel(idx.toShort(), millibels)
                    }
                }
            }
        }
        runCatching {
            bassBoost?.let { bb ->
                bb.enabled = state.enabled && state.bassBoostStrength > 0
                if (bb.strengthSupported) {
                    bb.setStrength(state.bassBoostStrength.coerceIn(0, 1000).toShort())
                }
            }
        }
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        equalizer = null
        bassBoost = null
        attachedSessionId = C.AUDIO_SESSION_ID_UNSET
    }
}
