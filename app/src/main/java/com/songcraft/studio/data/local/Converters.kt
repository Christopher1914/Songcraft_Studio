// app/src/main/java/com/songcraft/studio/data/local/Converters.kt
package com.songcraft.studio.data.local

import androidx.room.TypeConverter
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.songcraft.studio.data.model.*
import com.songcraft.studio.data.model.arrangement.ArrangementModel
import com.songcraft.studio.data.model.settings.ProjectSettings

/**
 * Type converters for complex objects stored in Room
 */
class Converters {
    private val gson = Gson()

    // List<String>
    @TypeConverter
    fun fromStringList(value: List<String>): String = gson.toJson(value)

    @TypeConverter
    fun toStringList(value: String): List<String> {
        val type = object : TypeToken<List<String>>() {}.type
        return gson.fromJson(value, type)
    }

    // ArrangementModel
    @TypeConverter
    fun fromArrangement(value: ArrangementModel): String = gson.toJson(value)

    @TypeConverter
    fun toArrangement(value: String): ArrangementModel =
        gson.fromJson(value, ArrangementModel::class.java)

    // ProjectSettings
    @TypeConverter
    fun fromProjectSettings(value: ProjectSettings): String = gson.toJson(value)

    @TypeConverter
    fun toProjectSettings(value: String): ProjectSettings =
        gson.fromJson(value, ProjectSettings::class.java)

    // MasterBus
    @TypeConverter
    fun fromMasterBus(value: MasterBus): String = gson.toJson(value)

    @TypeConverter
    fun toMasterBus(value: String): MasterBus =
        gson.fromJson(value, MasterBus::class.java)

    // ProjectVisibility
    @TypeConverter
    fun fromVisibility(value: ProjectVisibility): String = value.name

    @TypeConverter
    fun toVisibility(value: String): ProjectVisibility =
        ProjectVisibility.valueOf(value)

    // CloakMode
    @TypeConverter
    fun fromCloakMode(value: CloakMode): String = value.name

    @TypeConverter
    fun toCloakMode(value: String): CloakMode =
        CloakMode.valueOf(value)

    // ConnectionStatus
    @TypeConverter
    fun fromConnectionStatus(value: ConnectionStatus): String = value.name

    @TypeConverter
    fun toConnectionStatus(value: String): ConnectionStatus =
        ConnectionStatus.valueOf(value)

    // CollaboratorRole
    @TypeConverter
    fun fromCollaboratorRole(value: CollaboratorRole): String = value.name

    @TypeConverter
    fun toCollaboratorRole(value: String): CollaboratorRole =
        CollaboratorRole.valueOf(value)

    // InvitationStatus
    @TypeConverter
    fun fromInvitationStatus(value: InvitationStatus): String = value.name

    @TypeConverter
    fun toInvitationStatus(value: String): InvitationStatus =
        InvitationStatus.valueOf(value)

    // NotificationType
    @TypeConverter
    fun fromNotificationType(value: NotificationType): String = value.name

    @TypeConverter
    fun toNotificationType(value: String): NotificationType =
        NotificationType.valueOf(value)

    // List<ProjectRevision>
    @TypeConverter
    fun fromRevisionList(value: List<ProjectRevision>): String = gson.toJson(value)

    @TypeConverter
    fun toRevisionList(value: String): List<ProjectRevision> {
        val type = object : TypeToken<List<ProjectRevision>>() {}.type
        return gson.fromJson(value, type)
    }
}

// app/src/main/java/com/songcraft/studio/data/local/AppDatabase.kt
package com.songcraft.studio.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.songcraft.studio.data.model.*

@Database(
    entities = [
        UserProfile::class,
        UserConnection::class,
        SongProject::class,
        PublicProjectInfo::class,
        ProjectInvitation::class,
        ProjectLike::class,
        ProjectComment::class,
        NotificationItem::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun projectDao(): ProjectDao
    abstract fun socialDao(): SocialDao
    abstract fun notificationDao(): NotificationDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "songcraft_database"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}

// DAOs will be defined in separate files