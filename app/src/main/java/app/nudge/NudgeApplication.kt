package app.nudge

import android.app.Application
import app.nudge.data.ReminderDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class NudgeApplication : Application() {
    val database: ReminderDatabase by lazy { ReminderDatabase.get(this) }
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
}
