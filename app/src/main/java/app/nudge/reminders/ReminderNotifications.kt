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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

object ReminderNotifications {
    private const val CHANNEL_ID = "due_reminders"
    private const val EXTRA_REMINDER_ID = "reminder_id"

    fun schedule(context: Context, reminder: Reminder) {
        val dueAt = reminder.dueAt ?: return
        if (reminder.completedAt != null || dueAt <= System.currentTimeMillis()) return
        createChannel(context)
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        alarm.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            dueAt,
            alarmPendingIntent(context, reminder.id)
        )
    }

    fun cancel(context: Context, reminderId: String) {
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        alarm.cancel(alarmPendingIntent(context, reminderId))
    }

    private fun alarmPendingIntent(context: Context, reminderId: String): PendingIntent {
        val intent = Intent(context, ReminderAlarmReceiver::class.java)
            .setData(android.net.Uri.parse("nudge://reminder/$reminderId"))
            .putExtra(EXTRA_REMINDER_ID, reminderId)
        return PendingIntent.getBroadcast(
            context,
            reminderId.hashCode(),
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
        val pendingResult = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                val app = context.applicationContext as NudgeApplication
                val dao = app.database.reminderDao()
                val reminder = dao.scheduledSnapshot().firstOrNull { it.id == reminderId } ?: return@launch
                if (reminder.dueAt?.let { it <= System.currentTimeMillis() } == true && reminder.completedAt == null) {
                    ReminderNotifications.show(context, reminder)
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
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pendingResult = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                val app = context.applicationContext as NudgeApplication
                val repository = ReminderRepository(app.database.reminderDao(), app)
                repository.scheduledReminders().filter { it.completedAt == null }.forEach { ReminderNotifications.schedule(context, it) }
            } finally {
                pendingResult.finish()
                scope.cancel()
            }
        }
    }
}
