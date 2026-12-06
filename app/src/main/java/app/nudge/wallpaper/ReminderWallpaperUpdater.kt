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
import app.nudge.data.WallpaperStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

object ReminderWallpaperUpdater {
    private const val RESTORE_WALLPAPER_FILE = "nudge_restore_home_wallpaper"
    private val wallpaperUpdateMutex = Mutex()

    fun hasRestoreWallpaper(context: Context): Boolean = restoreWallpaperFile(context).isFile

    suspend fun saveRestoreWallpaper(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        normalizeWallpaperImage(app, { app.contentResolver.openInputStream(uri) }, restoreWallpaperFile(app))
    }

    suspend fun refreshIfEnabled(context: Context, clearWhenEmpty: Boolean = true) = wallpaperUpdateMutex.withLock {
        refreshIfEnabledLocked(context, clearWhenEmpty)
    }

    private suspend fun refreshIfEnabledLocked(context: Context, clearWhenEmpty: Boolean) {
        val app = context.applicationContext as NudgeApplication
        val repository = ReminderRepository(app.database.reminderDao(), app)
        if (!repository.wallpaperEnabled.first()) {
            // A saved restore image may have been stored as a multi-screen image
            // by an older build. Keep the user's wallpaper static even when Nudge's
            // automatic reminder wallpaper is currently disabled.
            if (clearWhenEmpty && repository.active.first().isEmpty()) restoreIfAppliedLocked(context)
            return
        }
        val reminders = repository.active.first()
        if (reminders.isEmpty()) {
            if (clearWhenEmpty) restoreIfAppliedLocked(context)
            return
        }
        val dark = repository.darkTheme.first()
        val style = repository.wallpaperStyle.first()
        withContext(Dispatchers.IO) { apply(app, reminders, dark, style) }
        repository.setWallpaperApplied(true)
    }

    suspend fun restoreIfApplied(context: Context, force: Boolean = false) = wallpaperUpdateMutex.withLock {
        restoreIfAppliedLocked(context, force)
    }

    private suspend fun restoreIfAppliedLocked(context: Context, force: Boolean = false) {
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

    private fun apply(context: Context, reminders: List<Reminder>, dark: Boolean, style: WallpaperStyle) {
        val manager = WallpaperManager.getInstance(context)
        val metrics = context.resources.displayMetrics
        // A multi-screen wallpaper lets launchers pan it as the user changes home pages.
        // Render exactly one viewport so there is no extra horizontal area to scroll.
        val width = metrics.widthPixels.coerceAtLeast(1)
        val height = metrics.heightPixels.coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            drawWallpaper(Canvas(bitmap), width, height, reminders, dark, style)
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

    private fun drawWallpaper(canvas: Canvas, width: Int, height: Int, reminders: List<Reminder>, dark: Boolean, style: WallpaperStyle) {
        val colors = if (style.background == "DARK" || (style.background == "AUTO" && dark)) {
            WallpaperColors(
                background = 0xFF171A17.toInt(),
                card = 0xFF252A25.toInt(),
                ink = 0xFFF2F3ED.toInt(),
                muted = 0xFFB0B9AC.toInt(),
                accent = 0xFFB6C5AA.toInt()
            )
        } else if (style.background == "GREEN") {
            WallpaperColors(0xFFE9EFE6.toInt(), 0xFFF8FBF5.toInt(), 0xFF283329.toInt(), 0xFF657468.toInt(), 0xFF536B55.toInt())
        } else if (style.background == "PAPER") {
            WallpaperColors(0xFFF4EBDD.toInt(), 0xFFFFF9F0.toInt(), 0xFF352E27.toInt(), 0xFF81766A.toInt(), 0xFF8A6847.toInt())
        } else {
            WallpaperColors(
                background = 0xFFF4F3EE.toInt(),
                card = 0xFFFFFEFB.toInt(),
                ink = 0xFF272B25.toInt(),
                muted = 0xFF74796F.toInt(),
                accent = 0xFF64745D.toInt()
            )
        }
        val styledInk = when (style.textColor) {
            "DARK" -> 0xFF22231F.toInt()
            "LIGHT" -> 0xFFF9F8F2.toInt()
            "ACCENT" -> colors.accent
            else -> colors.ink
        }
        val styledColors = colors.copy(ink = styledInk)
        canvas.drawColor(colors.background)
        drawPage(canvas, width.toFloat(), height, reminders, styledColors, style)
    }

    private data class WallpaperColors(val background: Int, val card: Int, val ink: Int, val muted: Int, val accent: Int)

    private fun drawPage(canvas: Canvas, viewportWidth: Float, height: Int, reminders: List<Reminder>, colors: WallpaperColors, style: WallpaperStyle) {
        val scale = viewportWidth / 440f
        val left = viewportWidth * 0.10f
        val contentWidth = viewportWidth * 0.80f
        val brandPaint = paint(colors.muted, 11f * scale, Typeface.create("sans-serif-medium", Typeface.NORMAL))
        brandPaint.letterSpacing = 0.18f
        canvas.drawText("N U D G E", left, height * 0.245f, brandPaint)

        val headingPaint = paint(colors.ink, 32f * scale * style.fontScale, Typeface.create("sans-serif-medium", Typeface.NORMAL))
        val textAlign = when (style.alignment) {
            "CENTER" -> Paint.Align.CENTER
            "RIGHT" -> Paint.Align.RIGHT
            else -> Paint.Align.LEFT
        }
        headingPaint.textAlign = textAlign
        val headingBaseline = height * 0.302f
        val alignedX = when (textAlign) {
            Paint.Align.CENTER -> left + contentWidth / 2f
            Paint.Align.RIGHT -> left + contentWidth
            else -> left
        }
        canvas.drawText("Remember", alignedX, headingBaseline, headingPaint)

        val countText = "${reminders.size} ${if (reminders.size == 1) "NUDGE" else "NUDGES"}"
        val countPaint = paint(colors.accent, 10f * scale, Typeface.create("sans-serif-medium", Typeface.NORMAL))
        countPaint.textAlign = Paint.Align.CENTER
        val countChipWidth = countPaint.measureText(countText) + 20f * scale
        val countChipHeight = 25f * scale
        val chipCenterX = left + contentWidth - countChipWidth / 2f
        val chipCenterY = headingBaseline - headingPaint.textSize * 0.38f
        val chipRect = RectF(
            chipCenterX - countChipWidth / 2f,
            chipCenterY - countChipHeight / 2f,
            chipCenterX + countChipWidth / 2f,
            chipCenterY + countChipHeight / 2f
        )
        val chipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.accent
            alpha = if (darkenForContrast(colors.background)) 36 else 28
        }
        canvas.drawRoundRect(chipRect, countChipHeight / 2f, countChipHeight / 2f, chipPaint)
        canvas.drawText(countText, chipCenterX, chipCenterY - (countPaint.ascent() + countPaint.descent()) / 2f, countPaint)

        val labelPaint = paint(colors.muted, 11f * scale, Typeface.create("sans-serif-medium", Typeface.NORMAL))
        labelPaint.letterSpacing = 0.08f
        canvas.drawText("YOUR LIST", left, height * 0.337f, labelPaint)

        val bodyPaint = paint(colors.ink, 16f * scale * style.fontScale, Typeface.create("sans-serif", Typeface.NORMAL))
        bodyPaint.textAlign = textAlign
        val lineHeight = 22f * scale
        val horizontalPadding = 17f * scale
        val verticalPadding = 14f * scale
        val checkboxSize = 16f * scale
        val checkboxTextGap = 13f * scale
        val textLeft = left + horizontalPadding + checkboxSize + checkboxTextGap
        val textWidth = contentWidth - (textLeft - left) - horizontalPadding
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colors.card }
        val checkboxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.accent
            this.style = Paint.Style.STROKE
            strokeWidth = 1.4f * scale
        }
        val cardTop = height * 0.36f
        val cardGap = 9f * scale
        var top = cardTop

