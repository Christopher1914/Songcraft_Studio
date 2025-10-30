package com.songcraft.studio.recording

data class RecordingMetrics(
    val duration: Float = 0f,
    val fileSize: Long = 0L,
    val peakLevel: Float = 0f,
    val currentLevel: Float = 0f
)