// app/src/main/java/com/songcraft/studio/service/AudioService.kt
package com.songcraft.studio.service

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.random.Random

data class PlaybackState(
    val isPlaying: Boolean = false,
    val currentPositionTicks: Long = 0L,
    val currentBpm: Int = 120
)

/**
 * Audio service - In production, this would use Oboe/AAudio for real-time audio
 * Currently provides simulation for demonstration
 */
class AudioService(private val scope: CoroutineScope) {

    private val _playbackState = MutableStateFlow(PlaybackState())
    val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    private val _realTimeTrackMixerState = MutableStateFlow<Map<Int, Float>>(emptyMap())
    val realTimeTrackMixerState: StateFlow<Map<Int, Float>> = _realTimeTrackMixerState.asStateFlow()

    private var playbackJob: Job? = null
    private var meteringJob: Job? = null

    private val ticksPerQuarterNote = 1920L
    private val tickIntervalMs = 10L

    init {
        startMetering()
    }

    fun play() {
        if (_playbackState.value.isPlaying) return

        _playbackState.value = _playbackState.value.copy(isPlaying = true)

        playbackJob?.cancel()
        playbackJob = scope.launch {
            var currentTicks = _playbackState.value.currentPositionTicks
            val bpm = _playbackState.value.currentBpm

            while (isActive && _playbackState.value.isPlaying) {
                val ticksAdvance = ((bpm / 60.0) * ticksPerQuarterNote * (tickIntervalMs / 1000.0)).toLong()
                currentTicks += ticksAdvance

                _playbackState.value = _playbackState.value.copy(currentPositionTicks = currentTicks)

                delay(tickIntervalMs)

                // Loop after 16 bars
                if (currentTicks > 7680L * 16) {
                    currentTicks = 0L
                    _playbackState.value = _playbackState.value.copy(currentPositionTicks = 0L)
                }
            }
        }
    }

    fun pause() {
        playbackJob?.cancel()
        _playbackState.value = _playbackState.value.copy(isPlaying = false)
    }

    fun seek(ticks: Long) {
        _playbackState.value = _playbackState.value.copy(currentPositionTicks = ticks.coerceAtLeast(0L))
    }

    fun updateBpm(newBpm: Int) {
        _playbackState.value = _playbackState.value.copy(currentBpm = newBpm)
    }

    fun startRecording() {
        // TODO: Implement real audio recording
    }

    fun stopRecording() {
        // TODO: Implement stop recording and save clip
    }

    private fun startMetering() {
        meteringJob?.cancel()
        meteringJob = scope.launch {
            while (isActive) {
                // Simulate real-time metering for 10 tracks
                val meterData = (1..10).associate { trackId ->
                    trackId to Random.nextFloat() * 0.85f
                }
                _realTimeTrackMixerState.value = meterData
                delay(100L)
            }
        }
    }

    fun configureDriver(driver: String, bufferSize: Int, sampleRate: Int) {
        // TODO: Configure actual audio driver
        // In production: Use Oboe library for Android native audio
    }
}

// app/src/main/java/com/songcraft/studio/service/CollaborationService.kt
package com.songcraft.studio.service

import com.google.firebase.database.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

data class CollaborationUpdate(
    val updateId: String = UUID.randomUUID().toString(),
    val projectId: String,
    val userId: String,
    val userName: String,
    val type: UpdateType,
    val trackId: Int? = null,
    val description: String,
    val timestamp: Long = System.currentTimeMillis()
)

enum class UpdateType {
    TRACK_ADDED,
    TRACK_REMOVED,
    TRACK_MODIFIED,
    NOTE_ADDED,
    NOTE_REMOVED,
    NOTE_MODIFIED,
    EFFECT_ADDED,
    EFFECT_REMOVED,
    MARKER_ADDED,
    PROJECT_SETTINGS_CHANGED
}

/**
 * Real-time collaboration service using Firebase Realtime Database
 */
class CollaborationService(private val scope: CoroutineScope) {

