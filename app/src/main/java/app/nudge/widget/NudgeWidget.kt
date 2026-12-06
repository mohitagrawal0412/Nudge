package app.nudge.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.key
import android.content.res.Configuration
import app.nudge.MainActivity
import app.nudge.data.ReminderDatabase
import app.nudge.wallpaper.ReminderWallpaperUpdater
import app.nudge.reminders.ReminderNotifications

class NudgeWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val reminders = ReminderDatabase.get(context).reminderDao().activeSnapshot()
        val ink = if ((context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES) Color(0xFFECEBE5) else Color(0xFF252522)
        val muted = if ((context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES) Color(0xFFAAA99F) else Color(0xFF77736C)
        provideContent {
            Column(
                modifier = GlanceModifier.fillMaxSize().padding(12.dp).clickable(actionStartActivity<MainActivity>()),
                verticalAlignment = Alignment.CenterVertically
            ) {
                reminders.take(4).forEach { reminder ->
                    key(reminder.id) {
                        Row(modifier = GlanceModifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "○",
                                modifier = GlanceModifier.clickable(actionRunCallback<CompleteReminderAction>(actionParametersOf(ReminderIdKey to reminder.id))),
                                style = TextStyle(color = ColorProvider(muted), fontSize = 18.sp)
                            )
                            Spacer(GlanceModifier.width(10.dp))
                            Text(reminder.text, maxLines = 2, style = TextStyle(color = ColorProvider(ink), fontSize = 14.sp))
                        }
                    }
                }
                if (reminders.size > 4) {
                    Text("+${reminders.size - 4} more", modifier = GlanceModifier.padding(start = 28.dp, top = 3.dp), style = TextStyle(color = ColorProvider(muted), fontSize = 12.sp))
                }
            }
        }
    }

    companion object { val ReminderIdKey = ActionParameters.Key<String>("reminder_id") }
}

class NudgeWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NudgeWidget()
}

class CompleteReminderAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[NudgeWidget.ReminderIdKey] ?: return
        ReminderNotifications.cancel(context, id)
        ReminderDatabase.get(context).reminderDao().setCompleted(id, System.currentTimeMillis())
        runCatching { NudgeWidgetUpdater.refreshNow(context) }
        ReminderWallpaperUpdater.refreshIfEnabled(context)
    }
}

object NudgeWidgetUpdater {
    suspend fun refresh(context: Context) = refreshNow(context.applicationContext)

    suspend fun refreshNow(context: Context) {
        val manager = GlanceAppWidgetManager(context)
        manager.getGlanceIds(NudgeWidget::class.java).forEach { NudgeWidget().update(context, it) }
    }
}
