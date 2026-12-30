package com.example.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "quick_notes")
data class QuickNoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "command_logs")
data class CommandLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userPrompt: String,
    val reply: String,
    val toolUsed: String?,
    val engineMode: String,
    val isError: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val speakerName: String? = null,
)

@Entity(tableName = "voice_profiles")
data class VoiceProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val embeddingCsv: String,
    val sampleCount: Int = 1,
    val createdAt: Long = System.currentTimeMillis(),
)

@Dao
interface JarvisDao {
    @Query("SELECT * FROM quick_notes ORDER BY createdAt DESC")
    fun observeNotes(): Flow<List<QuickNoteEntity>>

    @Query("SELECT * FROM quick_notes ORDER BY createdAt DESC LIMIT :limit")
    suspend fun getRecentNotes(limit: Int = 10): List<QuickNoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNote(note: QuickNoteEntity): Long

    @Query("DELETE FROM quick_notes WHERE id = :id")
    suspend fun deleteNoteById(id: Long)

    @Query("SELECT * FROM command_logs ORDER BY createdAt ASC")
    fun observeCommandLogs(): Flow<List<CommandLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCommandLog(log: CommandLogEntity): Long

    @Query("DELETE FROM command_logs")
    suspend fun clearCommandLogs()

    @Query("SELECT * FROM voice_profiles ORDER BY createdAt ASC")
    fun observeVoiceProfiles(): Flow<List<VoiceProfileEntity>>

    @Query("SELECT * FROM voice_profiles ORDER BY createdAt ASC")
    suspend fun getVoiceProfiles(): List<VoiceProfileEntity>

    @Query("SELECT COUNT(*) FROM voice_profiles")
    suspend fun getVoiceProfileCount(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertVoiceProfile(profile: VoiceProfileEntity): Long

    @Query("DELETE FROM voice_profiles WHERE id = :id")
    suspend fun deleteVoiceProfileById(id: Long)
}

@Database(
    entities = [QuickNoteEntity::class, CommandLogEntity::class, VoiceProfileEntity::class],
    version = 2,
    exportSchema = false,
)
abstract class JarvisDatabase : RoomDatabase() {
    abstract fun jarvisDao(): JarvisDao

    companion object {
        const val MAX_VOICE_PROFILES = 3

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE command_logs ADD COLUMN speakerName TEXT")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS voice_profiles (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        embeddingCsv TEXT NOT NULL,
                        sampleCount INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }
    }
}

class JarvisRepository(private val dao: JarvisDao) {
    val notes: Flow<List<QuickNoteEntity>> = dao.observeNotes()
    val commandLogs: Flow<List<CommandLogEntity>> = dao.observeCommandLogs()
    val voiceProfiles: Flow<List<VoiceProfileEntity>> = dao.observeVoiceProfiles()

    suspend fun addNote(text: String): Long {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return -1L
        return dao.insertNote(QuickNoteEntity(text = cleaned))
    }

    suspend fun getRecentNotes(limit: Int = 10): List<QuickNoteEntity> =
        dao.getRecentNotes(limit)

    suspend fun deleteNote(id: Long) = dao.deleteNoteById(id)

    suspend fun logCommand(
        userPrompt: String,
        reply: String,
        toolUsed: String? = null,
        engineMode: String = "LOCAL",
        isError: Boolean = false,
        speakerName: String? = null,
    ): Long = dao.insertCommandLog(
        CommandLogEntity(
            userPrompt = userPrompt,
            reply = reply,
            toolUsed = toolUsed,
            engineMode = engineMode,
            isError = isError,
            speakerName = speakerName,
        )
    )

    suspend fun clearHistory() = dao.clearCommandLogs()

    suspend fun getVoiceProfiles(): List<VoiceProfileEntity> = dao.getVoiceProfiles()

    suspend fun saveVoiceProfile(name: String, embeddingCsv: String, sampleCount: Int): Result<Long> {
        val cleaned = name.trim()
        if (cleaned.isEmpty()) {
            return Result.failure(IllegalArgumentException("Please enter a person's name."))
        }
        val count = dao.getVoiceProfileCount()
        if (count >= JarvisDatabase.MAX_VOICE_PROFILES) {
            return Result.failure(
                IllegalStateException("Device limit reached (${JarvisDatabase.MAX_VOICE_PROFILES}/3 voices). Delete a profile first.")
            )
        }
        val id = dao.insertVoiceProfile(
            VoiceProfileEntity(
                name = cleaned,
                embeddingCsv = embeddingCsv,
                sampleCount = sampleCount,
            )
        )
        return Result.success(id)
    }

    suspend fun deleteVoiceProfile(id: Long) = dao.deleteVoiceProfileById(id)
}
