package app.nudge

import android.app.Activity
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.content.Intent
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.textservice.SentenceSuggestionsInfo
import android.view.textservice.SpellCheckerSession
import android.view.textservice.SuggestionsInfo
import android.view.textservice.TextInfo
import android.view.textservice.TextServicesManager
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.content.ContextCompat
import app.nudge.data.Reminder
import app.nudge.data.WallpaperStyle
import app.nudge.ui.NudgeViewModel
import app.nudge.reminders.ReminderNotifications
import app.nudge.wallpaper.ReminderWallpaperUpdater
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.text.DateFormat
import java.util.Date
import java.util.Calendar

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { NudgeRoot() }
    }
}

@Composable
private fun NudgeRoot(model: NudgeViewModel = viewModel()) {
    val isDark by model.darkTheme.collectAsState()
    val palette = if (isDark) darkColorScheme() else lightColorScheme()
    MaterialTheme(colorScheme = palette) { NudgeScreen(model, isDark) }
}

private data class NudgePalette(
    val background: Color,
    val surface: Color,
    val softSurface: Color,
    val ink: Color,
    val muted: Color,
    val line: Color,
    val accent: Color
)

private fun lightColorScheme() = androidx.compose.material3.lightColorScheme(
    primary = Color(0xFF64745D), onPrimary = Color.White,
    background = Color(0xFFF7F6F2), surface = Color(0xFFFFFEFB), surfaceVariant = Color(0xFFF0EFE9), onSurface = Color(0xFF252522),
    secondary = Color(0xFF77736C), outline = Color(0xFFE5E3DC)
)

private fun darkColorScheme() = androidx.compose.material3.darkColorScheme(
    primary = Color(0xFFB6C5AA), onPrimary = Color(0xFF1F281C),
    background = Color(0xFF1D1E1B), surface = Color(0xFF252622), surfaceVariant = Color(0xFF2C2E29), onSurface = Color(0xFFECEBE5),
    secondary = Color(0xFFAAA99F), outline = Color(0xFF3A3B36)
)

