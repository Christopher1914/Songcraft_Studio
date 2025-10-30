// app/src/main/java/com/songcraft/studio/data/local/UserDao.kt
package com.songcraft.studio.data.local

import androidx.room.*
import com.songcraft.studio.data.model.UserProfile
import com.songcraft.studio.data.model.UserConnection
import com.songcraft.studio.data.model.ConnectionStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {
    @Query("SELECT * FROM user_profiles WHERE userId = :userId")
    fun getUserProfile(userId: String): Flow<UserProfile?>

    @Query("SELECT * FROM user_profiles WHERE email = :email LIMIT 1")
    suspend fun getUserByEmail(email: String): UserProfile?

    @Query("""
        SELECT * FROM user_profiles 
        WHERE (displayName LIKE '%' || :query || '%' OR email LIKE '%' || :query || '%')
        AND userId != :currentUserId
        AND searchableByName = 1
        LIMIT 50
    """)
    suspend fun searchUsers(query: String, currentUserId: String): List<UserProfile>

    @Query("""
        SELECT * FROM user_profiles 
        WHERE email = :email 
        AND userId != :currentUserId
        AND searchableByEmail = 1
        LIMIT 1
    """)
    suspend fun searchByEmail(email: String, currentUserId: String): UserProfile?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUser(user: UserProfile)

    @Update
    suspend fun updateUser(user: UserProfile)

    @Delete
    suspend fun deleteUser(user: UserProfile)

    // Connections
    @Query("""
        SELECT up.* FROM user_profiles up
        INNER JOIN connections c ON up.userId = c.connectedUserId
        WHERE c.userId = :userId AND c.status = :status
    """)
    fun getConnections(userId: String, status: ConnectionStatus): Flow<List<UserProfile>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConnection(connection: UserConnection)

    @Query("SELECT * FROM connections WHERE userId = :userId AND connectedUserId = :otherUserId")
    suspend fun getConnection(userId: String, otherUserId: String): UserConnection?

    @Delete
    suspend fun deleteConnection(connection: UserConnection)
}

// app/src/main/java/com/songcraft/studio/data/local/ProjectDao.kt
package com.songcraft.studio.data.local

import androidx.room.*
import com.songcraft.studio.data.model.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects WHERE ownerUserId = :userId ORDER BY dateModified DESC")
    fun getUserProjects(userId: String): Flow<List<SongProject>>

    @Query("SELECT * FROM projects WHERE projectId = :projectId")
    fun getProject(projectId: String): Flow<SongProject?>

    @Query("SELECT * FROM projects WHERE projectId = :projectId")
    suspend fun getProjectOnce(projectId: String): SongProject?

    @Query("""
        SELECT * FROM projects 
        WHERE (ownerUserId = :userId OR :userId IN (collaborators) OR :userId IN (viewers))
        ORDER BY dateModified DESC
    """)
    fun getAllAccessibleProjects(userId: String): Flow<List<SongProject>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProject(project: SongProject)

    @Update
    suspend fun updateProject(project: SongProject)

    @Delete
    suspend fun deleteProject(project: SongProject)

    // Public projects
    @Query("SELECT * FROM public_projects ORDER BY publishedAt DESC LIMIT :limit")
    fun getPublicProjects(limit: Int = 50): Flow<List<PublicProjectInfo>>

    @Query("""
        SELECT * FROM public_projects 
        WHERE title LIKE '%' || :query || '%' OR tags LIKE '%' || :query || '%'
        ORDER BY publishedAt DESC 
        LIMIT 50
    """)
    suspend fun searchPublicProjects(query: String): List<PublicProjectInfo>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPublicProject(project: PublicProjectInfo)

    @Delete
    suspend fun deletePublicProject(project: PublicProjectInfo)

    // Invitations
    @Query("SELECT * FROM project_invitations WHERE toEmail = :email AND status = 'PENDING'")
    fun getPendingInvitations(email: String): Flow<List<ProjectInvitation>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInvitation(invitation: ProjectInvitation)

    @Update
    suspend fun updateInvitation(invitation: ProjectInvitation)
}

// app/src/main/java/com/songcraft/studio/data/local/SocialDao.kt
package com.songcraft.studio.data.local

import androidx.room.*
import com.songcraft.studio.data.model.*
import kotlinx.coroutines.flow.Flow

@Dao
interface SocialDao {
    // Likes
    @Query("SELECT * FROM project_likes WHERE projectId = :projectId")
    fun getProjectLikes(projectId: String): Flow<List<ProjectLike>>

    @Query("SELECT COUNT(*) FROM project_likes WHERE projectId = :projectId")
    suspend fun getLikeCount(projectId: String): Int

    @Query("SELECT * FROM project_likes WHERE projectId = :projectId AND userId = :userId")
    suspend fun getUserLike(projectId: String, userId: String): ProjectLike?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLike(like: ProjectLike)

    @Delete
    suspend fun deleteLike(like: ProjectLike)

    // Comments
    @Query("SELECT * FROM project_comments WHERE projectId = :projectId ORDER BY timestamp DESC")
    fun getProjectComments(projectId: String): Flow<List<ProjectComment>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertComment(comment: ProjectComment)

    @Update
    suspend fun updateComment(comment: ProjectComment)

    @Delete
    suspend fun deleteComment(comment: ProjectComment)
}

// app/src/main/java/com/songcraft/studio/data/local/NotificationDao.kt
package com.songcraft.studio.data.local

import androidx.room.*
import com.songcraft.studio.data.model.NotificationItem
import kotlinx.coroutines.flow.Flow

@Dao
interface NotificationDao {
    @Query("SELECT * FROM notifications WHERE userId = :userId ORDER BY timestamp DESC")
    fun getUserNotifications(userId: String): Flow<List<NotificationItem>>

    @Query("SELECT COUNT(*) FROM notifications WHERE userId = :userId AND isRead = 0")
    fun getUnreadCount(userId: String): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNotification(notification: NotificationItem)

    @Update
    suspend fun updateNotification(notification: NotificationItem)

    @Query("UPDATE notifications SET isRead = 1 WHERE userId = :userId")
    suspend fun markAllAsRead(userId: String)

    @Delete
    suspend fun deleteNotification(notification: NotificationItem)

    @Query("DELETE FROM notifications WHERE userId = :userId")
    suspend fun clearAll(userId: String)
}