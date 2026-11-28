package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.model.AudioSourceType
import com.example.model.AvatarStyle
import com.example.model.BackgroundMode
import com.example.model.LyricAnimationStyle
import com.example.model.LyricLine
import com.example.model.LyricPosition
import com.example.model.StudioProject
import com.example.model.VideoAspectRatio
import com.example.model.VisualizerStyle
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Entity(tableName = "studio_projects")
data class StudioProjectEntity(
    @PrimaryKey val id: String,
    val title: String,
    val audioSourceType: String,
    val audioUriOrPath: String,
    val audioTitle: String,
    val durationMs: Long,
    val bpm: Int,
    val aspectRatio: String,
    val avatarStyle: String,
    val lipSyncSensitivity: Float,
    val headBounceIntensity: Float,
    val backgroundMode: String,
    val customBackgroundUri: String?,
    val backgroundDim: Float,
    val primaryColorInt: Int,
    val accentColorInt: Int,
    val visualizerStyle: String,
    val particleIntensity: Float,
    val beatPulseIntensity: Float,
    val spotlightIntensity: Float,
    val glitchIntensity: Float,
    val lyricStyle: String,
    val lyricPosition: String,
    val lyricFontScale: Float,
    val lyricsJson: String,
    val updatedAt: Long
)

@Dao
interface StudioProjectDao {
    @Query("SELECT * FROM studio_projects ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<StudioProjectEntity>>

    @Query("SELECT * FROM studio_projects ORDER BY updatedAt DESC LIMIT 1")
    suspend fun getMostRecent(): StudioProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: StudioProjectEntity)

    @Query("DELETE FROM studio_projects WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Database(entities = [StudioProjectEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun studioProjectDao(): StudioProjectDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "lyricpulse_studio.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

class StudioProjectRepository(private val dao: StudioProjectDao) {
    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val lyricsAdapter = moshi.adapter<List<LyricLine>>(
        Types.newParameterizedType(List::class.java, LyricLine::class.java)
    )

    val projects: Flow<List<StudioProject>> = dao.observeAll().map { entities ->
        entities.map { it.toDomain() }
    }

    suspend fun getOrCreateInitialProject(): StudioProject {
        val existing = dao.getMostRecent()
        if (existing != null) return existing.toDomain()
        val initial = StudioProject()
        saveProject(initial)
        return initial
    }

    suspend fun saveProject(project: StudioProject) {
        dao.upsert(project.toEntity())
    }

    suspend fun deleteProject(id: String) {
        dao.deleteById(id)
    }

    private fun StudioProject.toEntity(): StudioProjectEntity {
        return StudioProjectEntity(
            id = id,
            title = title,
            audioSourceType = audioSourceType.name,
            audioUriOrPath = audioUriOrPath,
            audioTitle = audioTitle,
            durationMs = durationMs,
            bpm = bpm,
            aspectRatio = aspectRatio.name,
            avatarStyle = avatarStyle.name,
            lipSyncSensitivity = lipSyncSensitivity,
            headBounceIntensity = headBounceIntensity,
            backgroundMode = backgroundMode.name,
            customBackgroundUri = customBackgroundUri,
            backgroundDim = backgroundDim,
            primaryColorInt = primaryColorInt,
            accentColorInt = accentColorInt,
            visualizerStyle = visualizerStyle.name,
            particleIntensity = particleIntensity,
            beatPulseIntensity = beatPulseIntensity,
            spotlightIntensity = spotlightIntensity,
            glitchIntensity = glitchIntensity,
            lyricStyle = lyricStyle.name,
            lyricPosition = lyricPosition.name,
            lyricFontScale = lyricFontScale,
            lyricsJson = lyricsAdapter.toJson(lyrics),
            updatedAt = System.currentTimeMillis()
        )
    }

    private fun StudioProjectEntity.toDomain(): StudioProject {
        val parsedLyrics = runCatching {
            lyricsAdapter.fromJson(lyricsJson)
        }.getOrNull().orEmpty()

        return StudioProject(
            id = id,
            title = title,
            audioSourceType = enumOrDefault(audioSourceType, AudioSourceType.DEMO_BEAT),
            audioUriOrPath = audioUriOrPath,
            audioTitle = audioTitle,
            durationMs = durationMs,
            bpm = bpm,
            aspectRatio = enumOrDefault(aspectRatio, VideoAspectRatio.PORTRAIT_9_16),
            avatarStyle = enumOrDefault(avatarStyle, AvatarStyle.CYBER_VOCALIST),
            lipSyncSensitivity = lipSyncSensitivity,
            headBounceIntensity = headBounceIntensity,
            backgroundMode = enumOrDefault(backgroundMode, BackgroundMode.PRESET_NEON_CYBER),
            customBackgroundUri = customBackgroundUri,
            backgroundDim = backgroundDim,
            primaryColorInt = primaryColorInt,
            accentColorInt = accentColorInt,
            visualizerStyle = enumOrDefault(visualizerStyle, VisualizerStyle.CIRCULAR_HALO),
            particleIntensity = particleIntensity,
            beatPulseIntensity = beatPulseIntensity,
            spotlightIntensity = spotlightIntensity,
            glitchIntensity = glitchIntensity,
            lyricStyle = enumOrDefault(lyricStyle, LyricAnimationStyle.KARAOKE_GLOW),
            lyricPosition = enumOrDefault(lyricPosition, LyricPosition.BOTTOM),
            lyricFontScale = lyricFontScale,
            lyrics = parsedLyrics,
            updatedAt = updatedAt
        )
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(name: String, default: T): T {
        return runCatching { enumValueOf<T>(name) }.getOrDefault(default)
    }
}
