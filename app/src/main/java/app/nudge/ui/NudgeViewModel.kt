package app.nudge.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.nudge.NudgeApplication
import app.nudge.data.Reminder
import app.nudge.data.ReminderRepository
import app.nudge.widget.NudgeWidgetUpdater
import app.nudge.wallpaper.ReminderWallpaperUpdater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class NudgeViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = ReminderRepository((application as NudgeApplication).database.reminderDao(), application)
    val reminders = repository.active.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val completedReminders = repository.completed.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val darkTheme = repository.darkTheme.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    val wallpaperEnabled = repository.wallpaperEnabled.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val messages = _messages.asSharedFlow()

    init {
        viewModelScope.launch { refreshSurfaces() }
    }

    fun add(text: String, onResult: (Boolean) -> Unit) = viewModelScope.launch {
        val added = repository.add(text)
        if (added) refreshSurfaces()
        onResult(added)
    }
    fun edit(reminder: Reminder, text: String, onResult: (Boolean) -> Unit) = viewModelScope.launch {
        val saved = repository.edit(reminder, text)
        if (saved) refreshSurfaces()
        onResult(saved)
    }
    fun complete(id: String) = viewModelScope.launch { repository.complete(id); refreshSurfaces() }
    fun undo(id: String) = viewModelScope.launch { repository.undo(id); refreshSurfaces() }
    fun delete(id: String) = viewModelScope.launch { repository.delete(id); refreshSurfaces() }
    fun restore(reminder: Reminder) = viewModelScope.launch { repository.restore(reminder); refreshSurfaces() }

    fun setDarkTheme(enabled: Boolean) = viewModelScope.launch {
        repository.setDarkTheme(enabled)
        refreshWallpaper()
    }

    fun setWallpaperEnabled(enabled: Boolean) = viewModelScope.launch {
        repository.setWallpaperEnabled(enabled)
        if (!enabled) {
            try {
                val hasRestoreImage = ReminderWallpaperUpdater.hasRestoreWallpaper(getApplication())
                ReminderWallpaperUpdater.restoreIfApplied(getApplication())
                _messages.tryEmit(
                    if (hasRestoreImage) "Automatic updates stopped. Your saved home wallpaper was restored."
                    else "Automatic updates stopped. Android's default wallpaper was restored. Choose a photo in Settings to restore your custom wallpaper next time."
                )
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                _messages.tryEmit("Automatic updates stopped, but Android could not restore its default wallpaper.")
            }
            return@launch
        }
        try {
            val active = repository.active.first()
            if (active.isNotEmpty()) ReminderWallpaperUpdater.refreshIfEnabled(getApplication(), clearWhenEmpty = false)
            _messages.tryEmit(if (active.isEmpty()) "Nudge wallpaper will update when you add a reminder." else "Home wallpaper updated.")
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            repository.setWallpaperEnabled(false)
            _messages.tryEmit("Could not set the home wallpaper. Check device wallpaper settings and try again.")
        }
    }

    private suspend fun refreshSurfaces() {
        NudgeWidgetUpdater.refresh(getApplication())
        try {
            ReminderWallpaperUpdater.refreshIfEnabled(getApplication())
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            _messages.tryEmit("Reminder saved, but the wallpaper could not be updated.")
        }
    }

    private suspend fun refreshWallpaper() {
        try {
            ReminderWallpaperUpdater.refreshIfEnabled(getApplication(), clearWhenEmpty = false)
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            _messages.tryEmit("The wallpaper theme could not be refreshed.")
        }
    }
}
