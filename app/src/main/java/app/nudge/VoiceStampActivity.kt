package app.nudge

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import app.nudge.capture.ReminderCapture
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

class VoiceStampActivity : ComponentActivity() {
    private var recognizer: SpeechRecognizer? = null
    private var listening = false
    private var status by mutableStateOf("")
    private var transcript by mutableStateOf("")
    private var showTranscriptReview by mutableStateOf(false)

    private val permissionRequest = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            status = getString(R.string.voice_stamp_permission_granted)
            beginListening()
        } else {
            status = getString(R.string.voice_stamp_no_audio)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        status = getString(R.string.voice_stamp_hold)
        setContent {
            val background = MaterialTheme.colorScheme.background
            val ink = MaterialTheme.colorScheme.onBackground
            val accent = MaterialTheme.colorScheme.primary
            MaterialTheme {
                Surface(Modifier.fillMaxSize(), color = background) {
                    Column(
                        Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 34.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("NUDGE", color = MaterialTheme.colorScheme.secondary, letterSpacing = 2.sp, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(40.dp))
                            Text(stringResource(R.string.voice_stamp_title), color = ink, fontSize = 34.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(10.dp))
                            Text(stringResource(R.string.voice_stamp_instruction), color = MaterialTheme.colorScheme.secondary, fontSize = 17.sp, lineHeight = 24.sp)
                            Spacer(Modifier.height(12.dp))
                            Text(stringResource(R.string.voice_stamp_privacy), color = MaterialTheme.colorScheme.secondary, fontSize = 13.sp, lineHeight = 19.sp)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                            Box(
                                Modifier.fillMaxWidth().height(78.dp).clip(RoundedCornerShape(24.dp))
                                    .background(accent)
                                    .clickable {
                                        if (listening) endListening() else beginListening()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    stringResource(if (listening) R.string.voice_stamp_finish else R.string.voice_stamp_hold),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Spacer(Modifier.height(16.dp))
                            Text(status, color = MaterialTheme.colorScheme.secondary, fontSize = 14.sp)
                        }
                    }
                }
                if (showTranscriptReview) {
                    AlertDialog(
                        onDismissRequest = { retryVoiceCapture() },
                        title = { Text("Check the reminder") },
                        text = {
                            OutlinedTextField(
                                value = transcript,
                                onValueChange = { transcript = it },
                                modifier = Modifier.fillMaxWidth(),
                                minLines = 2,
                                maxLines = 5,
                                label = { Text("Recognized words") }
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = { saveVoiceReminder() }, enabled = transcript.isNotBlank()) {
                                Text("Add reminder")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { retryVoiceCapture() }) { Text("Try again") }
                        }
                    )
                }
            }
        }
    }

    private fun beginListening() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            status = getString(R.string.voice_stamp_no_audio)
            permissionRequest.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            status = getString(R.string.voice_stamp_recognition_unavailable)
            return
        }
        try {
            recognizer?.destroy()
            // Use Android's selected system recognition service (Google on the tested Realme).
            // Unlike the on-device-only API, this can use its online model when available.
            recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                setRecognitionListener(listener)
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        putExtra(RecognizerIntent.EXTRA_ENABLE_FORMATTING, RecognizerIntent.FORMATTING_OPTIMIZE_QUALITY)
                    }
                }
                startListening(intent)
            }
            listening = true
            status = getString(R.string.voice_stamp_starting)
        } catch (_: Exception) {
            listening = false
            status = getString(R.string.voice_stamp_error)
        }
    }

    private fun endListening() {
        if (!listening) return
        listening = false
        status = getString(R.string.voice_stamp_saving)
        runCatching { recognizer?.stopListening() }
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) { status = getString(R.string.voice_stamp_listening) }
        override fun onBeginningOfSpeech() { }
        override fun onRmsChanged(rmsdB: Float) { }
        override fun onBufferReceived(buffer: ByteArray?) { }
        override fun onEndOfSpeech() { }
        override fun onPartialResults(partialResults: Bundle?) { }
        override fun onEvent(eventType: Int, params: Bundle?) { }

        override fun onError(error: Int) {
            listening = false
            status = getString(R.string.voice_stamp_try_again)
            recognizer?.destroy()
            recognizer = null
        }

        override fun onResults(results: Bundle?) {
            listening = false
            val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            transcript = VoiceReminderFormatter.compact(spoken)
            if (transcript.isBlank()) {
                status = getString(R.string.voice_stamp_try_again)
                recognizer?.destroy()
                recognizer = null
                return
            }
            status = getString(R.string.voice_stamp_review)
            showTranscriptReview = true
            recognizer?.destroy()
            recognizer = null
        }
    }

    private fun retryVoiceCapture() {
        showTranscriptReview = false
        status = getString(R.string.voice_stamp_hold)
    }

    private fun saveVoiceReminder() {
        val reminder = transcript.trim()
        if (reminder.isBlank()) return
        showTranscriptReview = false
        status = getString(R.string.voice_stamp_saving)
        lifecycleScope.launch {
            val added = runCatching { ReminderCapture.add(this@VoiceStampActivity, reminder) }.getOrDefault(false)
            status = getString(if (added) R.string.voice_stamp_added else R.string.voice_stamp_duplicate)
            if (added) Toast.makeText(this@VoiceStampActivity, R.string.voice_stamp_added, Toast.LENGTH_SHORT).show()
            delay(900)
            if (added) finish()
        }
    }

    override fun onDestroy() {
        runCatching { recognizer?.cancel(); recognizer?.destroy() }
        recognizer = null
        super.onDestroy()
    }
}

object VoiceReminderFormatter {
    private val removablePrefixes = listOf(
        "could you remind me to", "remind me to", "don't forget to", "do not forget to",
        "remember to", "i need to", "i have to", "please"
    )

    fun compact(spoken: String): String {
        var cleaned = spoken.trim().replace(Regex("[.!?,;:]+$"), "")
        var changed: Boolean
        do {
            val lower = cleaned.lowercase(Locale.ROOT)
            val prefix = removablePrefixes.firstOrNull { lower.startsWith("$it ") || lower == it }
            changed = prefix != null
            if (prefix != null) cleaned = cleaned.drop(prefix.length).trim()
        } while (changed)
        return cleaned.split(Regex("\\s+")).filter(String::isNotBlank).joinToString(" ")
    }
}
