// app/src/main/java/com/songcraft/studio/audio/Metronome.kt
package com.songcraft.studio.audio

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class Metronome(private val scope: CoroutineScope) {

    data class MetronomeSettings(
        val bpm: Int = 120,
        val timeSignatureNumerator: Int = 4,
        val timeSignatureDenominator: Int = 4,
        val accentFirstBeat: Boolean = true,
        val countIn: Int = 0, // Number of bars
        val sound: MetronomeSound = MetronomeSound.CLASSIC,
        val volume: Float = 0.5f
    )

    enum class MetronomeSound {
        CLASSIC,
        WOODBLOCK,
        COWBELL,
        BEEP,
        VOICE
    }

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _currentBeat = MutableStateFlow(1)
    val currentBeat: StateFlow<Int> = _currentBeat.asStateFlow()

    private var clickJob: Job? = null
    private var settings = MetronomeSettings()

    fun configure(newSettings: MetronomeSettings) {
        val wasPlaying = _isPlaying.value
        if (wasPlaying) stop()
        settings = newSettings
        if (wasPlaying) start()
    }

    fun start() {
        if (_isPlaying.value) return
        _isPlaying.value = true
        clickJob = scope.launch {
            val beatInterval = 60_000L / settings.bpm
            var beatCount = 1

            // Handle count-in
            if (settings.countIn > 0) {
                val countInBeats = settings.countIn * settings.timeSignatureNumerator
                repeat(countInBeats) {
                    _currentBeat.value = (it % settings.timeSignatureNumerator) + 1
                    // TODO: Play count-in sound
                    delay(beatInterval)
                }
            }

            // Main loop
            while (isActive) {
                _currentBeat.value = beatCount
                // TODO: Play metronome sound (differentiated for accent)
                beatCount = (beatCount % settings.timeSignatureNumerator) + 1
                delay(beatInterval)
            }
        }
    }

    fun stop() {
        clickJob?.cancel()
        _isPlaying.value = false
        _currentBeat.value = 1
    }
}