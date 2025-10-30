package com.songcraft.studio.recording

data class RecordingTake(
    val takeNumber: Int,
    val duration: Float,
    val rating: Int = 0
)