package app.nudge.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "reminders")
data class Reminder(
    @PrimaryKey val id: String,
    val text: String,
    val createdAt: Long,
    val completedAt: Long? = null,
    val sortOrder: Int = 0,
    val important: Boolean = false,
    val dueAt: Long? = null,
    val scheduledAt: Long? = null,
    val deletedAt: Long? = null
)
