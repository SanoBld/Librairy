package com.sanobld.suite.weather.android

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Typeface
import androidx.core.graphics.createBitmap
import com.sanobld.suite.weather.data.Fall
import com.sanobld.suite.weather.data.Sky
import kotlin.math.cos
import kotlin.math.sin

private const val SIDE = 192

/** The sky of now as a small picture: a widget cannot draw with Compose. Drawn on a grid of 24. */
internal fun skyPicture(sky: Sky, day: Boolean, ink: Int, accent: Int): Bitmap {
    val bitmap = createBitmap(SIDE, SIDE)
    val c = Canvas(bitmap)
    c.scale(SIDE / 24f, SIDE / 24f)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; strokeWidth = 1.8f }
    val clouded = sky.clouds >= 0.25f
    if (sky.open) {
        paint.color = accent
        val x = if (clouded) 16f else 12f
        val y = if (clouded) 8f else 12f
        val r = if (clouded) 4f else 5.5f
        if (day) {
            c.drawCircle(x, y, r, paint)
            for (i in 0 until 8) {
                val a = i * Math.PI.toFloat() / 4
                c.drawLine(x + cos(a) * (r + 2), y + sin(a) * (r + 2), x + cos(a) * (r + 3.5f), y + sin(a) * (r + 3.5f), paint)
            }
        } else {
            c.drawCircle(x, y, r + 1, paint)
            paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            c.drawCircle(x + r * 0.6f, y - r * 0.4f, r, paint)
            paint.xfermode = null
        }
    }
    paint.color = ink
    if (sky.fog) for (i in 0..3) c.drawLine(4f + i % 2 * 2, 7f + i * 3.5f, 18f + i % 2 * 2, 7f + i * 3.5f, paint)
    else if (clouded) {
        val low = if (sky.fall != Fall.None || sky.thunder) -3f else 0f
        val cloud = Path().apply {
            addCircle(8f, 14f + low, 4f, Path.Direction.CW)
            addCircle(12.5f, 11.5f + low, 5f, Path.Direction.CW)
            addCircle(17f, 14.5f + low, 3.5f, Path.Direction.CW)
            addRect(8f, 14f + low, 17f, 18f + low, Path.Direction.CW)
        }
        c.drawPath(cloud, paint)
    }
    if (sky.thunder) {
        paint.color = accent
        c.drawPath(Path().apply { moveTo(13f, 15f); lineTo(9f, 19.5f); lineTo(12f, 19.5f); lineTo(10.5f, 23.5f); lineTo(15.5f, 18f); lineTo(12.5f, 18f); close() }, paint)
    } else if (sky.fall != Fall.None) for (i in 0..2) {
        val x = 8f + i * 4.5f
        if (sky.fall == Fall.Snow || sky.fall == Fall.Sleet && i == 1) c.drawCircle(x, 20f + i % 2 * 1.5f, 1.3f, paint)
        else c.drawLine(x, 18.5f, x - 1.5f, 22f, paint)
    }
    return bitmap
}

/** A number written large, to be turned into points. */
internal fun textPicture(text: String, ink: Int): Bitmap {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; textSize = 130f; typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD) }
    val bitmap = createBitmap(paint.measureText(text).toInt().coerceAtLeast(1) + 8, 110)
    Canvas(bitmap).drawText(text, 4f, 102f, paint)
    return bitmap
}

private const val PITCH = 8

/** A drawing of the app in big points. */
internal fun glyphPicture(glyph: List<String>, ink: Int): Bitmap {
    val cell = SIDE / glyph[0].length
    val out = createBitmap(glyph[0].length * cell, glyph.size * cell)
    val c = Canvas(out)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink }
    glyph.forEachIndexed { y, row -> row.forEachIndexed { x, p -> if (p == '#') c.drawCircle((x + 0.5f) * cell, (y + 0.5f) * cell, cell * 0.49f, paint) } }
    return out
}

/** The picture seen through a grid of points, as in the app: one point wherever something is drawn under it. */
internal fun dotted(source: Bitmap, ink: Int, accent: Int): Bitmap {
    val out = createBitmap(source.width, source.height)
    val c = Canvas(out)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    for (y in PITCH / 2 until source.height step PITCH) for (x in PITCH / 2 until source.width step PITCH) {
        val under = source.getPixel(x, y)
        if (Color.alpha(under) < 128) continue
        paint.color = if (under or 0x00ffffff.inv() == accent) accent else ink
        c.drawCircle(x.toFloat(), y.toFloat(), PITCH * 0.42f, paint)
    }
    return out
}
