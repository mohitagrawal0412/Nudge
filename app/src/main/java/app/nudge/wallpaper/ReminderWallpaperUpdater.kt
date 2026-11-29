package app.nudge.wallpaper

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import app.nudge.NudgeApplication
import app.nudge.data.Reminder
import app.nudge.data.ReminderRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

object ReminderWallpaperUpdater {
    private const val RESTORE_WALLPAPER_FILE = "nudge_restore_home_wallpaper"

    fun hasRestoreWallpaper(context: Context): Boolean = restoreWallpaperFile(context).isFile

    suspend fun saveRestoreWallpaper(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        normalizeWallpaperImage(app, { app.contentResolver.openInputStream(uri) }, restoreWallpaperFile(app))
    }

    suspend fun refreshIfEnabled(context: Context, clearWhenEmpty: Boolean = true) {
        val app = context.applicationContext as NudgeApplication
        val repository = ReminderRepository(app.database.reminderDao(), app)
        if (!repository.wallpaperEnabled.first()) {
            // A saved restore image may have been stored as a multi-screen image
            // by an older build. Keep the user's wallpaper static even when Nudge's
            // automatic reminder wallpaper is currently disabled.
            if (clearWhenEmpty && repository.active.first().isEmpty()) restoreIfApplied(context)
            return
        }
        val reminders = repository.active.first()
        if (reminders.isEmpty()) {
            if (clearWhenEmpty) restoreIfApplied(context)
            return
        }
        val dark = repository.darkTheme.first()
        withContext(Dispatchers.IO) { apply(app, reminders, dark) }
        repository.setWallpaperApplied(true)
    }

    suspend fun restoreIfApplied(context: Context, force: Boolean = false) {
        val app = context.applicationContext as NudgeApplication
        val repository = ReminderRepository(app.database.reminderDao(), app)
        val restoreImage = restoreWallpaperFile(app)
        val needsStaticMigration = restoreImage.isFile && !isScreenSized(app, restoreImage)
        if (!force && !repository.wallpaperApplied.first() && !needsStaticMigration) return
        withContext(Dispatchers.IO) {
            val manager = WallpaperManager.getInstance(app)
            if (restoreImage.isFile) {
                // Normalize older saved images too; prior versions stored the original
                // multi-screen photo, which made launchers pan it while changing pages.
                val staticImage = File(app.filesDir, "$RESTORE_WALLPAPER_FILE.static")
                if (normalizeWallpaperImage(app, { restoreImage.inputStream() }, staticImage)) {
                    staticImage.inputStream().use { input ->
                        manager.setStream(
                            input,
                            Rect(0, 0, app.resources.displayMetrics.widthPixels, app.resources.displayMetrics.heightPixels),
                            false,
                            WallpaperManager.FLAG_SYSTEM
                        )
                    }
                    staticImage.copyTo(restoreImage, overwrite = true)
                    staticImage.delete()
                } else {
                    restoreImage.inputStream().use { input ->
                        manager.setStream(input, null, false, WallpaperManager.FLAG_SYSTEM)
                    }
                }
            } else {
                manager.clear(WallpaperManager.FLAG_SYSTEM)
            }
        }
        repository.setWallpaperApplied(false)
    }

    private fun restoreWallpaperFile(context: Context) = File(context.applicationContext.filesDir, RESTORE_WALLPAPER_FILE)

    private fun isScreenSized(context: Context, image: File): Boolean {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        return try {
            image.inputStream().use { BitmapFactory.decodeStream(it, null, options) }
            options.outWidth == context.resources.displayMetrics.widthPixels &&
                options.outHeight == context.resources.displayMetrics.heightPixels
        } catch (_: Exception) {
            false
        }
    }

