package app.nudge.capture

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Typeface
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.view.inputmethod.EditorInfo
import android.view.KeyEvent
import android.widget.EditText
import android.widget.Toast
import app.nudge.NudgeApplication
import app.nudge.R
import app.nudge.VoiceStampActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class QuickCaptureTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            label = getString(R.string.quick_capture_tile)
            contentDescription = getString(R.string.quick_capture_tile_description)
            state = Tile.STATE_INACTIVE
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        if (isLocked) unlockAndRun { showCaptureDialog() } else showCaptureDialog()
    }

    private fun showCaptureDialog() {
        val input = EditText(this).apply {
            hint = getString(R.string.quick_capture_hint)
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_DONE
            textSize = 18f
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.quick_capture_title)
            .setMessage(R.string.quick_capture_message)
            .setView(input)
            .setPositiveButton(R.string.quick_capture_add, null)
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        fun saveReminder() {
            val text = input.text.toString().trim()
            if (text.isEmpty()) {
                input.error = getString(R.string.quick_capture_required)
                return
            }
            (application as NudgeApplication).applicationScope.launch {
                val added = runCatching { ReminderCapture.add(this@QuickCaptureTileService, text) }.getOrDefault(false)
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        this@QuickCaptureTileService,
                        if (added) getString(R.string.quick_capture_saved) else getString(R.string.quick_capture_failed),
                        Toast.LENGTH_SHORT
                    ).show()
                    dialog.dismiss()
                }
            }
        }
        input.setOnEditorActionListener { _, actionId, event ->
            val submitted = actionId == EditorInfo.IME_ACTION_DONE || event?.keyCode == KeyEvent.KEYCODE_ENTER
            if (submitted) saveReminder()
            submitted
        }
        dialog.setOnShowListener {
            input.requestFocus()
            dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
            input.post { getSystemService(InputMethodManager::class.java)?.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT) }
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { saveReminder() }
        }
        showDialog(dialog)
    }

    companion object {
        fun pinVoiceShortcut(context: android.content.Context): Boolean {
            val intent = Intent(context, VoiceStampActivity::class.java)
                .setAction(Intent.ACTION_VIEW)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val manager = context.getSystemService(android.content.pm.ShortcutManager::class.java)
            if (manager == null || !manager.isRequestPinShortcutSupported) return false
            val shortcut = android.content.pm.ShortcutInfo.Builder(context, "voice_stamp")
                .setShortLabel(context.getString(R.string.voice_shortcut_short))
                .setLongLabel(context.getString(R.string.voice_shortcut_long))
                .setIcon(android.graphics.drawable.Icon.createWithResource(context, R.mipmap.ic_launcher))
                .setIntent(intent)
                .build()
            return manager.requestPinShortcut(shortcut, null)
        }
    }
}
