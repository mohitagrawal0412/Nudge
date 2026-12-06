package app.nudge.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.nudge.NudgeApplication
import app.nudge.data.Reminder
import app.nudge.data.ReminderRepository
import app.nudge.data.WallpaperStyle
import app.nudge.reminders.ReminderNotifications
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
    val scheduledReminders = repository.scheduled.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val deletedReminders = repository.deleted.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val completedReminders = repository.completed.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val darkTheme = repository.darkTheme.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    val wallpaperEnabled = repository.wallpaperEnabled.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    val wallpaperStyle = repository.wallpaperStyle.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WallpaperStyle())
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val messages = _messages.asSharedFlow()

    init {
        viewModelScope.launch {
            reconcileSchedules()
            refreshSurfaces()
        }
    }

    fun onAppResumed() = viewModelScope.launch {
        reconcileSchedules()
        refreshSurfaces()
    }

    suspend fun checkForElapsedSchedules() {
        if (repository.activateExpiredSchedules() > 0) refreshSurfaces()
    }

    private suspend fun reconcileSchedules() {
        repository.activateExpiredSchedules()
        repository.scheduledReminders().forEach { ReminderNotifications.schedule(getApplication(), it) }
    }

    fun add(text: String, important: Boolean = false, dueAt: Long? = null, scheduledAt: Long? = null, onResult: (Boolean) -> Unit) = viewModelScope.launch {
        val added = repository.add(text, important, dueAt, scheduledAt)
        if (added) repository.scheduledReminders().firstOrNull { it.text == text.trim().replace(Regex("\\s+"), " ") }
            ?.let { ReminderNotifications.schedule(getApplication(), it) }
        if (added) repository.activeSnapshot().firstOrNull { it.text == text.trim().replace(Regex("\\s+"), " ") }
            ?.let { ReminderNotifications.schedule(getApplication(), it) }
        if (added) refreshSurfaces()
        onResult(added)
    }
    fun edit(reminder: Reminder, text: String, important: Boolean = reminder.important, dueAt: Long? = reminder.dueAt, scheduledAt: Long? = reminder.scheduledAt, onResult: (Boolean) -> Unit) = viewModelScope.launch {
        val saved = repository.edit(reminder, text, important, dueAt, scheduledAt)
        if (saved) {
            ReminderNotifications.cancel(getApplication(), reminder.id)
            repository.findById(reminder.id)?.let { ReminderNotifications.schedule(getApplication(), it) }
        }
        if (saved) refreshSurfaces()
        onResult(saved)
    }
    fun complete(id: String) = viewModelScope.launch {
        ReminderNotifications.cancel(getApplication(), id)
        repository.complete(id)
        refreshSurfaces()
    }
    fun undo(id: String) = viewModelScope.launch {
        repository.undo(id)
        repository.findById(id)?.let { ReminderNotifications.schedule(getApplication(), it) }
        refreshSurfaces()
    }
    fun delete(id: String) = viewModelScope.launch { ReminderNotifications.cancel(getApplication(), id); repository.delete(id); refreshSurfaces() }
    fun restore(id: String) = viewModelScope.launch {
        repository.restore(id)
        repository.activateExpiredSchedules()
        repository.findById(id)?.let { ReminderNotifications.schedule(getApplication(), it) }
        refreshSurfaces()
    }
    fun clearDeleted() = viewModelScope.launch { repository.clearDeleted() }
    fun permanentlyDelete(id: String) = viewModelScope.launch { repository.permanentlyDelete(id) }
    fun showScheduledNow(id: String) = viewModelScope.launch {
        ReminderNotifications.cancel(getApplication(), id)
        repository.showScheduledNow(id)
        repository.findById(id)?.let { ReminderNotifications.schedule(getApplication(), it) }
        refreshSurfaces()
    }

    fun setWallpaperStyle(style: WallpaperStyle) = viewModelScope.launch {
        repository.setWallpaperStyle(style)
        refreshWallpaper()
    }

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
        try {
            NudgeWidgetUpdater.refresh(getApplication())
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            _messages.tryEmit("Reminder saved, but the widget could not refresh.")
        }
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