    private fun normalizeWallpaperImage(
        context: Context,
        openInput: () -> java.io.InputStream?,
        destination: File
    ): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        try {
            val boundsInput = openInput() ?: return false
            boundsInput.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false

            val metrics = context.resources.displayMetrics
            val targetWidth = metrics.widthPixels.coerceAtLeast(1)
            val targetHeight = metrics.heightPixels.coerceAtLeast(1)
            val temporary = File(destination.parentFile, "${destination.name}.tmp")
            val fitScale = max(targetWidth.toFloat() / bounds.outWidth, targetHeight.toFloat() / bounds.outHeight)
            var sampleSize = 1
            while (sampleSize * 2 <= (1f / fitScale).toInt().coerceAtLeast(1)) sampleSize *= 2

            val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = openInput()?.use { BitmapFactory.decodeStream(it, null, decodeOptions) } ?: return false
            try {
                val targetAspect = targetWidth.toFloat() / targetHeight
                val sourceAspect = decoded.width.toFloat() / decoded.height
                val cropWidth: Int
                val cropHeight: Int
                if (sourceAspect > targetAspect) {
                    cropHeight = decoded.height
                    cropWidth = (cropHeight * targetAspect).roundToInt().coerceIn(1, decoded.width)
                } else {
                    cropWidth = decoded.width
                    cropHeight = (cropWidth / targetAspect).roundToInt().coerceIn(1, decoded.height)
                }
                val cropLeft = (decoded.width - cropWidth) / 2
                val cropTop = (decoded.height - cropHeight) / 2
                val cropped = Bitmap.createBitmap(decoded, cropLeft, cropTop, cropWidth, cropHeight)
                try {
                    val outputBitmap = if (cropped.width == targetWidth && cropped.height == targetHeight) {
                        cropped
                    } else {
                        Bitmap.createScaledBitmap(cropped, targetWidth, targetHeight, true)
                    }
                    try {
                        val encoded = FileOutputStream(temporary).use { output ->
                            outputBitmap.compress(Bitmap.CompressFormat.JPEG, 95, output)
                        }
                        if (!encoded) {
                            temporary.delete()
                            return false
                        }
                        if (!temporary.renameTo(destination)) {
                            temporary.copyTo(destination, overwrite = true)
                            temporary.delete()
                        }
                        return true
                    } finally {
                        if (outputBitmap !== cropped) outputBitmap.recycle()
                    }
                } finally {
                    if (cropped !== decoded) cropped.recycle()
                }
            } finally {
                decoded.recycle()
            }
        } catch (_: Exception) {
            File(destination.parentFile, "${destination.name}.tmp").delete()
            return false
        }
    }

    private fun apply(context: Context, reminders: List<Reminder>, dark: Boolean) {
        val manager = WallpaperManager.getInstance(context)
        val metrics = context.resources.displayMetrics
        // A multi-screen wallpaper lets launchers pan it as the user changes home pages.
        // Render exactly one viewport so there is no extra horizontal area to scroll.
        val width = metrics.widthPixels.coerceAtLeast(1)
        val height = metrics.heightPixels.coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            drawWallpaper(Canvas(bitmap), width, height, reminders, dark)
            manager.setBitmap(
                bitmap,
                Rect(0, 0, width, height),
                false,
                WallpaperManager.FLAG_SYSTEM
            )
        } finally {
            bitmap.recycle()
        }
    }

    private fun drawWallpaper(canvas: Canvas, width: Int, height: Int, reminders: List<Reminder>, dark: Boolean) {
        val bg = if (dark) 0xFF1D1E1B.toInt() else 0xFFF7F6F2.toInt()
        val ink = if (dark) 0xFFECEBE5.toInt() else 0xFF252522.toInt()
        val muted = if (dark) 0xFFAAA99F.toInt() else 0xFF77736C.toInt()
        val accent = if (dark) 0xFFB6C5AA.toInt() else 0xFF64745D.toInt()
        canvas.drawColor(bg)

        drawPage(canvas, 0f, width.toFloat(), height, reminders, ink, muted, accent)
    }

    private fun drawPage(canvas: Canvas, pageLeft: Float, viewportWidth: Float, height: Int, reminders: List<Reminder>, ink: Int, muted: Int, accent: Int) {
        val scale = viewportWidth / 440f
        val left = pageLeft + viewportWidth * 0.11f
        val contentWidth = viewportWidth * 0.78f
        val brandPaint = paint(muted, 12f * scale, Typeface.create("sans-serif-medium", Typeface.NORMAL))
        brandPaint.letterSpacing = 0.18f
        canvas.drawText("NUDGE", left, height * 0.255f, brandPaint)

        val headingPaint = paint(ink, 35f * scale, Typeface.create("sans-serif", Typeface.NORMAL))
        canvas.drawText("Remember", left, height * 0.305f, headingPaint)

        val bodyPaint = paint(ink, 17f * scale, Typeface.create("sans-serif", Typeface.NORMAL))
        val startY = height * 0.355f
        val textLeft = left + 10f * scale
        val textWidth = contentWidth - 10f * scale
        var y = startY
        val lineHeight = 24f * scale
        val rowGap = 25f * scale
        val markerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            alpha = 64
            strokeWidth = 1f * scale
        }

        reminders.take(5).forEachIndexed { index, reminder ->
            val lines = wrap(reminder.text, bodyPaint, textWidth, 2)
            val blockHeight = max(lineHeight, lines.size * lineHeight)
            val markerTop = y - bodyPaint.textSize * 0.68f
            val markerBottom = markerTop + blockHeight - bodyPaint.textSize * 0.12f
            canvas.drawRoundRect(
                RectF(left, markerTop, left + 3f * scale, markerBottom),
                1.5f * scale,
                1.5f * scale,
                markerPaint
            )
            lines.forEachIndexed { index, line -> canvas.drawText(line, textLeft, y + index * lineHeight, bodyPaint) }
            if (index < reminders.take(5).lastIndex) {
                val dividerY = y + blockHeight + rowGap * 0.48f
                canvas.drawLine(textLeft, dividerY, left + contentWidth, dividerY, dividerPaint)
            }
            y += blockHeight + rowGap
        }

        if (reminders.size > 5) {
            val overflowPaint = paint(muted, 14f * scale, Typeface.create("sans-serif", Typeface.NORMAL))
            canvas.drawText("+${reminders.size - 5} more", textLeft, y, overflowPaint)
        }
    }

    private fun paint(color: Int, size: Float, typeface: Typeface) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        textSize = size
        this.typeface = typeface
        isSubpixelText = true
    }

    private fun wrap(text: String, paint: Paint, width: Float, maxLines: Int): List<String> {
        val words = text.split(Regex("\\s+")).filter(String::isNotBlank)
        val lines = mutableListOf<String>()
        var line = ""
        for (word in words) {
            val candidate = if (line.isEmpty()) word else "$line $word"
            if (paint.measureText(candidate) <= width) {
                line = candidate
            } else {
                if (line.isNotEmpty()) lines += line
                line = word
                if (lines.size == maxLines - 1) break
            }
        }
        if (line.isNotEmpty() && lines.size < maxLines) lines += line
        if (lines.size == maxLines && words.joinToString(" ").length > lines.joinToString(" ").length) {
            var last = lines.last()
            while (last.isNotEmpty() && paint.measureText("$last…") > width) last = last.dropLast(1)
            lines[lines.lastIndex] = "$last…"
        }
        return lines
    }
}
