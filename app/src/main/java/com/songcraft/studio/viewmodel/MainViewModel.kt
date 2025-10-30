// app/src/main/java/com/songcraft/studio/viewmodel/MainViewModel.kt
package com.songcraft.studio.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.songcraft.studio.data.model.*
import com.songcraft.studio.data.model.arrangement.TrackModel
import com.songcraft.studio.data.model.arrangement.TrackType
import com.songcraft.studio.repository.ProjectRepository
import com.songcraft.studio.repository.UserRepository
import com.songcraft.studio.service.AudioService
import com.songcraft.studio.service.CollaborationService
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class UiState(
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val successMessage: String? = null,
    val isPlaying: Boolean = false,
    val currentPositionTicks: Long = 0L,
    val currentBpm: Int = 120
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val userRepo = UserRepository(application)
    private val projectRepo = ProjectRepository(application)
    private val audioService = AudioService(viewModelScope)
    private val collabService = CollaborationService(viewModelScope)

    // UI State
    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    // User State
    private val _currentUser = MutableStateFlow<UserProfile?>(null)
    val currentUser: StateFlow<UserProfile?> = _currentUser.asStateFlow()

    private val _searchResults = MutableStateFlow<List<UserSearchResult>>(emptyList())
    val searchResults: StateFlow<List<UserSearchResult>> = _searchResults.asStateFlow()

    private val _connections = MutableStateFlow<List<UserProfile>>(emptyList())
    val connections: StateFlow<List<UserProfile>> = _connections.asStateFlow()

    private val _notifications = MutableStateFlow<List<NotificationItem>>(emptyList())
    val notifications: StateFlow<List<NotificationItem>> = _notifications.asStateFlow()

    // Project State
    private val _userProjects = MutableStateFlow<List<SongProject>>(emptyList())
    val userProjects: StateFlow<List<SongProject>> = _userProjects.asStateFlow()

    private val _selectedProject = MutableStateFlow<SongProject?>(null)
    val selectedProject: StateFlow<SongProject?> = _selectedProject.asStateFlow()

    private val _publicProjects = MutableStateFlow<List<PublicProjectInfo>>(emptyList())
    val publicProjects: StateFlow<List<PublicProjectInfo>> = _publicProjects.asStateFlow()

    // Selection state for bulk operations
    private val _selectedTrackIds = MutableStateFlow<Set<Int>>(emptySet())
    val selectedTrackIds: StateFlow<Set<Int>> = _selectedTrackIds.asStateFlow()

    init {
        loadCurrentUser()
        observePlaybackState()
    }

    private fun loadCurrentUser() {
        viewModelScope.launch {
            userRepo.getCurrentUserProfile().collect { profile ->
                _currentUser.value = profile
                profile?.let {
                    loadUserProjects(it.userId)
                    loadConnections()
                }
            }
        }
    }

    private fun observePlaybackState() {
        viewModelScope.launch {
            audioService.playbackState.collect { state ->
                _uiState.update {
                    it.copy(
                        isPlaying = state.isPlaying,
                        currentPositionTicks = state.currentPositionTicks,
                        currentBpm = state.currentBpm
                    )
                }
            }
        }
    }

    // Authentication
    fun signUp(email: String, password: String, displayName: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }

            val result = userRepo.signUp(email, password, displayName)

            _uiState.update {
                it.copy(
                    isLoading = false,
                    errorMessage = result.exceptionOrNull()?.message,
                    successMessage = if (result.isSuccess) "Account created successfully!" else null
                )
            }
        }
    }

    fun signIn(email: String, password: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }

            val result = userRepo.signIn(email, password)

            _uiState.update {
                it.copy(
                    isLoading = false,
                    errorMessage = result.exceptionOrNull()?.message,
                    successMessage = if (result.isSuccess) "Welcome back!" else null
                )
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            userRepo.signOut()
            _currentUser.value = null
            _userProjects.value = emptyList()
            _selectedProject.value = null
        }
    }

    // Profile Management
    fun updateProfile(
        displayName: String? = null,
        bio: String? = null,
        cloakMode: CloakMode? = null,
        searchableByEmail: Boolean? = null,
        searchableByName: Boolean? = null
    ) {
        viewModelScope.launch {
            val current = _currentUser.value ?: return@launch

            val updated = current.copy(
                displayName = displayName ?: current.displayName,
                bio = bio ?: current.bio,
                cloakMode = cloakMode ?: current.cloakMode,
                searchableByEmail = searchableByEmail ?: current.searchableByEmail,
                searchableByName = searchableByName ?: current.searchableByName,
                lastActive = System.currentTimeMillis()
            )

            val result = userRepo.updateProfile(updated)

            if (result.isSuccess) {
                showSuccess("Profile updated successfully")
            } else {
                showError(result.exceptionOrNull()?.message ?: "Update failed")
            }
        }
    }

    fun uploadProfilePicture(imageUri: Uri) {
        viewModelScope.launch {
            val current = _currentUser.value ?: return@launch
            _uiState.update { it.copy(isLoading = true) }

            val result = userRepo.uploadProfilePicture(current.userId, imageUri)

            if (result.isSuccess) {
                val updated = current.copy(profilePictureUrl = result.getOrNull())
                userRepo.updateProfile(updated)
                showSuccess("Profile picture updated!")
            } else {
                showError("Failed to upload image")
            }

            _uiState.update { it.copy(isLoading = false) }
        }
    }

    // User Search
    fun searchUsers(query: String) {
        if (query.isBlank()) {
            _searchResults.value = emptyList()
            return
        }

        viewModelScope.launch {
            val result = if (query.contains("@")) {
                userRepo.searchByEmail(query).map { listOfNotNull(it) }
            } else {
                userRepo.searchUsers(query)
            }

            if (result.isSuccess) {
                _searchResults.value = result.getOrNull() ?: emptyList()
            } else {
                showError("Search failed: ${result.exceptionOrNull()?.message}")
            }
        }
    }

    fun clearSearchResults() {
        _searchResults.value = emptyList()
    }

    // Connections
    private fun loadConnections() {
        viewModelScope.launch {
            userRepo.getConnections(ConnectionStatus.ACCEPTED).collect { users ->
                _connections.value = users
            }
        }
    }

    fun sendFriendRequest(userId: String) {
        viewModelScope.launch {
            val result = userRepo.sendFriendRequest(userId)

            if (result.isSuccess) {
                showSuccess("Friend request sent!")
            } else {
                showError("Failed to send request")
            }
        }
    }

    fun acceptFriendRequest(userId: String) {
        viewModelScope.launch {
            val result = userRepo.acceptFriendRequest(userId)

            if (result.isSuccess) {
                showSuccess("Friend request accepted!")
            } else {
                showError("Failed to accept request")
            }
        }
    }

    // Projects
    private fun loadUserProjects(userId: String) {
        viewModelScope.launch {
            projectRepo.getAllAccessibleProjects(userId).collect { projects ->
                _userProjects.value = projects
            }
        }
    }

    fun selectProject(projectId: String) {
        viewModelScope.launch {
            projectRepo.getProject(projectId).collect { project ->
                _selectedProject.value = project

                // Connect to collaboration if shared
                if (project?.visibility != ProjectVisibility.PRIVATE) {
                    collabService.connect(projectId)
                }
            }
        }
    }

    fun createProject(title: String, description: String = "") {
        viewModelScope.launch {
            val userId = _currentUser.value?.userId ?: return@launch

            val project = SongProject(
                title = title,
                description = description,
                ownerUserId = userId,
                visibility = ProjectVisibility.PRIVATE,
                arrangement = com.songcraft.studio.data.model.arrangement.ArrangementModel(
                    tracks = listOf(
                        TrackModel(1, "Kick Drum", TrackType.MIDI),
                        TrackModel(2, "Bass", TrackType.MIDI),
                        TrackModel(3, "Lead Vocal", TrackType.AUDIO)
                    )
                )
            )

            val result = projectRepo.createProject(project)

            if (result.isSuccess) {
                showSuccess("Project '$title' created!")
                selectProject(project.projectId)
            } else {
                showError("Failed to create project")
            }
        }
    }

    fun updateProjectVisibility(projectId: String, visibility: ProjectVisibility) {
        viewModelScope.launch {
            val project = _selectedProject.value ?: return@launch

            val updated = project.copy(visibility = visibility)
            val result = projectRepo.updateProject(updated)

            if (result.isSuccess) {
                if (visibility == ProjectVisibility.PUBLIC) {
                    projectRepo.publishProject(updated)
                    showSuccess("Project published publicly!")
                } else if (project.visibility == ProjectVisibility.PUBLIC) {
                    projectRepo.unpublishProject(projectId)
                    showSuccess("Project unpublished")
                } else {
                    showSuccess("Visibility updated")
                }
            } else {
                showError("Failed to update visibility")
            }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            val project = _userProjects.value.find { it.projectId == projectId } ?: return@launch

            val result = projectRepo.deleteProject(project)

            if (result.isSuccess) {
                showSuccess("Project deleted")
                if (_selectedProject.value?.projectId == projectId) {
                    _selectedProject.value = null
                }
            } else {
                showError("Failed to delete project")
            }
        }
    }

    // Public Projects Feed
    fun loadPublicProjects() {
        viewModelScope.launch {
            projectRepo.getPublicProjects().collect { projects ->
                _publicProjects.value = projects
            }
        }
    }

    fun likeProject(projectId: String) {
        viewModelScope.launch {
            val userId = _currentUser.value?.userId ?: return@launch
            val result = projectRepo.likeProject(projectId, userId)

            if (result.isSuccess) {
                showSuccess("Project liked!")
            } else {
                showError("Failed to like project")
            }
        }
    }

    fun unlikeProject(projectId: String) {
        viewModelScope.launch {
            val userId = _currentUser.value?.userId ?: return@launch
            val result = projectRepo.unlikeProject(projectId, userId)

            if (result.isSuccess) {
                showSuccess("Project unliked")
            }
        }
    }

    // Track Management
    fun addTrack(name: String, type: TrackType) {
        viewModelScope.launch {
            val project = _selectedProject.value ?: return@launch
            val newTrackId = (project.arrangement.tracks.maxOfOrNull { it.trackId } ?: 0) + 1

            val newTrack = TrackModel(
                trackId = newTrackId,
                name = name,
                type = type,
                color = ColorCode.entries.random()
            )

            val updated = project.copy(
                arrangement = project.arrangement.copy(
                    tracks = project.arrangement.tracks + newTrack
                )
            )

            projectRepo.updateProject(updated)
            showSuccess("Track '$name' added")
        }
    }

    fun removeTrack(trackId: Int) {
        viewModelScope.launch {
            val project = _selectedProject.value ?: return@launch

            val updated = project.copy(
                arrangement = project.arrangement.copy(
                    tracks = project.arrangement.tracks.filter { it.trackId != trackId }
                )
            )

            projectRepo.updateProject(updated)
            showSuccess("Track removed")
        }
    }

    fun updateTrackVolume(trackId: Int, volumeDb: Float) {
        updateTrack(trackId) { it.copy(volumeDb = volumeDb.coerceIn(-60f, 6f)) }
    }

    fun updateTrackPan(trackId: Int, pan: Float) {
        updateTrack(trackId) { it.copy(pan = pan.coerceIn(-1f, 1f)) }
    }

    fun toggleMuteSolo(trackId: Int, mute: Boolean, solo: Boolean) {
        updateTrack(trackId) { it.copy(isMuted = mute, isSoloed = solo) }
    }

    private fun updateTrack(trackId: Int, transform: (TrackModel) -> TrackModel) {
        viewModelScope.launch {
            val project = _selectedProject.value ?: return@launch

            val updated = project.copy(
                arrangement = project.arrangement.copy(
                    tracks = project.arrangement.tracks.map { track ->
                        if (track.trackId == trackId) transform(track) else track
                    }
                )
            )

            projectRepo.updateProject(updated)
        }
    }

    // Range Selection for Bulk Operations
    fun toggleTrackSelection(trackId: Int) {
        _selectedTrackIds.update { current ->
            if (current.contains(trackId)) {
                current - trackId
            } else {
                current + trackId
            }
        }
    }

    fun handleRangeSelection(clickedTrackId: Int, allTrackIdsInOrder: List<Int>) {
        val currentSelection = _selectedTrackIds.value

        if (currentSelection.isEmpty()) {
            // Start selection
            _selectedTrackIds.value = setOf(clickedTrackId)
            showSuccess("Range selection started. Long-press another track to complete.")
        } else if (currentSelection.size == 1) {
            // Complete range selection
            val startId = currentSelection.first()
            val startIndex = allTrackIdsInOrder.indexOf(startId)
            val endIndex = allTrackIdsInOrder.indexOf(clickedTrackId)

            if (startIndex != -1 && endIndex != -1) {
                val range = if (startIndex <= endIndex) {
                    allTrackIdsInOrder.subList(startIndex, endIndex + 1)
                } else {
                    allTrackIdsInOrder.subList(endIndex, startIndex + 1)
                }

                _selectedTrackIds.value = range.toSet()
                showSuccess("${range.size} tracks selected")
            }
        }
    }

    fun clearSelection() {
        _selectedTrackIds.value = emptySet()
    }

    fun bulkEditTracks(newTag: String) {
        viewModelScope.launch {
            val project = _selectedProject.value ?: return@launch
            val selectedIds = _selectedTrackIds.value

            if (selectedIds.isEmpty()) return@launch

            val updated = project.copy(
                arrangement = project.arrangement.copy(
                    tracks = project.arrangement.tracks.map { track ->
                        if (selectedIds.contains(track.trackId)) {
                            track.copy(
                                name = "${track.name} [$newTag]",
                                color = ColorCode.entries.random()
                            )
                        } else {
                            track
                        }
                    }
                )
            )

            projectRepo.updateProject(updated)
            clearSelection()
            showSuccess("Bulk edit applied to ${selectedIds.size} tracks")
        }
    }

    // Transport Controls
    fun play() {
        if (_selectedProject.value == null) {
            showError("No project loaded")
            return
        }
        audioService.play()
    }

    fun pause() {
        audioService.pause()
    }

    fun seek(ticks: Long) {
        audioService.seek(ticks)
    }

    fun toggleRecording() {
        viewModelScope.launch {
            val project = _selectedProject.value ?: return@launch

            if (project.isRecording) {
                audioService.stopRecording()
                val updated = project.copy(isRecording = false)
                projectRepo.updateProject(updated)
                showSuccess("Recording stopped")
            } else {
                audioService.startRecording()
                val updated = project.copy(isRecording = true)
                projectRepo.updateProject(updated)
                showSuccess("Recording started")
            }
        }
    }

    // Collaboration
    fun inviteCollaborator(email: String, role: CollaboratorRole, message: String) {
        viewModelScope.launch {
            val project = _selectedProject.value ?: return@launch

            val result = projectRepo.inviteCollaborator(
                projectId = project.projectId,
                email = email,
                role = role,
                message = message
            )

            if (result.isSuccess) {
                showSuccess("Invitation sent to $email")
            } else {
                showError("Failed to send invitation")
            }
        }
    }

    // Helper Methods
    private fun showSuccess(message: String) {
        _uiState.update { it.copy(successMessage = message) }
        viewModelScope.launch {
            kotlinx.coroutines.delay(3000)
            _uiState.update { it.copy(successMessage = null) }
        }
    }

    private fun showError(message: String) {
        _uiState.update { it.copy(errorMessage = message) }
        viewModelScope.launch {
            kotlinx.coroutines.delay(3000)
            _uiState.update { it.copy(errorMessage = null) }
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(errorMessage = null, successMessage = null) }
    }
}

// Factory for ViewModel creation
class MainViewModelFactory(private val application: Application) : androidx.lifecycle.ViewModelProvider.Factory {
    override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(MainViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return MainViewModel(application) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}