package app.nudge.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.preferences by preferencesDataStore(name = "nudge_preferences")

class ReminderRepository(private val dao: ReminderDao, private val context: Context) {
    val active: Flow<List<Reminder>> = dao.observeActive()
    val completed: Flow<List<Reminder>> = dao.observeCompleted()
    val darkTheme: Flow<Boolean> = context.preferences.data.map { it[DarkThemeKey] ?: false }
    // Reminder wallpaper is the core Nudge behavior and is enabled on fresh installs.
    val wallpaperEnabled: Flow<Boolean> = context.preferences.data.map { it[WallpaperEnabledKey] ?: true }
    val wallpaperApplied: Flow<Boolean> = context.preferences.data.map { prefs ->
        prefs[WallpaperAppliedKey] ?: (prefs[WallpaperEnabledKey] ?: false)
    }

    suspend fun add(raw: String): Boolean {
        val text = raw.trim().replace(Regex("\\s+"), " ")
        if (text.isEmpty() || dao.hasActiveText(text)) return false
        dao.put(Reminder(UUID.randomUUID().toString(), text, System.currentTimeMillis(), sortOrder = dao.nextSortOrder()))
        return true
    }

    suspend fun edit(reminder: Reminder, raw: String): Boolean {
        val text = raw.trim().replace(Regex("\\s+"), " ")
        if (text.isEmpty()) return false
        val duplicate = dao.hasActiveText(text) && text.equals(reminder.text, ignoreCase = true).not()
        if (duplicate) return false
        dao.put(reminder.copy(text = text))
        return true
    }

    suspend fun complete(id: String) = dao.setCompleted(id, System.currentTimeMillis())
    suspend fun undo(id: String) = dao.setCompleted(id, null)
    suspend fun delete(id: String) = dao.delete(id)
    suspend fun restore(reminder: Reminder) = dao.put(reminder)
    suspend fun setDarkTheme(enabled: Boolean) { context.preferences.edit { it[DarkThemeKey] = enabled } }
    suspend fun setWallpaperEnabled(enabled: Boolean) { context.preferences.edit { it[WallpaperEnabledKey] = enabled } }
    suspend fun setWallpaperApplied(applied: Boolean) { context.preferences.edit { it[WallpaperAppliedKey] = applied } }

    companion object {
        private val DarkThemeKey = booleanPreferencesKey("dark_theme")
        private val WallpaperEnabledKey = booleanPreferencesKey("wallpaper_enabled")
        private val WallpaperAppliedKey = booleanPreferencesKey("wallpaper_applied")
    }
}
