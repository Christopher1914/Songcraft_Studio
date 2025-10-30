// app/src/main/java/com/songcraft/studio/repository/UserRepository.kt
package com.songcraft.studio.repository

import android.content.Context
import android.net.Uri
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import com.songcraft.studio.data.local.AppDatabase
import com.songcraft.studio.data.model.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import java.io.File
import java.util.UUID

class UserRepository(context: Context) {
    private val database = AppDatabase.getDatabase(context)
    private val userDao = database.userDao()
    private val auth = FirebaseAuth.getInstance()
    private val firestore = FirebaseFirestore.getInstance()
    private val storage = FirebaseStorage.getInstance()

    // Current user
    fun getCurrentUserId(): String? = auth.currentUser?.uid
    fun getCurrentUserEmail(): String? = auth.currentUser?.email

    fun getCurrentUserProfile(): Flow<UserProfile?> {
        val userId = getCurrentUserId() ?: return kotlinx.coroutines.flow.flowOf(null)
        return userDao.getUserProfile(userId)
    }

    // Authentication
    suspend fun signUp(email: String, password: String, displayName: String): Result<UserProfile> {
        return try {
            val result = auth.createUserWithEmailAndPassword(email, password).await()
            val userId = result.user?.uid ?: throw Exception("User ID is null")

            val profile = UserProfile(
                userId = userId,
                email = email,
                displayName = displayName
            )

            // Save to Firestore for sync
            firestore.collection("users").document(userId).set(profile).await()

            // Save locally
            userDao.insertUser(profile)

            Result.success(profile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun signIn(email: String, password: String): Result<UserProfile> {
        return try {
            val result = auth.signInWithEmailAndPassword(email, password).await()
            val userId = result.user?.uid ?: throw Exception("User ID is null")

            // Fetch from Firestore
            val doc = firestore.collection("users").document(userId).get().await()
            val profile = doc.toObject(UserProfile::class.java)
                ?: throw Exception("Profile not found")

            // Save locally
            userDao.insertUser(profile)

            Result.success(profile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun signOut() {
        auth.signOut()
    }

    // Profile management
    suspend fun updateProfile(profile: UserProfile): Result<Unit> {
        return try {
            firestore.collection("users").document(profile.userId).set(profile).await()
            userDao.updateUser(profile)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun uploadProfilePicture(userId: String, imageUri: Uri): Result<String> {
        return try {
            val ref = storage.reference.child("profile_pictures/$userId/${UUID.randomUUID()}.jpg")
            ref.putFile(imageUri).await()
            val downloadUrl = ref.downloadUrl.await().toString()
            Result.success(downloadUrl)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Search with privacy awareness
    suspend fun searchUsers(query: String): Result<List<UserSearchResult>> {
        val currentUserId = getCurrentUserId() ?: return Result.failure(Exception("Not logged in"))

        return try {
            // Search locally first
            val localResults = userDao.searchUsers(query, currentUserId)

            // Then search Firestore for fresh data
            val firestoreResults = firestore.collection("users")
                .whereGreaterThanOrEqualTo("displayName", query)
                .whereLessThanOrEqualTo("displayName", query + "\uf8ff")
                .limit(50)
                .get()
                .await()
                .toObjects(UserProfile::class.java)

            // Filter by privacy settings and convert to search results
            val results = firestoreResults
                .filter { it.userId != currentUserId }
                .filter { profile ->
                    when {
                        query.contains("@") -> profile.cloakMode.canBeSearchedByEmail() && profile.searchableByEmail
                        else -> profile.cloakMode.canBeSearchedByName() && profile.searchableByName
                    }
                }
                .map { profile ->
                    val connection = userDao.getConnection(currentUserId, profile.userId)
                    UserSearchResult(
                        userId = profile.userId,
                        email = profile.email,
                        displayName = profile.displayName,
                        bio = profile.bio,
                        profilePictureUrl = profile.profilePictureUrl,
                        isOnline = profile.cloakMode.showsOnlineStatus() &&
                                (System.currentTimeMillis() - profile.lastActive < 5 * 60 * 1000),
                        connectionStatus = connection?.status,
                        mutualCollaborations = 0, // TODO: Calculate
                        canSendRequest = profile.cloakMode.canReceiveFriendRequests()
                    )
                }

            Result.success(results)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun searchByEmail(email: String): Result<UserSearchResult?> {
        val currentUserId = getCurrentUserId() ?: return Result.failure(Exception("Not logged in"))

        return try {
            val profile = userDao.searchByEmail(email, currentUserId)
                ?: firestore.collection("users")
                    .whereEqualTo("email", email)
                    .limit(1)
                    .get()
                    .await()
                    .toObjects(UserProfile::class.java)
                    .firstOrNull()

            if (profile == null || !profile.cloakMode.canBeSearchedByEmail()) {
                return Result.success(null)
            }

            val connection = userDao.getConnection(currentUserId, profile.userId)
            val result = UserSearchResult(
                userId = profile.userId,
                email = profile.email,
                displayName = profile.displayName,
                bio = profile.bio,
                profilePictureUrl = profile.profilePictureUrl,
                isOnline = profile.cloakMode.showsOnlineStatus() &&
                        (System.currentTimeMillis() - profile.lastActive < 5 * 60 * 1000),
                connectionStatus = connection?.status,
                mutualCollaborations = 0,
                canSendRequest = profile.cloakMode.canReceiveFriendRequests()
            )

            Result.success(result)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Connections
    suspend fun sendFriendRequest(toUserId: String): Result<Unit> {
        val fromUserId = getCurrentUserId() ?: return Result.failure(Exception("Not logged in"))

        return try {
            val connection = UserConnection(
                userId = fromUserId,
                connectedUserId = toUserId,
                status = ConnectionStatus.PENDING_OUTGOING
            )
            userDao.insertConnection(connection)

            // Create reverse connection
            val reverseConnection = UserConnection(
                userId = toUserId,
                connectedUserId = fromUserId,
                status = ConnectionStatus.PENDING_INCOMING
            )
            userDao.insertConnection(reverseConnection)

            // Sync to Firestore
            firestore.collection("connections").document("${fromUserId}_${toUserId}")
                .set(connection).await()

            // Create notification
            val notification = NotificationItem(
                userId = toUserId,
                type = NotificationType.FRIEND_REQUEST,
                title = "New Friend Request",
                message = "Someone wants to connect with you",
                actionUserId = fromUserId
            )
            database.notificationDao().insertNotification(notification)

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun acceptFriendRequest(fromUserId: String): Result<Unit> {
        val toUserId = getCurrentUserId() ?: return Result.failure(Exception("Not logged in"))

        return try {
            // Update both connections to ACCEPTED
            val connection = userDao.getConnection(toUserId, fromUserId)
                ?: throw Exception("Connection not found")

            userDao.insertConnection(connection.copy(status = ConnectionStatus.ACCEPTED))

            val reverseConnection = userDao.getConnection(fromUserId, toUserId)
                ?: throw Exception("Reverse connection not found")

            userDao.insertConnection(reverseConnection.copy(status = ConnectionStatus.ACCEPTED))

            // Sync to Firestore
            firestore.collection("connections").document("${toUserId}_${fromUserId}")
                .update("status", "ACCEPTED").await()
            firestore.collection("connections").document("${fromUserId}_${toUserId}")
                .update("status", "ACCEPTED").await()

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun getConnections(status: ConnectionStatus): Flow<List<UserProfile>> {
        val userId = getCurrentUserId() ?: return kotlinx.coroutines.flow.flowOf(emptyList())
        return userDao.getConnections(userId, status)
    }
}

// app/src/main/java/com/songcraft/studio/repository/ProjectRepository.kt
package com.songcraft.studio.repository

import android.content.Context
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import com.google.gson.Gson
import com.songcraft.studio.data.local.AppDatabase
import com.songcraft.studio.data.model.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await

class ProjectRepository(context: Context) {
    private val database = AppDatabase.getDatabase(context)
    private val projectDao = database.projectDao()
    private val socialDao = database.socialDao()
    private val firestore = FirebaseFirestore.getInstance()
    private val storage = FirebaseStorage.getInstance()
    private val gson = Gson()

    // Projects
    fun getUserProjects(userId: String): Flow<List<SongProject>> {
        return projectDao.getUserProjects(userId)
    }

    fun getAllAccessibleProjects(userId: String): Flow<List<SongProject>> {
        return projectDao.getAllAccessibleProjects(userId)
    }

    fun getProject(projectId: String): Flow<SongProject?> {
        return projectDao.getProject(projectId)
    }

    suspend fun createProject(project: SongProject): Result<SongProject> {
        return try {
            // Save locally
            projectDao.insertProject(project)

            // Sync to Firestore if shared
            if (project.visibility != ProjectVisibility.PRIVATE) {
                firestore.collection("projects").document(project.projectId).set(project).await()
            }

            Result.success(project)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateProject(project: SongProject): Result<Unit> {
        return try {
            val updatedProject = project.copy(dateModified = System.currentTimeMillis())
            projectDao.updateProject(updatedProject)

            // Sync to Firestore if shared
            if (updatedProject.visibility != ProjectVisibility.PRIVATE) {
                firestore.collection("projects").document(updatedProject.projectId)
                    .set(updatedProject).await()
            }

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteProject(project: SongProject): Result<Unit> {
        return try {
            projectDao.deleteProject(project)

            // Delete from Firestore
            firestore.collection("projects").document(project.projectId).delete().await()

            // Delete public info if exists
            if (project.visibility == ProjectVisibility.PUBLIC) {
                firestore.collection("public_projects").document(project.projectId).delete().await()
            }

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Public projects
    fun getPublicProjects(): Flow<List<PublicProjectInfo>> {
        return projectDao.getPublicProjects()
    }

    suspend fun publishProject(project: SongProject): Result<Unit> {
        return try {
            val publicInfo = PublicProjectInfo(
                projectId = project.projectId,
                title = project.title,
                description = project.description,
                ownerUserId = project.ownerUserId,
                ownerDisplayName = "", // Fetch from user profile
                coverArtUrl = project.coverArtUrl,
                genre = project.genre,
                tags = project.tags,
                trackCount = project.arrangement.tracks.size,
                duration = project.duration,
                isExplicit = project.isExplicit
            )

            projectDao.insertPublicProject(publicInfo)
            firestore.collection("public_projects").document(project.projectId)
                .set(publicInfo).await()

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun unpublishProject(projectId: String): Result<Unit> {
        return try {
            val publicInfo = projectDao.getProjectOnce(projectId)
                ?: throw Exception("Project not found")

            firestore.collection("public_projects").document(projectId).delete().await()

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Collaboration
    suspend fun inviteCollaborator(
        projectId: String,
        email: String,
        role: CollaboratorRole,
        message: String
    ): Result<Unit> {
        return try {
            val project = projectDao.getProjectOnce(projectId)
                ?: throw Exception("Project not found")

            val invitation = ProjectInvitation(
                projectId = projectId,
                projectTitle = project.title,
                fromUserId = project.ownerUserId,
                fromUserName = "", // Fetch from user profile
                toEmail = email,
                role = role,
                message = message
            )

            projectDao.insertInvitation(invitation)
            firestore.collection("invitations").document(invitation.invitationId)
                .set(invitation).await()

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun getPendingInvitations(email: String): Flow<List<ProjectInvitation>> {
        return projectDao.getPendingInvitations(email)
    }

    // Social features
    suspend fun likeProject(projectId: String, userId: String): Result<Unit> {
        return try {
            val like = ProjectLike(projectId = projectId, userId = userId)
            socialDao.insertLike(like)

            // Update like count
            val count = socialDao.getLikeCount(projectId)
            firestore.collection("public_projects").document(projectId)
                .update("likeCount", count).await()

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun unlikeProject(projectId: String, userId: String): Result<Unit> {
        return try {
            val like = socialDao.getUserLike(projectId, userId)
                ?: throw Exception("Like not found")

            socialDao.deleteLike(like)

            val count = socialDao.getLikeCount(projectId)
            firestore.collection("public_projects").document(projectId)
                .update("likeCount", count).await()

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun getProjectComments(projectId: String): Flow<List<ProjectComment>> {
        return socialDao.getProjectComments(projectId)
    }

    suspend fun addComment(projectId: String, userId: String, comment: String): Result<Unit> {
        return try {
            val commentObj = ProjectComment(
                projectId = projectId,
                userId = userId,
                userName = "", // Fetch from profile
                userProfilePic = null,
                comment = comment
            )

            socialDao.insertComment(commentObj)
            firestore.collection("comments").document(commentObj.commentId)
                .set(commentObj).await()

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}