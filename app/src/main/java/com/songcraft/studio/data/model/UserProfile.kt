// app/src/main/java/com/songcraft/studio/data/model/UserProfile.kt
package com.songcraft.studio.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

/**
 * User profile with enhanced privacy and social features
 */
@Entity(tableName = "user_profiles")
data class UserProfile(
    @PrimaryKey
    val userId: String = UUID.randomUUID().toString(),
    val email: String,
    val displayName: String,
    val bio: String = "",
    val profilePictureUrl: String? = null,
    val profilePictureLocalPath: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val lastActive: Long = System.currentTimeMillis(),

    // Privacy Settings
    val cloakMode: CloakMode = CloakMode.VISIBLE,
    val searchableByEmail: Boolean = true,
    val searchableByName: Boolean = true,
    val allowFriendRequests: Boolean = true,
    val showOnlineStatus: Boolean = true,

    // Stats
    val projectCount: Int = 0,
    val collaborationCount: Int = 0,
    val publicProjectCount: Int = 0
)

/**
 * Enhanced Cloak Mode with granular privacy levels
 */
enum class CloakMode(val displayName: String, val description: String) {
    VISIBLE(
        "Visible",
        "Fully visible. Anyone can find and message you."
    ),
    SEARCHABLE_ONLY(
        "Searchable Only",
        "Visible in search but no friend requests. Only collaborators can message."
    ),
    COLLABORATORS_ONLY(
        "Collaborators Only",
        "Only visible to active collaborators. Cannot be searched."
    ),
    GHOST(
        "Ghost Mode",
        "Completely invisible. All social features disabled."
    );

    fun canBeSearchedByEmail(): Boolean = when (this) {
        VISIBLE, SEARCHABLE_ONLY -> true
        COLLABORATORS_ONLY, GHOST -> false
    }

    fun canBeSearchedByName(): Boolean = when (this) {
        VISIBLE, SEARCHABLE_ONLY -> true
        COLLABORATORS_ONLY, GHOST -> false
    }

    fun canReceiveFriendRequests(): Boolean = when (this) {
        VISIBLE -> true
        SEARCHABLE_ONLY, COLLABORATORS_ONLY, GHOST -> false
    }

    fun showsOnlineStatus(): Boolean = when (this) {
        VISIBLE, SEARCHABLE_ONLY -> true
        COLLABORATORS_ONLY, GHOST -> false
    }
}

/**
 * Friend/Collaborator relationship
 */
@Entity(
    tableName = "connections",
    primaryKeys = ["userId", "connectedUserId"]
)
data class UserConnection(
    val userId: String,
    val connectedUserId: String,
    val status: ConnectionStatus,
    val connectedAt: Long = System.currentTimeMillis(),
    val lastInteraction: Long = System.currentTimeMillis()
)

enum class ConnectionStatus {
    PENDING_OUTGOING,  // I sent the request
    PENDING_INCOMING,  // They sent the request
    ACCEPTED,          // We're connected
    BLOCKED            // Blocked user
}

/**
 * Search result with privacy-aware data
 */
data class UserSearchResult(
    val userId: String,
    val email: String,
    val displayName: String,
    val bio: String,
    val profilePictureUrl: String?,
    val isOnline: Boolean,
    val connectionStatus: ConnectionStatus?,
    val mutualCollaborations: Int,
    val canSendRequest: Boolean
)

/**
 * Project visibility settings
 */
enum class ProjectVisibility(val displayName: String, val description: String) {
    PRIVATE(
        "Private",
        "Only you can see this project"
    ),
    COLLABORATORS(
        "Collaborators Only",
        "Only invited collaborators can view"
    ),
    PUBLIC(
        "Public",
        "Anyone can discover and listen to this project"
    );

    fun isPublic() = this == PUBLIC
    fun allowsCollaboration() = this != PRIVATE
}

/**
 * Public project feed item
 */
@Entity(tableName = "public_projects")
data class PublicProjectInfo(
    @PrimaryKey
    val projectId: String,
    val title: String,
    val description: String = "",
    val ownerUserId: String,
    val ownerDisplayName: String,
    val ownerProfilePic: String? = null,
    val coverArtUrl: String? = null,
    val genre: String? = null,
    val tags: List<String> = emptyList(),
    val trackCount: Int = 0,
    val duration: Long = 0, // in milliseconds
    val publishedAt: Long = System.currentTimeMillis(),
    val playCount: Int = 0,
    val likeCount: Int = 0,
    val commentCount: Int = 0,
    val isExplicit: Boolean = false
)

/**
 * Activity/Notification
 */
@Entity(tableName = "notifications")
data class NotificationItem(
    @PrimaryKey
    val notificationId: String = UUID.randomUUID().toString(),
    val userId: String, // recipient
    val type: NotificationType,
    val title: String,
    val message: String,
    val actionUserId: String? = null, // who caused this notification
    val actionUserName: String? = null,
    val projectId: String? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val isRead: Boolean = false,
    val actionUrl: String? = null
)

enum class NotificationType {
    FRIEND_REQUEST,
    FRIEND_ACCEPTED,
    COLLABORATION_INVITE,
    PROJECT_SHARED,
    PROJECT_COMMENT,
    PROJECT_LIKE,
    MENTION,
    SYSTEM
}