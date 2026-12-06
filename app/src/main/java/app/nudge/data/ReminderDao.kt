package app.nudge.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders WHERE completedAt IS NULL AND deletedAt IS NULL AND scheduledAt IS NULL ORDER BY important DESC, sortOrder ASC, createdAt DESC")
    fun observeActive(): Flow<List<Reminder>>

    @Query("SELECT * FROM reminders WHERE completedAt IS NULL AND deletedAt IS NULL AND scheduledAt IS NULL ORDER BY important DESC, sortOrder ASC, createdAt DESC")
    suspend fun activeSnapshot(): List<Reminder>

    @Query("SELECT * FROM reminders WHERE completedAt IS NULL AND deletedAt IS NULL AND (dueAt IS NOT NULL OR scheduledAt IS NOT NULL)")
    suspend fun scheduledSnapshot(): List<Reminder>

    @Query("SELECT * FROM reminders WHERE completedAt IS NULL AND deletedAt IS NULL AND scheduledAt IS NOT NULL ORDER BY scheduledAt ASC")
    fun observeScheduled(): Flow<List<Reminder>>

    @Query("SELECT * FROM reminders WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun observeDeleted(): Flow<List<Reminder>>

    @Query("SELECT * FROM reminders WHERE completedAt IS NOT NULL AND deletedAt IS NULL ORDER BY completedAt DESC")
    fun observeCompleted(): Flow<List<Reminder>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(reminder: Reminder)

    @Query("SELECT EXISTS(SELECT 1 FROM reminders WHERE completedAt IS NULL AND deletedAt IS NULL AND lower(trim(text)) = lower(trim(:text)))")
    suspend fun hasActiveText(text: String): Boolean

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM reminders WHERE completedAt IS NULL")
    suspend fun nextSortOrder(): Int

    @Query("UPDATE reminders SET completedAt = :completedAt WHERE id = :id")
    suspend fun setCompleted(id: String, completedAt: Long?)

    @Query("UPDATE reminders SET scheduledAt = NULL WHERE id = :id AND scheduledAt IS NOT NULL AND scheduledAt <= :now AND completedAt IS NULL AND deletedAt IS NULL")
    suspend fun activateSchedule(id: String, now: Long): Int

    @Query("UPDATE reminders SET scheduledAt = :scheduledAt WHERE id = :id")
    suspend fun setScheduledAt(id: String, scheduledAt: Long?)

    @Query("UPDATE reminders SET scheduledAt = NULL WHERE scheduledAt IS NOT NULL AND scheduledAt <= :now AND completedAt IS NULL AND deletedAt IS NULL")
    suspend fun activateExpiredSchedules(now: Long): Int

    @Query("UPDATE reminders SET deletedAt = :deletedAt WHERE id = :id")
    suspend fun moveToTrash(id: String, deletedAt: Long)

    @Query("UPDATE reminders SET deletedAt = NULL WHERE id = :id")
    suspend fun restoreFromTrash(id: String)

    @Query("DELETE FROM reminders WHERE deletedAt IS NOT NULL")
    suspend fun clearTrash()

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun permanentlyDelete(id: String)

    @Query("SELECT * FROM reminders WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): Reminder?
}
