package app.nudge.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.preferences by preferencesDataStore(name = "nudge_preferences")

class ReminderRepository(private val dao: ReminderDao, private val context: Context) {
    val active: Flow<List<Reminder>> = dao.observeActive()
    val scheduled: Flow<List<Reminder>> = dao.observeScheduled()
    val deleted: Flow<List<Reminder>> = dao.observeDeleted()
    val completed: Flow<List<Reminder>> = dao.observeCompleted()
    val darkTheme: Flow<Boolean> = context.preferences.data.map { it[DarkThemeKey] ?: false }
    // Reminder wallpaper is the core Nudge behavior and is enabled on fresh installs.
    val wallpaperEnabled: Flow<Boolean> = context.preferences.data.map { it[WallpaperEnabledKey] ?: true }
    val wallpaperApplied: Flow<Boolean> = context.preferences.data.map { prefs ->
        prefs[WallpaperAppliedKey] ?: (prefs[WallpaperEnabledKey] ?: false)
    }
    val wallpaperStyle: Flow<WallpaperStyle> = context.preferences.data.map { prefs ->
        WallpaperStyle(
            fontScale = prefs[WallpaperFontScaleKey] ?: 1f,
            alignment = prefs[WallpaperAlignmentKey] ?: "LEFT",
            textColor = prefs[WallpaperTextColorKey] ?: "AUTO",
            background = prefs[WallpaperBackgroundKey] ?: "AUTO"
        )
    }

    suspend fun add(raw: String, important: Boolean = false, dueAt: Long? = null, scheduledAt: Long? = null): Boolean {
        val text = raw.trim().replace(Regex("\\s+"), " ")
        if (text.isEmpty() || dao.hasActiveText(text)) return false
        dao.put(Reminder(UUID.randomUUID().toString(), text, System.currentTimeMillis(), sortOrder = dao.nextSortOrder(), important = important, dueAt = dueAt, scheduledAt = scheduledAt))
        return true
    }

    suspend fun edit(reminder: Reminder, raw: String, important: Boolean = reminder.important, dueAt: Long? = reminder.dueAt, scheduledAt: Long? = reminder.scheduledAt): Boolean {
        val text = raw.trim().replace(Regex("\\s+"), " ")
        if (text.isEmpty()) return false
        val duplicate = dao.hasActiveText(text) && text.equals(reminder.text, ignoreCase = true).not()
        if (duplicate) return false
        dao.put(reminder.copy(text = text, important = important, dueAt = dueAt, scheduledAt = scheduledAt))
        return true
    }

    suspend fun complete(id: String) = dao.setCompleted(id, System.currentTimeMillis())
    suspend fun undo(id: String) = dao.setCompleted(id, null)
    suspend fun delete(id: String) = dao.moveToTrash(id, System.currentTimeMillis())
    suspend fun restore(id: String) = dao.restoreFromTrash(id)
    suspend fun clearDeleted() = dao.clearTrash()
    suspend fun permanentlyDelete(id: String) = dao.permanentlyDelete(id)
    suspend fun activateExpiredSchedules(now: Long = System.currentTimeMillis()) = dao.activateExpiredSchedules(now)
    suspend fun activateSchedule(id: String, now: Long = System.currentTimeMillis()) = dao.activateSchedule(id, now)
    suspend fun showScheduledNow(id: String) = dao.setScheduledAt(id, null)
    suspend fun findById(id: String): Reminder? = dao.findById(id)
    suspend fun setDarkTheme(enabled: Boolean) { context.preferences.edit { it[DarkThemeKey] = enabled } }
    suspend fun setWallpaperEnabled(enabled: Boolean) { context.preferences.edit { it[WallpaperEnabledKey] = enabled } }
    suspend fun setWallpaperApplied(applied: Boolean) { context.preferences.edit { it[WallpaperAppliedKey] = applied } }
    suspend fun setWallpaperStyle(style: WallpaperStyle) {
        context.preferences.edit {
            it[WallpaperFontScaleKey] = style.fontScale.coerceIn(0.8f, 1.5f)
            it[WallpaperAlignmentKey] = style.alignment
            it[WallpaperTextColorKey] = style.textColor
            it[WallpaperBackgroundKey] = style.background
        }
    }
    suspend fun scheduledReminders(): List<Reminder> = dao.scheduledSnapshot()
    suspend fun activeSnapshot(): List<Reminder> = dao.activeSnapshot()

    companion object {
        private val DarkThemeKey = booleanPreferencesKey("dark_theme")
        private val WallpaperEnabledKey = booleanPreferencesKey("wallpaper_enabled")
        private val WallpaperAppliedKey = booleanPreferencesKey("wallpaper_applied")
        private val WallpaperFontScaleKey = floatPreferencesKey("wallpaper_font_scale")
        private val WallpaperAlignmentKey = stringPreferencesKey("wallpaper_alignment")
        private val WallpaperTextColorKey = stringPreferencesKey("wallpaper_text_color")
        private val WallpaperBackgroundKey = stringPreferencesKey("wallpaper_background")
    }
}

data class WallpaperStyle(val fontScale: Float = 1f, val alignment: String = "LEFT", val textColor: String = "AUTO", val background: String = "AUTO")
