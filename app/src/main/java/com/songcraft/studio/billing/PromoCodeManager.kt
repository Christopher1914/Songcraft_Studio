// app/src/main/java/com/songcraft/studio/billing/PromoCodeManager.kt
package com.songcraft.studio.billing

import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.*

/**
 * Advanced Promo Code System with:
 * - Time-limited codes
 * - Usage limits
 * - Feature unlocks
 * - Discount percentages
 * - Referral tracking
 */
class PromoCodeManager {

    private val firestore = FirebaseFirestore.getInstance()

    /**
     * Redeem a promo code
     */
    suspend fun redeemPromoCode(
        code: String,
        userId: String
    ): Result<PromoCodeResult> {
        return withContext(Dispatchers.IO) {
            try {
                val normalizedCode = code.trim().uppercase()

                // Check if already redeemed
                val redemptionCheck = firestore.collection("promo_redemptions")
                    .whereEqualTo("userId", userId)
                    .whereEqualTo("code", normalizedCode)
                    .get()
                    .await()

                if (!redemptionCheck.isEmpty) {
                    return@withContext Result.failure(Exception("You've already used this code"))
                }

                // Get promo code details
                val promoDoc = firestore.collection("promo_codes")
                    .document(normalizedCode)
                    .get()
                    .await()

                if (!promoDoc.exists()) {
                    return@withContext Result.failure(Exception("Invalid promo code"))
                }

                val promo = promoDoc.toObject(PromoCode::class.java)
                    ?: return@withContext Result.failure(Exception("Invalid promo code format"))

                // Validate promo code
                val validation = validatePromoCode(promo)
                if (!validation.isValid) {
                    return@withContext Result.failure(Exception(validation.reason))
                }

                // Record redemption
                val redemption = PromoRedemption(
                    code = normalizedCode,
                    userId = userId,
                    timestamp = System.currentTimeMillis(),
                    reward = promo.reward
                )

                firestore.collection("promo_redemptions")
                    .add(redemption)
                    .await()

                // Update promo usage count
                firestore.collection("promo_codes")
                    .document(normalizedCode)
                    .update("usageCount", promo.usageCount + 1)
                    .await()

                // Apply reward to user
                applyReward(userId, promo.reward)

                Result.success(
                    PromoCodeResult(
                        success = true,
                        reward = promo.reward,
                        message = "Promo code applied successfully!"
                    )
                )

            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    /**
     * Validate promo code conditions
     */
    private fun validatePromoCode(promo: PromoCode): ValidationResult {
        val now = System.currentTimeMillis()

        return when {
            !promo.isActive -> ValidationResult(false, "This promo code is no longer active")
            now < promo.startDate -> ValidationResult(false, "This promo code is not yet valid")
            now > promo.expiryDate -> ValidationResult(false, "This promo code has expired")
            promo.maxUses > 0 && promo.usageCount >= promo.maxUses ->
                ValidationResult(false, "This promo code has reached its usage limit")
            else -> ValidationResult(true, "")
        }
    }

    /**
     * Apply reward to user account
     */
    private suspend fun applyReward(userId: String, reward: PromoReward) {
        when (reward) {
            is PromoReward.FeatureUnlock -> {
                firestore.collection("users")
                    .document(userId)
                    .update("unlockedFeatures", com.google.firebase.firestore.FieldValue.arrayUnion(reward.featureId))
                    .await()
            }
            is PromoReward.SubscriptionDays -> {
                // Extend subscription
                val userDoc = firestore.collection("users").document(userId).get().await()
                val currentExpiry = userDoc.getLong("subscriptionExpiry") ?: System.currentTimeMillis()
                val newExpiry = maxOf(currentExpiry, System.currentTimeMillis()) + (reward.days * 24 * 60 * 60 * 1000L)

                firestore.collection("users")
                    .document(userId)
                    .update(
                        mapOf(
                            "subscriptionExpiry" to newExpiry,
                            "isPremium" to true
                        )
                    )
                    .await()
            }
            is PromoReward.Credits -> {
                firestore.collection("users")
                    .document(userId)
                    .update("credits", com.google.firebase.firestore.FieldValue.increment(reward.amount.toLong()))
                    .await()
            }
            is PromoReward.Discount -> {
                // Store discount for next purchase
                firestore.collection("user_discounts")
                    .add(
                        mapOf(
                            "userId" to userId,
                            "percentage" to reward.percentage,
                            "expiryDate" to (System.currentTimeMillis() + 30L * 24 * 60 * 60 * 1000) // 30 days
                        )
                    )
                    .await()
            }
        }
    }

    /**
     * Generate referral code for user
     */
    suspend fun generateReferralCode(userId: String, userName: String): Result<String> {
        return withContext(Dispatchers.IO) {
            try {
                // Create unique code based on username
                val baseCode = userName.filter { it.isLetterOrDigit() }.take(6).uppercase()
                val uniqueCode = "$baseCode${Random().nextInt(1000).toString().padStart(3, '0')}"

                val referralCode = PromoCode(
                    code = uniqueCode,
                    type = PromoType.REFERRAL,
                    reward = PromoReward.SubscriptionDays(7),
                    createdBy = userId,
                    isActive = true,
                    startDate = System.currentTimeMillis(),
                    expiryDate = System.currentTimeMillis() + (365L * 24 * 60 * 60 * 1000), // 1 year
                    maxUses = 100
                )

                firestore.collection("promo_codes")
                    .document(uniqueCode)
                    .set(referralCode)
                    .await()

                Result.success(uniqueCode)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    /**
     * Get user's referral stats
     */
    suspend fun getReferralStats(userId: String): Result<ReferralStats> {
        return withContext(Dispatchers.IO) {
            try {
                // Get user's referral code
                val promoCode = firestore.collection("promo_codes")
                    .whereEqualTo("createdBy", userId)
                    .whereEqualTo("type", PromoType.REFERRAL.name)
                    .limit(1)
                    .get()
                    .await()
                    .documents
                    .firstOrNull()
                    ?.toObject(PromoCode::class.java)

                val code = promoCode?.code ?: ""
                val uses = promoCode?.usageCount ?: 0

                // Calculate earnings (e.g., $5 per referral)
                val earnings = uses * 5.0

                Result.success(
                    ReferralStats(
                        code = code,
                        totalReferrals = uses,
                        earnings = earnings,
                        pendingRewards = 0
                    )
                )
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }
}

// Data Classes

data class PromoCode(
    val code: String = "",
    val type: PromoType = PromoType.GENERAL,
    val reward: PromoReward = PromoReward.Credits(0),
    val createdBy: String = "",
    val isActive: Boolean = true,
    val startDate: Long = 0L,
    val expiryDate: Long = 0L,
    val maxUses: Int = 0, // 0 = unlimited
    val usageCount: Int = 0
)

enum class PromoType {
    GENERAL,
    REFERRAL,
    SEASONAL,
    PARTNERSHIP,
    BETA_TESTER
}

sealed class PromoReward {
    data class FeatureUnlock(val featureId: String) : PromoReward()
    data class SubscriptionDays(val days: Int) : PromoReward()
    data class Credits(val amount: Int) : PromoReward()
    data class Discount(val percentage: Int) : PromoReward()
}

data class PromoRedemption(
    val code: String = "",
    val userId: String = "",
    val timestamp: Long = 0L,
    val reward: PromoReward = PromoReward.Credits(0)
)

data class PromoCodeResult(
    val success: Boolean,
    val reward: PromoReward,
    val message: String
)

data class ValidationResult(
    val isValid: Boolean,
    val reason: String
)

data class ReferralStats(
    val code: String,
    val totalReferrals: Int,
    val earnings: Double,
    val pendingRewards: Int
)

// app/src/main/java/com/songcraft/studio/settings/ComprehensiveSettings.kt
package com.songcraft.studio.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "app_settings")

/**
 * Comprehensive Settings Manager
 * Controls every aspect of the app with persistence
 */
class ComprehensiveSettingsManager(private val context: Context) {

    private val dataStore = context.dataStore

    // Setting Keys
    private object Keys {
        // Audio
        val SAMPLE_RATE = intPreferencesKey("sample_rate")
        val BUFFER_SIZE = intPreferencesKey("buffer_size")
        val AUDIO_DRIVER = stringPreferencesKey("audio_driver")
        val LOW_LATENCY_MODE = booleanPreferencesKey("low_latency_mode")
        val METRONOME_VOLUME = floatPreferencesKey("metronome_volume")
        val METRONOME_SOUND = stringPreferencesKey("metronome_sound")

        // MIDI
        val MIDI_INPUT_ENABLED = booleanPreferencesKey("midi_input_enabled")
        val MIDI_DEVICE_ID = stringPreferencesKey("midi_device_id")
        val MIDI_VELOCITY_CURVE = stringPreferencesKey("midi_velocity_curve")
        val MPE_ENABLED = booleanPreferencesKey("mpe_enabled")

        // Display
        val THEME = stringPreferencesKey("theme")
        val PROJECT_VIEW_MODE = stringPreferencesKey("project_view_mode")
        val SHOW_PERFORMANCE_METRICS = booleanPreferencesKey("show_performance_metrics")
        val WAVEFORM_DETAIL = stringPreferencesKey("waveform_detail")
        val PIANO_ROLL_HEIGHT = intPreferencesKey("piano_roll_height")

        // Recording
        val AUTO_PUNCH_IN = booleanPreferencesKey("auto_punch_in")
        val COUNT_IN_BARS = intPreferencesKey("count_in_bars")
        val RECORD_MONITOR = booleanPreferencesKey("record_monitor")
        val AUTO_QUANTIZE = booleanPreferencesKey("auto_quantize")
        val QUANTIZE_STRENGTH = floatPreferencesKey("quantize_strength")

        // Cloud & Sync
        val AUTO_SYNC_ENABLED = booleanPreferencesKey("auto_sync_enabled")
        val SYNC_ON_WIFI_ONLY = booleanPreferencesKey("sync_on_wifi_only")
        val AUTO_BACKUP_ENABLED = booleanPreferencesKey("auto_backup_enabled")
        val BACKUP_FREQUENCY = stringPreferencesKey("backup_frequency")
        val MAX_BACKUP_COUNT = intPreferencesKey("max_backup_count")

        // Voice Recognition
        val VOICE_RECOGNITION_LANGUAGE = stringPreferencesKey("voice_recognition_language")
        val VOICE_RECOGNITION_MUSIC_MODE = booleanPreferencesKey("voice_recognition_music_mode")
        val AUTO_PUNCTUATION = booleanPreferencesKey("auto_punctuation")
        val VOICE_PROFILE_ENABLED = booleanPreferencesKey("voice_profile_enabled")

        // Privacy
        val ANALYTICS_ENABLED = booleanPreferencesKey("analytics_enabled")
        val CRASH_REPORTING = booleanPreferencesKey("crash_reporting")
        val ANONYMOUS_USAGE_DATA = booleanPreferencesKey("anonymous_usage_data")

        // Workflow
        val AUTO_SAVE_INTERVAL = intPreferencesKey("auto_save_interval")
        val UNDO_HISTORY_SIZE = intPreferencesKey("undo_history_size")
        val DEFAULT_PROJECT_TEMPLATE = stringPreferencesKey("default_project_template")
        val QUICK_EXPORT_FORMAT = stringPreferencesKey("quick_export_format")
        val SHOW_TOOLTIPS = booleanPreferencesKey("show_tooltips")

        // Performance
        val CPU_USAGE_LIMIT = intPreferencesKey("cpu_usage_limit")
        val TRACK_FREEZE_AUTO = booleanPreferencesKey("track_freeze_auto")
        val GRAPHICS_QUALITY = stringPreferencesKey("graphics_quality")
        val BACKGROUND_PROCESSING = booleanPreferencesKey("background_processing")

        // Accessibility
        val FONT_SIZE = stringPreferencesKey("font_size")
        val HIGH_CONTRAST = booleanPreferencesKey("high_contrast")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val VOICE_COMMANDS = booleanPreferencesKey("voice_commands")

        // Collaboration
        val REAL_TIME_COLLAB_ENABLED = booleanPreferencesKey("real_time_collab_enabled")
        val SHOW_COLLABORATOR_CURSORS = booleanPreferencesKey("show_collaborator_cursors")
        val CHAT_NOTIFICATIONS = booleanPreferencesKey("chat_notifications")
    }

    // Audio Settings
    val audioSettings: Flow<AudioSettings> = dataStore.data.map { prefs ->
        AudioSettings(
            sampleRate = prefs[Keys.SAMPLE_RATE] ?: 48000,
            bufferSize = prefs[Keys.BUFFER_SIZE] ?: 512,
            audioDriver = prefs[Keys.AUDIO_DRIVER] ?: "AAudio",
            lowLatencyMode = prefs[Keys.LOW_LATENCY_MODE] ?: false,
            metronomeVolume = prefs[Keys.METRONOME_VOLUME] ?: 0.7f,
            metronomeSound = prefs[Keys.METRONOME_SOUND] ?: "Classic"
        )
    }

    suspend fun updateAudioSettings(settings: AudioSettings) {
        dataStore.edit { prefs ->
            prefs[Keys.SAMPLE_RATE] = settings.sampleRate
            prefs[Keys.BUFFER_SIZE] = settings.bufferSize
            prefs[Keys.AUDIO_DRIVER] = settings.audioDriver
            prefs[Keys.LOW_LATENCY_MODE] = settings.lowLatencyMode
            prefs[Keys.METRONOME_VOLUME] = settings.metronomeVolume
            prefs[Keys.METRONOME_SOUND] = settings.metronomeSound
        }
    }

    // MIDI Settings
    val midiSettings: Flow<MidiSettings> = dataStore.data.map { prefs ->
        MidiSettings(
            inputEnabled = prefs[Keys.MIDI_INPUT_ENABLED] ?: true,
            deviceId = prefs[Keys.MIDI_DEVICE_ID] ?: "",
            velocityCurve = prefs[Keys.MIDI_VELOCITY_CURVE] ?: "Linear",
            mpeEnabled = prefs[Keys.MPE_ENABLED] ?: false
        )
    }

    suspend fun updateMidiSettings(settings: MidiSettings) {
        dataStore.edit { prefs ->
            prefs[Keys.MIDI_INPUT_ENABLED] = settings.inputEnabled
            prefs[Keys.MIDI_DEVICE_ID] = settings.deviceId
            prefs[Keys.MIDI_VELOCITY_CURVE] = settings.velocityCurve
            prefs[Keys.MPE_ENABLED] = settings.mpeEnabled
        }
    }

    // Display Settings
    val displaySettings: Flow<DisplaySettings> = dataStore.data.map { prefs ->
        DisplaySettings(
            theme = prefs[Keys.THEME] ?: "Dark",
            projectViewMode = prefs[Keys.PROJECT_VIEW_MODE] ?: "Grid",
            showPerformanceMetrics = prefs[Keys.SHOW_PERFORMANCE_METRICS] ?: false,
            waveformDetail = prefs[Keys.WAVEFORM_DETAIL] ?: "Medium",
            pianoRollHeight = prefs[Keys.PIANO_ROLL_HEIGHT] ?: 24
        )
    }

    suspend fun updateDisplaySettings(settings: DisplaySettings) {
        dataStore.edit { prefs ->
            prefs[Keys.THEME] = settings.theme
            prefs[Keys.PROJECT_VIEW_MODE] = settings.projectViewMode
            prefs[Keys.SHOW_PERFORMANCE_METRICS] = settings.showPerformanceMetrics
            prefs[Keys.WAVEFORM_DETAIL] = settings.waveformDetail
            prefs[Keys.PIANO_ROLL_HEIGHT] = settings.pianoRollHeight
        }
    }

    // Recording Settings
    val recordingSettings: Flow<RecordingSettings> = dataStore.data.map { prefs ->
        RecordingSettings(
            autoPunchIn = prefs[Keys.AUTO_PUNCH_IN] ?: false,
            countInBars = prefs[Keys.COUNT_IN_BARS] ?: 1,
            recordMonitor = prefs[Keys.RECORD_MONITOR] ?: true,
            autoQuantize = prefs[Keys.AUTO_QUANTIZE] ?: false,
            quantizeStrength = prefs[Keys.QUANTIZE_STRENGTH] ?: 100f
        )
    }

    suspend fun updateRecordingSettings(settings: RecordingSettings) {
        dataStore.edit { prefs ->
            prefs[Keys.AUTO_PUNCH_IN] = settings.autoPunchIn
            prefs[Keys.COUNT_IN_BARS] = settings.countInBars
            prefs[Keys.RECORD_MONITOR] = settings.recordMonitor
            prefs[Keys.AUTO_QUANTIZE] = settings.autoQuantize
            prefs[Keys.QUANTIZE_STRENGTH] = settings.quantizeStrength
        }
    }

    // Cloud & Sync Settings
    val cloudSettings: Flow<CloudSettings> = dataStore.data.map { prefs ->
        CloudSettings(
            autoSyncEnabled = prefs[Keys.AUTO_SYNC_ENABLED] ?: true,
            syncOnWifiOnly = prefs[Keys.SYNC_ON_WIFI_ONLY] ?: true,
            autoBackupEnabled = prefs[Keys.AUTO_BACKUP_ENABLED] ?: true,
            backupFrequency = prefs[Keys.BACKUP_FREQUENCY] ?: "Daily",
            maxBackupCount = prefs[Keys.MAX_BACKUP_COUNT] ?: 10
        )
    }

    suspend fun updateCloudSettings(settings: CloudSettings) {
        dataStore.edit { prefs ->
            prefs[Keys.AUTO_SYNC_ENABLED] = settings.autoSyncEnabled
            prefs[Keys.SYNC_ON_WIFI_ONLY] = settings.syncOnWifiOnly
            prefs[Keys.AUTO_BACKUP_ENABLED] = settings.autoBackupEnabled
            prefs[Keys.BACKUP_FREQUENCY] = settings.backupFrequency
            prefs[Keys.MAX_BACKUP_COUNT] = settings.maxBackupCount
        }
    }

    // Voice Recognition Settings
    val voiceSettings: Flow<VoiceSettings> = dataStore.data.map { prefs ->
        VoiceSettings(
            language = prefs[Keys.VOICE_RECOGNITION_LANGUAGE] ?: "en-US",
            musicMode = prefs[Keys.VOICE_RECOGNITION_MUSIC_MODE] ?: true,
            autoPunctuation = prefs[Keys.AUTO_PUNCTUATION] ?: true,
            voiceProfileEnabled = prefs[Keys.VOICE_PROFILE_ENABLED] ?: true
        )
    }

    suspend fun updateVoiceSettings(settings: VoiceSettings) {
        dataStore.edit { prefs ->
            prefs[Keys.VOICE_RECOGNITION_LANGUAGE] = settings.language
            prefs[Keys.VOICE_RECOGNITION_MUSIC_MODE] = settings.musicMode
            prefs[Keys.AUTO_PUNCTUATION] = settings.autoPunctuation
            prefs[Keys.VOICE_PROFILE_ENABLED] = settings.voiceProfileEnabled
        }
    }

    // Privacy Settings
    val privacySettings: Flow<PrivacySettings> = dataStore.data.map { prefs ->
        PrivacySettings(
            analyticsEnabled = prefs[Keys.ANALYTICS_ENABLED] ?: true,
            crashReporting = prefs[Keys.CRASH_REPORTING] ?: true,
            anonymousUsageData = prefs[Keys.ANONYMOUS_USAGE_DATA] ?: true
        )
    }

    suspend fun updatePrivacySettings(settings: PrivacySettings) {
        dataStore.edit { prefs ->
            prefs[Keys.ANALYTICS_ENABLED] = settings.analyticsEnabled
            prefs[Keys.CRASH_REPORTING] = settings.crashReporting
            prefs[Keys.ANONYMOUS_USAGE_DATA] = settings.anonymousUsageData
        }
    }

    // Workflow Settings
    val workflowSettings: Flow<WorkflowSettings> = dataStore.data.map { prefs ->
        WorkflowSettings(
            autoSaveInterval = prefs[Keys.AUTO_SAVE_INTERVAL] ?: 5,
            undoHistorySize = prefs[Keys.UNDO_HISTORY_SIZE] ?: 50,
            defaultTemplate = prefs[Keys.DEFAULT_PROJECT_TEMPLATE] ?: "Blank",
            quickExportFormat = prefs[Keys.QUICK_EXPORT_FORMAT] ?: "WAV",
            showTooltips = prefs[Keys.SHOW_TOOLTIPS] ?: true
        )
    }

    suspend fun updateWorkflowSettings(settings: WorkflowSettings) {
        dataStore.edit { prefs ->
            prefs[Keys.AUTO_SAVE_INTERVAL] = settings.autoSaveInterval
            prefs[Keys.UNDO_HISTORY_SIZE] = settings.undoHistorySize
            prefs[Keys.DEFAULT_PROJECT_TEMPLATE] = settings.defaultTemplate
            prefs[Keys.QUICK_EXPORT_FORMAT] = settings.quickExportFormat
            prefs[Keys.SHOW_TOOLTIPS] = settings.showTooltips
        }
    }

    // Performance Settings
    val performanceSettings: Flow<PerformanceSettings> = dataStore.data.map { prefs ->
        PerformanceSettings(
            cpuUsageLimit = prefs[Keys.CPU_USAGE_LIMIT] ?: 80,
            trackFreezeAuto = prefs[Keys.TRACK_FREEZE_AUTO] ?: false,
            graphicsQuality = prefs[Keys.GRAPHICS_QUALITY] ?: "High",
            backgroundProcessing = prefs[Keys.BACKGROUND_PROCESSING] ?: true
        )
    }

    suspend fun updatePerformanceSettings(settings: PerformanceSettings) {
        dataStore.edit { prefs ->
            prefs[Keys.CPU_USAGE_LIMIT] = settings.cpuUsageLimit
            prefs[Keys.TRACK_FREEZE_AUTO] = settings.trackFreezeAuto
            prefs[Keys.GRAPHICS_QUALITY] = settings.graphicsQuality
            prefs[Keys.BACKGROUND_PROCESSING] = settings.backgroundProcessing
        }
    }

    // Accessibility Settings
    val accessibilitySettings: Flow<AccessibilitySettings> = dataStore.data.map { prefs ->
        AccessibilitySettings(
            fontSize = prefs[Keys.FONT_SIZE] ?: "Medium",
            highContrast = prefs[Keys.HIGH_CONTRAST] ?: false,
            hapticFeedback = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            voiceCommands = prefs[Keys.VOICE_COMMANDS] ?: false
        )
    }

    suspend fun updateAccessibilitySettings(settings: AccessibilitySettings) {
        dataStore.edit { prefs ->
            prefs[Keys.FONT_SIZE] = settings.fontSize
            prefs[Keys.HIGH_CONTRAST] = settings.highContrast
            prefs[Keys.HAPTIC_FEEDBACK] = settings.hapticFeedback
            prefs[Keys.VOICE_COMMANDS] = settings.voiceCommands
        }
    }

    // Collaboration Settings
    val collaborationSettings: Flow<CollaborationSettings> = dataStore.data.map { prefs ->
        CollaborationSettings(
            realTimeEnabled = prefs[Keys.REAL_TIME_COLLAB_ENABLED] ?: true,
            showCollaboratorCursors = prefs[Keys.SHOW_COLLABORATOR_CURSORS] ?: true,
            chatNotifications = prefs[Keys.CHAT_NOTIFICATIONS] ?: true
        )
    }

    suspend fun updateCollaborationSettings(settings: CollaborationSettings) {
        dataStore.edit { prefs ->
            prefs[Keys.REAL_TIME_COLLAB_ENABLED] = settings.realTimeEnabled
            prefs[Keys.SHOW_COLLABORATOR_CURSORS] = settings.showCollaboratorCursors
            prefs[Keys.CHAT_NOTIFICATIONS] = settings.chatNotifications
        }
    }

    // Reset all settings to default
    suspend fun resetToDefaults() {
        dataStore.edit { it.clear() }
    }
}

// Settings Data Classes

data class AudioSettings(
    val sampleRate: Int = 48000,
    val bufferSize: Int = 512,
    val audioDriver: String = "AAudio",
    val lowLatencyMode: Boolean = false,
    val metronomeVolume: Float = 0.7f,
    val metronomeSound: String = "Classic"
)

data class MidiSettings(
    val inputEnabled: Boolean = true,
    val deviceId: String = "",
    val velocityCurve: String = "Linear",
    val mpeEnabled: Boolean = false
)

data class DisplaySettings(
    val theme: String = "Dark",
    val projectViewMode: String = "Grid",
    val showPerformanceMetrics: Boolean = false,
    val waveformDetail: String = "Medium",
    val pianoRollHeight: Int = 24
)

data class RecordingSettings(
    val autoPunchIn: Boolean = false,
    val countInBars: Int = 1,
    val recordMonitor: Boolean = true,
    val autoQuantize: Boolean = false,
    val quantizeStrength: Float = 100f
)

data class CloudSettings(
    val autoSyncEnabled: Boolean = true,
    val syncOnWifiOnly: Boolean = true,
    val autoBackupEnabled: Boolean = true,
    val backupFrequency: String = "Daily",
    val maxBackupCount: Int = 10
)

data class VoiceSettings(
    val language: String = "en-US",
    val musicMode: Boolean = true,
    val autoPunctuation: Boolean = true,
    val voiceProfileEnabled: Boolean = true
)

data class PrivacySettings(
    val analyticsEnabled: Boolean = true,
    val crashReporting: Boolean = true,
    val anonymousUsageData: Boolean = true
)

data class WorkflowSettings(
    val autoSaveInterval: Int = 5,
    val undoHistorySize: Int = 50,
    val defaultTemplate: String = "Blank",
    val quickExportFormat: String = "WAV",
    val showTooltips: Boolean = true
)

data class PerformanceSettings(
    val cpuUsageLimit: Int = 80,
    val trackFreezeAuto: Boolean = false,
    val graphicsQuality: String = "High",
    val backgroundProcessing: Boolean = true
)

data class AccessibilitySettings(
    val fontSize: String = "Medium",
    val highContrast: Boolean = false,
    val hapticFeedback: Boolean = true,
    val voiceCommands: Boolean = false
)

data class CollaborationSettings(
    val realTimeEnabled: Boolean = true,
    val showCollaboratorCursors: Boolean = true,
    val chatNotifications: Boolean = true
)