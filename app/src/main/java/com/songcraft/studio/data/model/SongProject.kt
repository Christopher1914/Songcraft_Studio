// app/src/main/java/com/songcraft/studio/data/model/SongProject.kt
package com.songcraft.studio.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverters
import com.songcraft.studio.data.local.Converters
import com.songcraft.studio.data.model.arrangement.ArrangementModel
import com.songcraft.studio.data.model.settings.ProjectSettings
import java.util.UUID

/**
 * Main project entity with enhanced collaboration and visibility
 */
@Entity(tableName = "projects")
@TypeConverters(Converters::class)
data class SongProject(
    @PrimaryKey
    val projectId: String = UUID.randomUUID().toString(),
    val title: String,
    val description: String = "",
    val ownerUserId: String,
    val dateCreated: Long = System.currentTimeMillis(),
    val dateModified: Long = System.currentTimeMillis(),

    // Core project data
    val arrangement: ArrangementModel = ArrangementModel(),
    val projectSettings: ProjectSettings = ProjectSettings(),
    val masterBus: MasterBus = MasterBus(),

    // State
    val isRecording: Boolean = false,
    val lastSavedRevisionId: String? = null,

    // Collaboration
    val visibility: ProjectVisibility = ProjectVisibility.PRIVATE,
    val collaborators: List<String> = emptyList(), // User IDs with edit access
    val viewers: List<String> = emptyList(), // User IDs with view-only access
    val pendingInvites: List<String> = emptyList(), // Email addresses

    // Public project metadata (only used if visibility = PUBLIC)
    val genre: String? = null,
    val tags: List<String> = emptyList(),
    val coverArtUrl: String? = null,
    val isExplicit: Boolean = false,
    val allowComments: Boolean = true,
    val allowDownload: Boolean = false,

    // Revisions
    val revisions: List<ProjectRevision> = emptyList(),

    // Stats
    val playCount: Int = 0,
    val likeCount: Int = 0,
    val duration: Long = 0 // milliseconds
)

data class ProjectRevision(
    val revisionId: String = UUID.randomUUID().toString(),
    val timestamp: Long = System.currentTimeMillis(),
    val message: String,
    val userId: String,
    val userName: String,
    val projectStateJson: String // Serialized snapshot
)

data class MasterBus(
    val volumeDb: Float = 0.0f,
    val effectChain: EffectChain = EffectChain()
)

enum class ColorCode(val hex: String) {
    RED("#F44336"),
    BLUE("#2196F3"),
    GREEN("#4CAF50"),
    YELLOW("#FFEB3B"),
    PURPLE("#9C27B0"),
    ORANGE("#FF9800"),
    CYAN("#00BCD4"),
    PINK("#E91E63"),
    INDIGO("#3F51B5"),
    TEAL("#009688"),
    LIME("#CDDC39"),
    GRAY("#9E9E9E");

    companion object {
        fun fromHex(hex: String): ColorCode? = entries.find { it.hex == hex }
        fun random(): ColorCode = entries.random()
    }
}

/**
 * Project invitation
 */
@Entity(tableName = "project_invitations")
data class ProjectInvitation(
    @PrimaryKey
    val invitationId: String = UUID.randomUUID().toString(),
    val projectId: String,
    val projectTitle: String,
    val fromUserId: String,
    val fromUserName: String,
    val toEmail: String,
    val role: CollaboratorRole,
    val message: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val status: InvitationStatus = InvitationStatus.PENDING
)

enum class CollaboratorRole {
    OWNER,
    EDITOR,    // Can edit everything
    VIEWER     // Read-only access
}

enum class InvitationStatus {
    PENDING,
    ACCEPTED,
    DECLINED,
    EXPIRED
}

/**
 * Project like/favorite
 */
@Entity(
    tableName = "project_likes",
    primaryKeys = ["projectId", "userId"]
)
data class ProjectLike(
    val projectId: String,
    val userId: String,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * Project comment
 */
@Entity(tableName = "project_comments")
data class ProjectComment(
    @PrimaryKey
    val commentId: String = UUID.randomUUID().toString(),
    val projectId: String,
    val userId: String,
    val userName: String,
    val userProfilePic: String?,
    val comment: String,
    val timestamp: Long = System.currentTimeMillis(),
    val likeCount: Int = 0,
    val isEdited: Boolean = false
)