@Composable
private fun NudgeScreen(model: NudgeViewModel, isDark: Boolean) {
    val reminders by model.reminders.collectAsState()
    val scheduledReminders by model.scheduledReminders.collectAsState()
    val deletedReminders by model.deletedReminders.collectAsState()
    val completedReminders by model.completedReminders.collectAsState()
    val wallpaperEnabled by model.wallpaperEnabled.collectAsState()
    val wallpaperStyle by model.wallpaperStyle.collectAsState()
    val palette = NudgePalette(
        background = MaterialTheme.colorScheme.background,
        surface = MaterialTheme.colorScheme.surface,
        softSurface = MaterialTheme.colorScheme.surfaceVariant,
        ink = MaterialTheme.colorScheme.onSurface,
        muted = MaterialTheme.colorScheme.secondary,
        line = MaterialTheme.colorScheme.outline,
        accent = MaterialTheme.colorScheme.primary
    )
    var input by remember { mutableStateOf("") }
    var voiceListening by remember { mutableStateOf(false) }
    var speechRecognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }
    var spellCheckerSession by remember { mutableStateOf<SpellCheckerSession?>(null) }
    var editing by remember { mutableStateOf<Reminder?>(null) }
    var creatingScheduled by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    var historyOpen by remember { mutableStateOf(false) }
    var scheduledOpen by remember { mutableStateOf(false) }
    var deletedOpen by remember { mutableStateOf(false) }
    var clearDeletedConfirmation by remember { mutableStateOf(false) }
    var wallpaperConfirmationOpen by remember { mutableStateOf(false) }
    var wallpaperCustomizationOpen by remember { mutableStateOf(false) }
    var exactAlarmPrompt by remember { mutableStateOf(false) }
    var exactAlarmPromptPending by remember { mutableStateOf(false) }
    var exactAlarmPromptShown by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(scheduledReminders, view) {
        if (scheduledReminders.isNotEmpty() && !exactAlarmPromptShown && !ReminderNotifications.canScheduleExactly(view.context)) {
            exactAlarmPromptShown = true
            exactAlarmPrompt = true
        }
    }
    val startVoiceCapture = {
        if (!SpeechRecognizer.isRecognitionAvailable(view.context)) {
            scope.launch { snackbar.showSnackbar("Speech recognition is not available on this phone.") }
        } else {
            runCatching {
                speechRecognizer?.cancel()
                speechRecognizer?.destroy()
                SpeechRecognizer.createSpeechRecognizer(view.context).also { recognizer ->
                    speechRecognizer = recognizer
                    recognizer.setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) { voiceListening = true }
                        override fun onBeginningOfSpeech() { voiceListening = true }
                        override fun onRmsChanged(rmsdB: Float) = Unit
                        override fun onBufferReceived(buffer: ByteArray?) = Unit
                        override fun onEndOfSpeech() = Unit
                        override fun onPartialResults(partialResults: Bundle?) = Unit
                        override fun onEvent(eventType: Int, params: Bundle?) = Unit

                        override fun onResults(results: Bundle?) {
                            voiceListening = false
                            val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                            val cleaned = VoiceReminderFormatter.compact(spoken)
                            if (cleaned.isBlank()) {
                                scope.launch { snackbar.showSnackbar("Could not catch that. Tap Speak and try again.") }
                            } else {
                                input = cleaned
                                scope.launch { snackbar.showSnackbar("Voice text ready. Review it, then tap Add.") }
                                spellCheckerSession?.close()
                                spellCheckerSession = checkVoiceSpelling(view.context, cleaned) { corrected ->
                                    if (input == cleaned) input = corrected
                                }
                            }
                            speechRecognizer?.destroy()
                            speechRecognizer = null
                        }

                        override fun onError(error: Int) {
                            voiceListening = false
                            speechRecognizer?.destroy()
                            speechRecognizer = null
                            if (error != SpeechRecognizer.ERROR_CLIENT) {
                                scope.launch { snackbar.showSnackbar("Could not catch that. Tap Speak and try again.") }
                            }
                        }
                    })
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, java.util.Locale.getDefault().toLanguageTag())
                        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            putExtra(RecognizerIntent.EXTRA_ENABLE_FORMATTING, RecognizerIntent.FORMATTING_OPTIMIZE_QUALITY)
                        }
                    }
                    voiceListening = true
                    recognizer.startListening(intent)
                }
            }.onFailure {
                voiceListening = false
                speechRecognizer?.destroy()
                speechRecognizer = null
                scope.launch { snackbar.showSnackbar("Voice capture could not start. Try again.") }
            }
        }
    }
    val voicePermissionRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startVoiceCapture()
        else scope.launch { snackbar.showSnackbar("Allow microphone access in Android settings to speak a reminder.") }
    }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) scope.launch { snackbar.showSnackbar("Reminder saved. Allow notifications in Android settings to receive due-time alerts.") }
        if (exactAlarmPromptPending) {
            exactAlarmPromptPending = false
            exactAlarmPrompt = true
        }
    }
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    var hasRestoreWallpaper by remember(view) { mutableStateOf(ReminderWallpaperUpdater.hasRestoreWallpaper(view.context)) }
    DisposableEffect(view) {
        onDispose {
            runCatching { speechRecognizer?.cancel(); speechRecognizer?.destroy() }
            speechRecognizer = null
            runCatching { spellCheckerSession?.close() }
            spellCheckerSession = null
        }
    }
    DisposableEffect(lifecycleOwner, model) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) model.onAppResumed()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(lifecycleOwner, model) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (isActive) {
                model.checkForElapsedSchedules()
                delay(15_000L)
            }
        }
    }
    val restoreWallpaperPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            val saved = ReminderWallpaperUpdater.saveRestoreWallpaper(view.context, uri)
            hasRestoreWallpaper = saved || ReminderWallpaperUpdater.hasRestoreWallpaper(view.context)
            val appliedNow = saved && reminders.isEmpty() && runCatching {
                ReminderWallpaperUpdater.restoreIfApplied(view.context, force = true)
            }.isSuccess
            snackbar.showSnackbar(
                if (!saved) "Could not save that image. Please choose another photo."
                else if (appliedNow) "Wallpaper saved and applied as a still image."
                else if (reminders.isNotEmpty()) "Wallpaper saved. Nudge will restore it when the list is empty."
                else "Wallpaper saved, but it could not be applied."
            )
        }
    }
    LaunchedEffect(model) {
        model.messages.collect { message -> snackbar.showSnackbar(message) }
    }
    SideEffect {
        val window = (view.context as? Activity)?.window
        if (window != null) {
            window.statusBarColor = palette.background.toArgb()
            window.navigationBarColor = palette.background.toArgb()
            WindowInsetsControllerCompat(window, view).apply {
                isAppearanceLightStatusBars = !isDark
                isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    AnimatedVisibility(visible = true, enter = fadeIn(tween(260)) + slideInVertically(tween(260)) { it / 24 }) {
    Scaffold(
        containerColor = palette.background,
        contentWindowInsets = WindowInsets.statusBars.union(WindowInsets.ime).union(WindowInsets.navigationBars),
        snackbarHost = { SnackbarHost(hostState = snackbar) }
    ) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).padding(horizontal = 22.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                    Image(
                        painter = painterResource(R.drawable.nudge_bell_icon),
                        contentDescription = "Nudge bell icon",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(42.dp).clip(RoundedCornerShape(13.dp))
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text("Nudge", style = MaterialTheme.typography.titleMedium, color = palette.ink, fontWeight = FontWeight.SemiBold)
                        Text("A little more present", style = MaterialTheme.typography.labelSmall, color = palette.muted)
                    }
                }
                Row(
                    Modifier.clip(RoundedCornerShape(15.dp)).background(palette.softSurface)
                        .clickable { settingsOpen = true }
                        .semantics { contentDescription = "Settings" }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Settings", color = palette.ink, style = MaterialTheme.typography.labelLarge)
                }
            }
            Spacer(Modifier.height(30.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Remember", style = MaterialTheme.typography.headlineLarge, color = palette.ink, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.8).sp)
                if (reminders.isNotEmpty()) {
                    Text(
                        "${reminders.size} ${if (reminders.size == 1) "reminder" else "reminders"}",
                        color = palette.accent,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.clip(CircleShape).background(palette.softSurface).padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text("Keep the little things close.", style = MaterialTheme.typography.bodyLarge, color = palette.muted)
            if (reminders.isNotEmpty()) {
                Text("Tap a task to edit it, mark it important, or set a reminder time.", style = MaterialTheme.typography.bodySmall, color = palette.muted, modifier = Modifier.padding(top = 5.dp))
            }
            if (scheduledReminders.isNotEmpty() || completedReminders.isNotEmpty() || deletedReminders.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (scheduledReminders.isNotEmpty()) ListShortcut("◷", "Scheduled", scheduledReminders.size, palette, Modifier.weight(1f)) { scheduledOpen = true }
                    if (completedReminders.isNotEmpty()) ListShortcut("✓", "Completed", completedReminders.size, palette, Modifier.weight(1f)) { historyOpen = true }
                    if (deletedReminders.isNotEmpty()) ListShortcut("⌫", "Deleted", deletedReminders.size, palette, Modifier.weight(1f)) { deletedOpen = true }
                }
            }
            Spacer(Modifier.height(22.dp))

            if (reminders.isEmpty()) {
                Column(
                    Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(palette.surface)
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(Modifier.size(54.dp).clip(RoundedCornerShape(18.dp)).background(palette.softSurface), contentAlignment = Alignment.Center) {
                        Text("✦", color = palette.accent, fontSize = 24.sp)
                    }
                    Spacer(Modifier.height(16.dp))
                    Text("Room for what matters", color = palette.ink, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Text("Add a reminder below and it’ll be here when you need it.", color = palette.muted, style = MaterialTheme.typography.bodyMedium)
                }
            } else {
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth().padding(top = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    items(reminders, key = { it.id }) { reminder ->
                        ReminderRow(
                            reminder,
                            palette,
                            onComplete = {
                                model.complete(reminder.id)
                                scope.launch {
                                    val result = snackbar.showSnackbar("Remembered", "Undo", withDismissAction = true, duration = SnackbarDuration.Short)
                                    if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) model.undo(reminder.id)
                                }
                            },
                            onEdit = { editing = reminder },
                            onDelete = {
                                model.delete(reminder.id)
                                scope.launch {
                                    val result = snackbar.showSnackbar("Nudge deleted", "Undo", withDismissAction = true, duration = SnackbarDuration.Short)
                                    if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) model.restore(reminder.id)
                                }
                            }
                        )
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 12.dp).clip(RoundedCornerShape(21.dp))
                    .background(palette.surface).border(1.dp, palette.line.copy(alpha = 0.8f), RoundedCornerShape(21.dp))
                    .padding(start = 17.dp, end = 7.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.weight(1f).heightIn(min = 50.dp).focusRequester(remember { FocusRequester() }),
                    textStyle = TextStyle(color = palette.ink, fontSize = 16.sp),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submitReminder(input, model, { input = ""; keyboard?.hide(); focus.clearFocus() }, snackbar, scope) }),
                    decorationBox = { inner ->
                        Box(Modifier.fillMaxWidth().heightIn(min = 50.dp), contentAlignment = Alignment.CenterStart) {
                            if (input.isBlank()) Text("Type or tap Speak…", color = palette.muted, fontSize = 16.sp)
                            inner()
                        }
                    }
                )
                Box(
                    Modifier.padding(end = 4.dp).size(46.dp).clip(RoundedCornerShape(16.dp))
                        .background(if (voiceListening) palette.accent.copy(alpha = 0.16f) else palette.softSurface)
                        .clickable {
                            if (voiceListening) {
                                runCatching { speechRecognizer?.stopListening() }
                            } else if (ContextCompat.checkSelfPermission(view.context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                startVoiceCapture()
                            } else {
                                voicePermissionRequest.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                        .semantics { contentDescription = if (voiceListening) "Stop voice capture" else "Speak a reminder" },
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (voiceListening) "Stop" else "Speak", color = palette.accent, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
                IconButton(
                    onClick = { submitReminder(input, model, { input = ""; keyboard?.hide(); focus.clearFocus() }, snackbar, scope) },
                    enabled = input.isNotBlank(),
                    modifier = Modifier.size(46.dp).clip(RoundedCornerShape(16.dp))
                        .background(if (input.isNotBlank()) palette.accent else palette.softSurface)
                        .semantics { contentDescription = "Add reminder" }
                ) { Text("↑", color = if (input.isNotBlank()) Color.White else palette.muted, fontSize = 23.sp, fontWeight = FontWeight.Medium) }
            }
            if (input.isNotBlank()) {
                TextButton(
                    onClick = {
                        creatingScheduled = true
                        editing = Reminder("__new__", input.trim(), System.currentTimeMillis())
                    },
                    modifier = Modifier.align(Alignment.End).padding(bottom = 4.dp)
                ) { Text("Schedule for later", color = palette.accent) }
            }
        }
    }
    }

    if (editing != null) EditReminderDialog(editing!!, palette, onDismiss = { editing = null; creatingScheduled = false }) { text, important, dueAt, scheduledAt ->
        val target = editing!!
        val onSaved: (Boolean) -> Unit = { saved ->
            if (saved) {
                editing = null
                if (creatingScheduled) { input = ""; creatingScheduled = false }
                val needsNotifications = dueAt != null && Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(view.context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                val needsExactAlarmAccess = (dueAt != null || scheduledAt != null) && !ReminderNotifications.canScheduleExactly(view.context)
                if (needsNotifications) {
                    exactAlarmPromptPending = needsExactAlarmAccess
                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else if (needsExactAlarmAccess) exactAlarmPrompt = true
            } else scope.launch { snackbar.showSnackbar("An active reminder already has that text") }
        }
        if (creatingScheduled) model.add(text, important, dueAt, scheduledAt, onSaved)
        else model.edit(target, text, important, dueAt, scheduledAt, onSaved)
    }
    if (exactAlarmPrompt) AlertDialog(
        onDismissRequest = { exactAlarmPrompt = false },
        title = { Text("Allow on-time schedules?") },
        text = { Text("Android is currently allowed to delay Nudge's reminder alarms. Allow Alarms & reminders so scheduled tasks can appear closer to the time you chose. If you skip this, Android may activate them later.") },
        confirmButton = {
            TextButton(onClick = {
                exactAlarmPrompt = false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${view.context.packageName}"))
                    runCatching { view.context.startActivity(intent) }
                        .onFailure { scope.launch { snackbar.showSnackbar("Open Android Settings → Apps → Nudge → Alarms & reminders.") } }
                }
            }) { Text("Open settings") }
        },
        dismissButton = { TextButton(onClick = { exactAlarmPrompt = false }) { Text("Not now") } },
        containerColor = palette.background,
        titleContentColor = palette.ink,
        textContentColor = palette.ink
    )
    if (historyOpen) CompletedHistoryDialog(
        reminders = completedReminders,
        palette = palette,
        onDismiss = { historyOpen = false },
        onReopen = { model.undo(it.id) },
        onDelete = { model.delete(it.id) }
    )
    if (scheduledOpen) ScheduledTasksDialog(
        reminders = scheduledReminders,
        palette = palette,
        onDismiss = { scheduledOpen = false },
        onEdit = { editing = it; scheduledOpen = false },
        onShowNow = { model.showScheduledNow(it.id) }
    )
    if (deletedOpen) DeletedTasksDialog(
        reminders = deletedReminders,
        palette = palette,
        onDismiss = { deletedOpen = false },
        onRestore = { model.restore(it.id) },
        onClear = { clearDeletedConfirmation = true }
    )
    if (clearDeletedConfirmation) AlertDialog(
        onDismissRequest = { clearDeletedConfirmation = false },
        title = { Text("Clear deleted items?") },
        text = { Text("This permanently removes all items in Deleted.") },
        confirmButton = { TextButton(onClick = { model.clearDeleted(); clearDeletedConfirmation = false; deletedOpen = false }) { Text("Clear all") } },
        dismissButton = { TextButton(onClick = { clearDeletedConfirmation = false }) { Text("Cancel") } },
        containerColor = palette.background,
        titleContentColor = palette.ink,
        textContentColor = palette.ink
    )
    if (settingsOpen) AlertDialog(
        onDismissRequest = { settingsOpen = false },
        title = { Text("Settings") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                SettingSwitch("Dark theme", "Use Nudge's dark appearance.", isDark, model::setDarkTheme)
                androidx.compose.material3.HorizontalDivider(color = palette.line)
                Column {
                    Text("Quick capture", color = palette.ink)
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.quick_capture_instructions), style = MaterialTheme.typography.bodySmall, color = palette.muted)
                }
                androidx.compose.material3.HorizontalDivider(color = palette.line)
                Column {
                    SettingSwitch(
                        "Reminder wallpaper",
                        "Show active reminders on the home wallpaper. Turn off to stop automatic updates.",
                        wallpaperEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled) {
                                settingsOpen = false
                                wallpaperConfirmationOpen = true
                            } else model.setWallpaperEnabled(false)
                        }
                    )
                    TextButton(onClick = { restoreWallpaperPicker.launch("image/*") }) {
                        Text(if (hasRestoreWallpaper) "Change wallpaper to restore" else "Choose wallpaper to restore", color = palette.accent)
                    }
                    Text(
                        "Choose the photo you use as your home wallpaper. Nudge crops it to one screen to keep it still.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.muted
                    )
                    Spacer(Modifier.height(6.dp))
                    Text("This does not change the lock screen.", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                }
                androidx.compose.material3.HorizontalDivider(color = palette.line)
                TextButton(onClick = { settingsOpen = false; wallpaperCustomizationOpen = true }) {
                    Text("Customize reminder wallpaper", color = palette.accent)
                }
            }
        },
        confirmButton = { TextButton(onClick = { settingsOpen = false }) { Text("Done") } },
        containerColor = palette.background,
        titleContentColor = palette.ink,
        textContentColor = palette.ink
    )
    if (wallpaperCustomizationOpen) WallpaperCustomizationDialog(
        style = wallpaperStyle,
        palette = palette,
        onDismiss = { wallpaperCustomizationOpen = false },
        onSave = { model.setWallpaperStyle(it); wallpaperCustomizationOpen = false }
    )
    if (wallpaperConfirmationOpen) AlertDialog(
        onDismissRequest = { wallpaperConfirmationOpen = false },
        title = { Text("Use reminder wallpaper?") },
        text = { Text("Nudge replaces your home wallpaper with active reminders and refreshes it as they change. Choose the photo you want restored in Settings. When the list becomes empty, Nudge restores that photo; if you have not chosen one, Android's built-in wallpaper returns. The lock screen is unchanged.") },
        confirmButton = { TextButton(onClick = { wallpaperConfirmationOpen = false; model.setWallpaperEnabled(true) }) { Text("Replace wallpaper") } },
        dismissButton = { TextButton(onClick = { wallpaperConfirmationOpen = false }) { Text("Cancel") } },
        containerColor = palette.background,
        titleContentColor = palette.ink,
        textContentColor = palette.ink
    )
}