        reminders.take(5).forEach { reminder ->
            val important = reminder.important
            val itemPaint = if (important) paint(colors.ink, 16f * scale * style.fontScale, Typeface.create("sans-serif-medium", Typeface.NORMAL)).apply { this.textAlign = textAlign } else bodyPaint
            val itemLines = wrap(reminder.text, itemPaint, textWidth, 2)
            val textBlockHeight = max(lineHeight, itemLines.size * lineHeight)
            val cardHeight = textBlockHeight + verticalPadding * 2f
            val cardRect = RectF(left, top, left + contentWidth, top + cardHeight)
            val cornerRadius = 15f * scale
            canvas.drawRoundRect(cardRect, cornerRadius, cornerRadius, cardPaint)
            if (important) {
                val priorityPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colors.accent }
                canvas.drawRoundRect(RectF(left, top, left + 4f * scale, top + cardHeight), cornerRadius, cornerRadius, priorityPaint)
            }

            val checkboxLeft = left + horizontalPadding
            val checkboxTop = top + (cardHeight - checkboxSize) / 2f
            val checkboxRect = RectF(checkboxLeft, checkboxTop, checkboxLeft + checkboxSize, checkboxTop + checkboxSize)
            canvas.drawRoundRect(checkboxRect, 4f * scale, 4f * scale, checkboxPaint)

            val firstBaseline = top + (cardHeight - textBlockHeight) / 2f - itemPaint.ascent()
            val taskTextX = when (textAlign) {
                Paint.Align.CENTER -> left + contentWidth / 2f
                Paint.Align.RIGHT -> left + contentWidth - horizontalPadding
                else -> textLeft
            }
            itemLines.forEachIndexed { lineIndex, line ->
                canvas.drawText(line, taskTextX, firstBaseline + lineIndex * lineHeight, itemPaint)
            }
            top += cardHeight + cardGap
        }

        if (reminders.size > 5) {
            val overflowPaint = paint(colors.muted, 12f * scale, Typeface.create("sans-serif-medium", Typeface.NORMAL))
            canvas.drawText("+${reminders.size - 5} more", textLeft, top - cardGap + 18f * scale, overflowPaint)
        }
    }

    private fun darkenForContrast(color: Int): Boolean = android.graphics.Color.red(color) < 128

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
