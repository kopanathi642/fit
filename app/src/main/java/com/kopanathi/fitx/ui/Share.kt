package com.kopanathi.fitx.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.kopanathi.fitx.R
import java.io.File

/** A picture of the person's own character with their streak, for sending to friends. Nothing leaves the phone until they pick an app. */
object Share {
    private const val W = 1080
    private const val H = 1350

    fun card(c: Context, trainer: Bitmap?, number: Int, line: String, name: String): Bitmap {
        val out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val g = Canvas(out)
        g.drawColor(0xFF060A14.toInt())
        val smooth = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (trainer != null) {
            val k = maxOf(W / trainer.width.toFloat(), H * .92f / trainer.height)
            val w = (W / k).toInt().coerceAtMost(trainer.width)
            val h = (H * .92f / k).toInt().coerceAtMost(trainer.height)
            val x = (trainer.width - w) / 2
            val y = (trainer.height - h) / 2
            g.drawBitmap(trainer, Rect(x, y, x + w, y + h), Rect(0, 0, W, (H * .92f).toInt()), smooth)
        }
        g.drawRect(
            0f,
            H * .45f,
            W.toFloat(),
            H.toFloat(),
            Paint().apply {
                shader = LinearGradient(
                    0f,
                    H * .45f,
                    0f,
                    H * .92f,
                    0x00060A14,
                    0xFF060A14.toInt(),
                    Shader.TileMode.CLAMP
                )
            }
        )
        val bold = ResourcesCompat.getFont(c, R.font.rajdhani_700)

        fun ink(size: Float, color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = bold
            textSize = size
            this.color = color
        }
        val big = ink(300f, 0xFFFF8A4C.toInt())
        g.drawText("$number", 64f, H - 190f, big)
        val left = 64f + big.measureText("$number") + 36f
        val small = ink(62f, 0xFFEDF3FF.toInt())
        var y = H - 300f
        line.split("\n").forEach {
            g.drawText(it, left, y, small)
            y += 66f
        }
        g.drawText(if (name.isBlank()) "FitX" else "$name trains with FitX", 64f, H - 74f, ink(46f, 0xFFB4F656.toInt()))
        return out
    }

    fun streak(m: Model, c: Context, number: Int, name: String) = m.trainer.picture { pic ->
        runCatching {
            val f = File(c.cacheDir, "exports").apply { mkdirs() }.resolve("fitx-streak.jpg")
            f.outputStream().use {
                card(
                    c,
                    pic,
                    number,
                    if (number == 1) "workout done.\nMy streak starts here." else "planned workouts\nin a row",
                    name
                ).compress(Bitmap.CompressFormat.JPEG, 92, it)
            }
            val uri = FileProvider.getUriForFile(c, c.packageName + ".files", f)
            c.startActivity(
                Intent.createChooser(
                    Intent(
                        Intent.ACTION_SEND
                    ).setType(
                        "image/jpeg"
                    ).putExtra(
                        Intent.EXTRA_STREAM,
                        uri
                    ).putExtra(
                        Intent.EXTRA_TEXT,
                        "My FitX streak: $number"
                    ).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                    "Share my streak"
                )
            )
        }.onFailure { m.notice = "The picture could not be made. Please try again." }
    }
}