@Composable
private fun ListShortcut(label: String, title: String, count: Int, palette: NudgePalette, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.clip(RoundedCornerShape(14.dp)).background(palette.softSurface).clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(label, color = palette.accent, fontWeight = FontWeight.Bold)
        Text(title, color = palette.ink, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        Text(count.toString(), color = palette.muted, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun ScheduledTasksDialog(
    reminders: List<Reminder>, palette: NudgePalette, onDismiss: () -> Unit,
    onEdit: (Reminder) -> Unit, onShowNow: (Reminder) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Scheduled") },
        text = {
            if (reminders.isEmpty()) Text("No scheduled items.", color = palette.muted)
            else LazyColumn(Modifier.fillMaxWidth().heightIn(max = 440.dp)) {
                items(reminders, key = { it.id }) { reminder ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        Text(reminder.text, color = palette.ink, style = MaterialTheme.typography.bodyLarge)
                        Text(reminder.scheduledAt?.let { "Shows ${DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it))}" } ?: "Scheduled", color = palette.muted, style = MaterialTheme.typography.bodySmall)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { onShowNow(reminder) }) { Text("Show now") }
                            TextButton(onClick = { onEdit(reminder) }) { Text("Edit") }
                        }
                        androidx.compose.material3.HorizontalDivider(color = palette.line)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        containerColor = palette.background, titleContentColor = palette.ink, textContentColor = palette.ink
    )
}

@Composable
private fun DeletedTasksDialog(
    reminders: List<Reminder>, palette: NudgePalette, onDismiss: () -> Unit,
    onRestore: (Reminder) -> Unit, onClear: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Deleted") },
        text = {
            if (reminders.isEmpty()) Text("Deleted items will appear here.", color = palette.muted)
            else LazyColumn(Modifier.fillMaxWidth().heightIn(max = 440.dp)) {
                items(reminders, key = { it.id }) { reminder ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        Text(reminder.text, color = palette.ink, style = MaterialTheme.typography.bodyLarge)
                        Text(reminder.deletedAt?.let { "Deleted ${DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it))}" } ?: "Deleted", color = palette.muted, style = MaterialTheme.typography.bodySmall)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { onRestore(reminder) }) { Text("Restore") }
                        }
                        androidx.compose.material3.HorizontalDivider(color = palette.line)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        dismissButton = { if (reminders.isNotEmpty()) TextButton(onClick = onClear) { Text("Clear list") } },
        containerColor = palette.background, titleContentColor = palette.ink, textContentColor = palette.ink
    )
}

@Composable
private fun CompletedHistoryDialog(
    reminders: List<Reminder>,
    palette: NudgePalette,
    onDismiss: () -> Unit,
    onReopen: (Reminder) -> Unit,
    onDelete: (Reminder) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Completed") },
        text = {
            if (reminders.isEmpty()) {
                Text("No completed reminders yet.", color = palette.muted)
            } else {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 440.dp)) {
                    items(reminders, key = { it.id }) { reminder ->
                        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                            Text(reminder.text, color = palette.ink, style = MaterialTheme.typography.bodyLarge)
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    reminder.completedAt?.let { completedAt -> "Done ${DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(completedAt))}" } ?: "Done",
                                    color = palette.muted,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { onReopen(reminder) }) { Text("Reopen") }
                                TextButton(onClick = { onDelete(reminder) }) { Text("Delete") }
                            }
                            androidx.compose.material3.HorizontalDivider(color = palette.line)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        containerColor = palette.background,
        titleContentColor = palette.ink,
        textContentColor = palette.ink
    )
}

@Composable
private fun SettingSwitch(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ReminderRow(reminder: Reminder, palette: NudgePalette, onComplete: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    var drag by remember(reminder.id) { mutableFloatStateOf(0f) }
    Row(
            Modifier.fillMaxWidth().heightIn(min = 68.dp).clip(RoundedCornerShape(20.dp)).background(palette.surface)
                .pointerInput(reminder.id) {
                detectHorizontalDragGestures(onHorizontalDrag = { _, delta -> drag += delta }, onDragEnd = {
                    when {
                        drag < -90f -> onDelete()
                        drag > 90f -> onComplete()
                    }
                    drag = 0f
                })
                },
            verticalAlignment = Alignment.CenterVertically
    ) {
            Box(Modifier.padding(start = 12.dp).size(42.dp).semantics { contentDescription = "Complete ${reminder.text}" }.toggleable(value = false, role = Role.Checkbox, onValueChange = { onComplete() }), contentAlignment = Alignment.Center) {
                Box(Modifier.size(22.dp).clip(RoundedCornerShape(7.dp)).border(1.5.dp, palette.muted.copy(alpha = .65f), RoundedCornerShape(7.dp)))
            }
            Column(
                modifier = Modifier.weight(1f).clickable(onClick = onEdit).padding(horizontal = 12.dp, vertical = 13.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    reminder.text,
                    color = palette.ink,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (reminder.important) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                val dueAt = reminder.dueAt
                if (reminder.important || dueAt != null) {
                    Text(
                        buildString {
                            if (reminder.important) append("IMPORTANT")
                            if (reminder.important && dueAt != null) append("  ·  ")
                            if (dueAt != null) append("Due ${DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(dueAt))}")
                        },
                        color = if (reminder.important) palette.accent else palette.muted,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
    }
}

private fun submitReminder(text: String, model: NudgeViewModel, onAdded: () -> Unit, snackbar: SnackbarHostState, scope: kotlinx.coroutines.CoroutineScope) {
    model.add(text) { added ->
        if (added) onAdded()
        else if (text.isNotBlank()) scope.launch { snackbar.showSnackbar("You already have that reminder") }
    }
}

private fun checkVoiceSpelling(
    context: android.content.Context,
    text: String,
    onCorrected: (String) -> Unit
): SpellCheckerSession? {
    val manager = context.getSystemService(TextServicesManager::class.java) ?: return null
    if (!manager.isSpellCheckerEnabled) return null
    var session: SpellCheckerSession? = null
    return runCatching {
        session = manager.newSpellCheckerSession(
            null,
            java.util.Locale.getDefault(),
            object : SpellCheckerSession.SpellCheckerSessionListener {
                override fun onGetSuggestions(results: Array<SuggestionsInfo>) = Unit

                override fun onGetSentenceSuggestions(results: Array<SentenceSuggestionsInfo>) {
                    val corrected = VoiceReminderFormatter.applySpellingSuggestions(text, results)
                    Handler(Looper.getMainLooper()).post {
                        onCorrected(corrected)
                        session?.close()
                        session = null
                    }
                }
            },
            true
        )
        session?.getSentenceSuggestions(arrayOf(TextInfo(text)), 5)
        session
    }.getOrNull()
}

@Composable
private fun EditReminderDialog(reminder: Reminder, palette: NudgePalette, onDismiss: () -> Unit, onSave: (String, Boolean, Long?, Long?) -> Unit) {
    var text by remember(reminder.id) { mutableStateOf(reminder.text) }
    var important by remember(reminder.id) { mutableStateOf(reminder.important) }
    var dueAt by remember(reminder.id) { mutableStateOf(reminder.dueAt) }
    var invalidDueTime by remember(reminder.id) { mutableStateOf(reminder.dueAt?.let { it <= System.currentTimeMillis() } ?: false) }
    var scheduledAt by remember(reminder.id) { mutableStateOf(reminder.scheduledAt) }
    var invalidScheduledTime by remember(reminder.id) { mutableStateOf(reminder.scheduledAt?.let { it <= System.currentTimeMillis() } ?: false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (reminder.id == "__new__") "Schedule reminder" else "Edit reminder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                androidx.compose.material3.OutlinedTextField(value = text, onValueChange = { text = it }, minLines = 2, maxLines = 4, modifier = Modifier.fillMaxWidth())
                SettingSwitch("Important", "Show this task more prominently.", important, { important = it })
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text(if (dueAt == null) "No due reminder" else DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(dueAt!!)), color = palette.ink)
                        Text("Notification may be delayed by Android battery saving.", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                    }
                    TextButton(onClick = {
                        val calendar = Calendar.getInstance().apply { dueAt?.let(::setTimeInMillis) }
                        DatePickerDialog(context, { _, year, month, day ->
                            val selected = Calendar.getInstance().apply {
                                timeInMillis = dueAt ?: System.currentTimeMillis()
                                set(Calendar.YEAR, year); set(Calendar.MONTH, month); set(Calendar.DAY_OF_MONTH, day)
                                set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                            }
                            TimePickerDialog(context, { _, hour, minute ->
                                selected.set(Calendar.HOUR_OF_DAY, hour); selected.set(Calendar.MINUTE, minute)
                                if (selected.timeInMillis <= System.currentTimeMillis()) {
                                    invalidDueTime = true
                                } else {
                                    dueAt = selected.timeInMillis
                                    invalidDueTime = false
                                }
                            }, calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE), false).show()
                        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH)).apply {
                            datePicker.minDate = System.currentTimeMillis()
                        }.show()
                    }) { Text(if (dueAt == null) "Set" else "Change") }
                    if (dueAt != null) TextButton(onClick = { dueAt = null }) { Text("Clear") }
                }
                if (invalidDueTime) Text("Choose a time in the future.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text(if (scheduledAt == null) "Show on home screen now" else DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(scheduledAt!!)), color = palette.ink)
                        Text("Hidden until this time. Battery saving may delay it slightly.", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                    }
                    TextButton(onClick = {
                        val calendar = Calendar.getInstance().apply { scheduledAt?.let(::setTimeInMillis) }
                        DatePickerDialog(context, { _, year, month, day ->
                            val selected = Calendar.getInstance().apply {
                                timeInMillis = scheduledAt ?: System.currentTimeMillis()
                                set(Calendar.YEAR, year); set(Calendar.MONTH, month); set(Calendar.DAY_OF_MONTH, day)
                                set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                            }
                            TimePickerDialog(context, { _, hour, minute ->
                                selected.set(Calendar.HOUR_OF_DAY, hour); selected.set(Calendar.MINUTE, minute)
                                if (selected.timeInMillis <= System.currentTimeMillis()) {
                                    invalidScheduledTime = true
                                } else {
                                    scheduledAt = selected.timeInMillis
                                    invalidScheduledTime = false
                                }
                            }, calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE), false).show()
                        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH)).apply {
                            datePicker.minDate = System.currentTimeMillis()
                        }.show()
                    }) { Text(if (scheduledAt == null) "Schedule" else "Change") }
                    if (scheduledAt != null) TextButton(onClick = { scheduledAt = null; invalidScheduledTime = false }) { Text("Clear") }
                }
                if (invalidScheduledTime) Text("Choose a time in the future.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(text.trim(), important, dueAt, scheduledAt) }, enabled = text.isNotBlank() && !invalidDueTime && !invalidScheduledTime) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        containerColor = palette.background,
        titleContentColor = palette.ink
    )
}

@Composable
private fun WallpaperCustomizationDialog(style: WallpaperStyle, palette: NudgePalette, onDismiss: () -> Unit, onSave: (WallpaperStyle) -> Unit) {
    var working by remember(style) { mutableStateOf(style) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Wallpaper style") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Text size · ${((working.fontScale * 100).toInt())}%", color = palette.ink)
                Slider(value = working.fontScale, onValueChange = { working = working.copy(fontScale = it) }, valueRange = 0.8f..1.5f)
                StyleChoice("Alignment", listOf("LEFT", "CENTER", "RIGHT"), working.alignment) { working = working.copy(alignment = it) }
                StyleChoice("Text color", listOf("AUTO", "DARK", "LIGHT", "ACCENT"), working.textColor) { working = working.copy(textColor = it) }
                StyleChoice("Background", listOf("AUTO", "PAPER", "GREEN", "DARK"), working.background) { working = working.copy(background = it) }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(working) }) { Text("Apply") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        containerColor = palette.background,
        titleContentColor = palette.ink
    )
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun StyleChoice(title: String, options: List<String>, selected: String, onSelect: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge)
        options.chunked(2).forEach { pair ->
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                pair.forEach { option ->
                    Text(
                        if (option == selected) "• $option" else option,
                        modifier = Modifier.clip(RoundedCornerShape(13.dp))
                            .background(if (option == selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { onSelect(option) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }
}