    private val database = FirebaseDatabase.getInstance()
    private var currentProjectRef: DatabaseReference? = null
    private var presenceRef: DatabaseReference? = null

    private val _collaborators = MutableStateFlow<List<String>>(emptyList())
    val collaborators: StateFlow<List<String>> = _collaborators.asStateFlow()

    private val _remoteTrackChanges = MutableStateFlow<Map<Int, String>>(emptyMap())
    val remoteTrackChanges: StateFlow<Map<Int, String>> = _remoteTrackChanges.asStateFlow()

    private val _collaborationUpdates = MutableStateFlow<CollaborationUpdate?>(null)
    val collaborationUpdates: StateFlow<CollaborationUpdate?> = _collaborationUpdates.asStateFlow()

    private var updateListener: ChildEventListener? = null

    fun connect(projectId: String, userId: String, userName: String) {
        disconnect()

        currentProjectRef = database.getReference("projects/$projectId")
        presenceRef = database.getReference("presence/$projectId/$userId")

        // Set user presence
        presenceRef?.setValue(mapOf(
            "userId" to userId,
            "userName" to userName,
            "timestamp" to ServerValue.TIMESTAMP,
            "online" to true
        ))

        // Auto-remove presence on disconnect
        presenceRef?.onDisconnect()?.removeValue()

        // Listen for collaborators
        currentProjectRef?.child("collaborators")?.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val users = mutableListOf<String>()
                snapshot.children.forEach { child ->
                    val userName = child.child("userName").getValue(String::class.java)
                    userName?.let { users.add(it) }
                }
                _collaborators.value = users
            }

            override fun onCancelled(error: DatabaseError) {
                // Handle error
            }
        })

        // Listen for updates
        updateListener = object : ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                parseUpdate(snapshot)
            }

            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) {
                parseUpdate(snapshot)
            }

            override fun onChildRemoved(snapshot: DataSnapshot) {}
            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) {}
            override fun onCancelled(error: DatabaseError) {}
        }

        currentProjectRef?.child("updates")?.addChildEventListener(updateListener!!)
    }

    private fun parseUpdate(snapshot: DataSnapshot) {
        scope.launch {
            try {
                val update = snapshot.getValue(CollaborationUpdate::class.java) ?: return@launch

                _collaborationUpdates.value = update

                // Show temporary indicator on affected track
                update.trackId?.let { trackId ->
                    _remoteTrackChanges.value = _remoteTrackChanges.value + (trackId to "${update.userName}: ${update.description}")

                    kotlinx.coroutines.delay(2000L)
                    _remoteTrackChanges.value = _remoteTrackChanges.value - trackId
                }
            } catch (e: Exception) {
                // Handle parsing error
            }
        }
    }

    fun sendUpdate(
        projectId: String,
        userId: String,
        userName: String,
        type: UpdateType,
        trackId: Int? = null,
        description: String
    ) {
        val update = CollaborationUpdate(
            projectId = projectId,
            userId = userId,
            userName = userName,
            type = type,
            trackId = trackId,
            description = description
        )

        currentProjectRef?.child("updates")?.push()?.setValue(update)
    }

    fun disconnect() {
        presenceRef?.removeValue()
        updateListener?.let { currentProjectRef?.child("updates")?.removeEventListener(it) }
        currentProjectRef = null
        presenceRef = null
        _collaborators.value = emptyList()
        _remoteTrackChanges.value = emptyMap()
    }
}

// app/src/main/java/com/songcraft/studio/service/NotificationService.kt
package com.songcraft.studio.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.songcraft.studio.MainActivity
import com.songcraft.studio.R

class NotificationService(private val context: Context) {

    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    companion object {
        private const val CHANNEL_ID = "songcraft_notifications"
        private const val CHANNEL_NAME = "SongCraft Notifications"
    }

    init {
        createNotificationChannel()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notifications for collaboration and activity"
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    fun showNotification(
        title: String,
        message: String,
        notificationId: Int = System.currentTimeMillis().toInt()
    ) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification) // You'll need to add this icon
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        notificationManager.notify(notificationId, notification)
    }
}