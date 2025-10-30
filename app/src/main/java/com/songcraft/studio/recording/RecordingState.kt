package com.songcraft.studio.recording

sealed class RecordingState {
    object Idle : RecordingState()
    data class CountingIn(val barsRemaining: Int) : RecordingState()
    object Recording : RecordingState()
    object Paused : RecordingState()
}