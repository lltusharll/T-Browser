package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import java.io.File

object ShortcutIconRenderer {
    val paletteHexOptions = listOf(
        "#6B8260", // Sorta Sage
        "#4F6D5A", // Pine Sage
        "#0F766E", // Deep Teal
        "#334155", // Storm Slate
        "#1D4ED8", // Pixel Blue
        "#0369A1", // Ocean
        "#B45309", // Terracotta
        "#4338CA", // Indigo
        "#047857", // Forest
        "#9F1239"  // Clay Rose
    )

    fun parseColorSafe(hex: String?, fallback: Int = Color.parseColor("#6B8260")): Int {
        return try {
            if (hex.isNullOrBlank()) fallback else Color.parseColor(hex)
        } catch (_: Exception) {
            fallback
        }
    }

    fun renderAppIconBitmap(
        label: String,
        emoji: String,
        bgColorHex: String,
        cachedIconPath: String? = null,
        sizePx: Int = 192
    ): Bitmap {
        val output = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val radius = sizePx * 0.24f
        val rectF = RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat())
        val clipPath = Path().apply { addRoundRect(rectF, radius, radius, Path.Direction.CW) }

        canvas.save()
        canvas.clipPath(clipPath)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = parseColorSafe(bgColorHex)
        }
        canvas.drawRect(rectF, bgPaint)

        // Try loading fetched PWA/favicon bitmap if present
        val fetched = cachedIconPath?.let { path ->
            val file = File(path)
            if (file.exists() && file.length() > 0) {
                try {
                    BitmapFactory.decodeFile(path)
                } catch (_: Exception) {
                    null
                }
            } else null
        }

        if (fetched != null) {
            val inset = (sizePx * 0.14f).toInt()
            val dst = Rect(inset, inset, sizePx - inset, sizePx - inset)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(fetched, null, dst, paint)
            fetched.recycle()
        } else {
            val symbol = emoji.trim().takeIf { it.isNotEmpty() && it != "🌐" }
                ?: label.trim().firstOrNull()?.uppercaseChar()?.toString()
                ?: "W"

            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textAlign = Paint.Align.CENTER
                textSize = if (symbol.length == 1 && symbol[0].isLetterOrDigit()) {
                    sizePx * 0.46f
                } else {
                    sizePx * 0.42f
                }
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val fm = textPaint.fontMetrics
            val baseline = sizePx / 2f - (fm.ascent + fm.descent) / 2f
            canvas.drawText(symbol, sizePx / 2f, baseline, textPaint)
        }

        // Subtle inner rim for crisp edge separation on AMOLED dark launchers
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(45, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = sizePx * 0.025f
        }
        canvas.drawRoundRect(
            RectF(
                borderPaint.strokeWidth / 2f,
                borderPaint.strokeWidth / 2f,
                sizePx - borderPaint.strokeWidth / 2f,
                sizePx - borderPaint.strokeWidth / 2f
            ),
            radius,
            radius,
            borderPaint
        )

        canvas.restore()
        return output
    }

    fun getIconDirectory(context: Context): File {
        return File(context.filesDir, "sandbox_icons").apply {
            if (!exists()) mkdirs()
        }
    }
}
