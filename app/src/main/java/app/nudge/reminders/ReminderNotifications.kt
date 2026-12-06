package app.nudge.reminders

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.nudge.MainActivity
import app.nudge.NudgeApplication
import app.nudge.R
import app.nudge.data.Reminder
import app.nudge.data.ReminderRepository
import app.nudge.widget.NudgeWidgetUpdater
import app.nudge.wallpaper.ReminderWallpaperUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

object ReminderNotifications {
    private const val CHANNEL_ID = "due_reminders"
    private const val EXTRA_REMINDER_ID = "reminder_id"
    private const val EXTRA_ALARM_TYPE = "alarm_type"
    private const val TYPE_DUE = "due"
    private const val TYPE_ACTIVATE = "activate"

    fun schedule(context: Context, reminder: Reminder) {
        if (reminder.completedAt != null || reminder.deletedAt != null) return
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        val now = System.currentTimeMillis()
        reminder.dueAt?.takeIf { it > now }?.let { dueAt ->
            createChannel(context)
            scheduleAlarm(alarm, dueAt, alarmPendingIntent(context, reminder.id, TYPE_DUE))
        }
        reminder.scheduledAt?.takeIf { it > now }?.let { scheduledAt ->
            scheduleAlarm(alarm, scheduledAt, alarmPendingIntent(context, reminder.id, TYPE_ACTIVATE))
        }
    }

    fun canScheduleExactly(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        return context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true
    }

    private fun scheduleAlarm(alarm: AlarmManager, triggerAt: Long, operation: PendingIntent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarm.canScheduleExactAlarms()) {
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, operation)
            return
        }
        try {
            alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, operation)
        } catch (_: SecurityException) {
            // Permission may be revoked between the check and set. Keep a fallback alarm registered.
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, operation)
        }
    }

    fun cancel(context: Context, reminderId: String) {
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        alarm.cancel(alarmPendingIntent(context, reminderId, TYPE_DUE))
        alarm.cancel(alarmPendingIntent(context, reminderId, TYPE_ACTIVATE))
    }

    private fun alarmPendingIntent(context: Context, reminderId: String, type: String): PendingIntent {
        val intent = Intent(context, ReminderAlarmReceiver::class.java)
            .setData(android.net.Uri.parse("nudge://$type/$reminderId"))
            .putExtra(EXTRA_REMINDER_ID, reminderId)
            .putExtra(EXTRA_ALARM_TYPE, type)
        return PendingIntent.getBroadcast(
            context,
            31 * reminderId.hashCode() + type.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Due reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Notifications for reminders at their selected time"
                }
            )
        }
    }

    fun show(context: Context, reminder: Reminder) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        createChannel(context)
        val openApp = PendingIntent.getActivity(
            context,
            reminder.id.hashCode(),
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.nudge_icon_monochrome)
            .setContentTitle(if (reminder.important) "Important reminder" else "Nudge reminder")
            .setContentText(reminder.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(reminder.text))
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        NotificationManagerCompat.from(context).notify(reminder.id.hashCode(), notification)
    }
}

class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getStringExtra("reminder_id") ?: return
        val alarmType = intent.getStringExtra("alarm_type") ?: return
        val pendingResult = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                val app = context.applicationContext as NudgeApplication
                val dao = app.database.reminderDao()
                val reminder = dao.findById(reminderId) ?: return@launch
                if (reminder.completedAt != null || reminder.deletedAt != null) return@launch
                val now = System.currentTimeMillis()
                when (alarmType) {
                    "due" -> if (reminder.dueAt?.let { it <= now } == true) ReminderNotifications.show(context, reminder)
                    "activate" -> if (dao.activateSchedule(reminderId, now) > 0) {
                        runCatching { NudgeWidgetUpdater.refresh(context) }
                        runCatching { ReminderWallpaperUpdater.refreshIfEnabled(context) }
                    }
                }
            } finally {
                pendingResult.finish()
                scope.cancel()
            }
        }
    }
}

class ReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val exactAlarmPermissionChanged = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            intent.action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            !exactAlarmPermissionChanged
        ) return
        val pendingResult = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                val app = context.applicationContext as NudgeApplication
                val repository = ReminderRepository(app.database.reminderDao(), app)
                repository.activateExpiredSchedules()
                repository.scheduledReminders().forEach { ReminderNotifications.schedule(context, it) }
                runCatching { NudgeWidgetUpdater.refresh(context) }
                runCatching { ReminderWallpaperUpdater.refreshIfEnabled(context) }
            } finally {
                pendingResult.finish()
                scope.cancel()
            }
        }
    }
}
