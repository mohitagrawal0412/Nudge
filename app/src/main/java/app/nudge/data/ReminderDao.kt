package app.nudge.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders WHERE completedAt IS NULL ORDER BY important DESC, sortOrder ASC, createdAt DESC")
    fun observeActive(): Flow<List<Reminder>>

    @Query("SELECT * FROM reminders WHERE completedAt IS NULL ORDER BY important DESC, sortOrder ASC, createdAt DESC")
    suspend fun activeSnapshot(): List<Reminder>

    @Query("SELECT * FROM reminders WHERE completedAt IS NULL AND dueAt IS NOT NULL")
    suspend fun scheduledSnapshot(): List<Reminder>

    @Query("SELECT * FROM reminders WHERE completedAt IS NOT NULL ORDER BY completedAt DESC")
    fun observeCompleted(): Flow<List<Reminder>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(reminder: Reminder)

    @Query("SELECT EXISTS(SELECT 1 FROM reminders WHERE completedAt IS NULL AND lower(trim(text)) = lower(trim(:text)))")
    suspend fun hasActiveText(text: String): Boolean

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM reminders WHERE completedAt IS NULL")
    suspend fun nextSortOrder(): Int

    @Query("UPDATE reminders SET completedAt = :completedAt WHERE id = :id")
    suspend fun setCompleted(id: String, completedAt: Long?)

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun delete(id: String)
}
