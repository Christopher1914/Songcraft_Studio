package com.songcraft.studio.recording

data class RecordingConfig(
    val autoGainEnabled: Boolean = false,
    val autoTuneEnabled: Boolean = false,
    val loopEnabled: Boolean = false,
    val cloudBackupStreaming: Boolean = false
)