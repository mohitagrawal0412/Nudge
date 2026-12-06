package app.nudge.capture

import android.content.Context
import app.nudge.NudgeApplication
import app.nudge.data.ReminderRepository
import app.nudge.widget.NudgeWidgetUpdater
import app.nudge.wallpaper.ReminderWallpaperUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ReminderCapture {
    suspend fun add(context: Context, text: String): Boolean = withContext(Dispatchers.IO) {
        val app = context.applicationContext as NudgeApplication
        val repository = ReminderRepository(app.database.reminderDao(), app)
        val added = repository.add(text)
        if (added) {
            runCatching { NudgeWidgetUpdater.refresh(app) }
            runCatching { ReminderWallpaperUpdater.refreshIfEnabled(app) }
        }
        added
    }
}
