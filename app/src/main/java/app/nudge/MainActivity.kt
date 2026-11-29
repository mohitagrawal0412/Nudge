package app.nudge

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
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
import androidx.core.view.WindowInsetsControllerCompat
import app.nudge.data.Reminder
import app.nudge.capture.QuickCaptureTileService
import app.nudge.ui.NudgeViewModel
import app.nudge.wallpaper.ReminderWallpaperUpdater
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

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
    val completedReminders by model.completedReminders.collectAsState()
    val wallpaperEnabled by model.wallpaperEnabled.collectAsState()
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
    var editing by remember { mutableStateOf<Reminder?>(null) }
    var settingsOpen by remember { mutableStateOf(false) }
    var historyOpen by remember { mutableStateOf(false) }
    var wallpaperConfirmationOpen by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val view = LocalView.current
    var hasRestoreWallpaper by remember(view) { mutableStateOf(ReminderWallpaperUpdater.hasRestoreWallpaper(view.context)) }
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
                    Box(
                        Modifier.size(38.dp).clip(RoundedCornerShape(13.dp)).background(palette.accent),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("N", color = if (isDark) palette.ink else Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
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
            if (completedReminders.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 18.dp).clip(RoundedCornerShape(15.dp))
                        .background(palette.softSurface).clickable { historyOpen = true }
                        .padding(horizontal = 15.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("✓", color = palette.accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("Completed", color = palette.ink, style = MaterialTheme.typography.labelLarge)
                        Text("${completedReminders.size}", color = palette.muted, style = MaterialTheme.typography.labelMedium)
                    }
                    Text("›", color = palette.muted, fontSize = 23.sp)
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
                                    if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) model.restore(reminder)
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
                            if (input.isBlank()) Text("Remember to…", color = palette.muted, fontSize = 16.sp)
                            inner()
                        }
                    }
                )
                IconButton(
                    onClick = { submitReminder(input, model, { input = ""; keyboard?.hide(); focus.clearFocus() }, snackbar, scope) },
                    enabled = input.isNotBlank(),
                    modifier = Modifier.size(46.dp).clip(RoundedCornerShape(16.dp))
                        .background(if (input.isNotBlank()) palette.accent else palette.softSurface)
                        .semantics { contentDescription = "Add reminder" }
                ) { Text("↑", color = if (input.isNotBlank()) Color.White else palette.muted, fontSize = 23.sp, fontWeight = FontWeight.Medium) }
            }
        }
    }

    if (editing != null) EditReminderDialog(editing!!, palette, onDismiss = { editing = null }) { text ->
        val target = editing!!
        model.edit(target, text) { saved -> if (saved) editing = null else scope.launch { snackbar.showSnackbar("An active reminder already has that text") } }
    }
    if (historyOpen) CompletedHistoryDialog(
        reminders = completedReminders,
        palette = palette,
        onDismiss = { historyOpen = false },
        onReopen = { model.undo(it.id) },
        onDelete = { model.delete(it.id) }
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
                    TextButton(onClick = {
                        val pinned = QuickCaptureTileService.pinVoiceShortcut(view.context)
                        scope.launch {
                            snackbar.showSnackbar(
                                if (pinned) view.context.getString(R.string.voice_shortcut_added)
                                else view.context.getString(R.string.voice_shortcut_unavailable)
                            )
                        }
                    }) { Text(stringResource(R.string.voice_shortcut_settings), color = palette.accent) }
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
            }
        },
        confirmButton = { TextButton(onClick = { settingsOpen = false }) { Text("Done") } },
        containerColor = palette.background,
        titleContentColor = palette.ink,
        textContentColor = palette.ink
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
                    detectHorizontalDragGestures(onHorizontalDrag = { _, delta -> drag += delta }, onDragEnd = { if (drag < -90f) onDelete(); drag = 0f })
                },
            verticalAlignment = Alignment.CenterVertically
    ) {
            Box(Modifier.padding(start = 12.dp).size(42.dp).semantics { contentDescription = "Complete ${reminder.text}" }.toggleable(value = false, role = Role.Checkbox, onValueChange = { onComplete() }), contentAlignment = Alignment.Center) {
                Box(Modifier.size(22.dp).clip(RoundedCornerShape(7.dp)).border(1.5.dp, palette.muted.copy(alpha = .65f), RoundedCornerShape(7.dp)))
            }
            Text(
                reminder.text,
                modifier = Modifier.weight(1f).clickable(onClick = onEdit).padding(horizontal = 12.dp, vertical = 17.dp),
                color = palette.ink,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
    }
}

private fun submitReminder(text: String, model: NudgeViewModel, onAdded: () -> Unit, snackbar: SnackbarHostState, scope: kotlinx.coroutines.CoroutineScope) {
    model.add(text) { added ->
        if (added) onAdded()
        else if (text.isNotBlank()) scope.launch { snackbar.showSnackbar("You already have that reminder") }
    }
}

@Composable
private fun EditReminderDialog(reminder: Reminder, palette: NudgePalette, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember(reminder.id) { mutableStateOf(reminder.text) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit reminder") },
        text = { androidx.compose.material3.OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(onClick = { onSave(text.trim()) }, enabled = text.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        containerColor = palette.background,
        titleContentColor = palette.ink
    )
}

