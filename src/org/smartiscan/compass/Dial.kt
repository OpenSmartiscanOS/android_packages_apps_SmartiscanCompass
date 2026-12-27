package org.smartiscan.compass

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.view.View
import org.smartiscan.sdk.theme.ThemeManager
import org.smartiscan.ui.Design
import org.smartiscan.ui.Fonts
import kotlin.math.abs

/** Keep the five independent layers cached until the theme generation changes. */
internal class Dial(ctx: Context) : View(ctx) {
    private var rim: Drawable? = null
    private var scale: Drawable? = null
    private var hub: Drawable? = null
    private var shine: Drawable? = null
    private var cross: Drawable? = null
    private var turn = 0f
    private var glint = 0f
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val labels = listOf("N", "30", "60", "E", "120", "150", "S", "210", "240", "W", "300", "330")
    private val cardinal = Design.textPx(ctx, 72f)
    private val numeric = Design.textPx(ctx, 32f)
    private val baseline = Design.pxF(ctx, 1080f)

    fun restyle(theme: ThemeManager) {
        rim = theme.getDrawable("app.compass.rim")
        scale = theme.getDrawable("app.compass.scale")
        hub = theme.getDrawable("app.compass.hub")
        shine = theme.getDrawable("app.compass.shine")
        cross = theme.getDrawable("app.compass.cross")
        ink.typeface = Fonts.typeface(context, Fonts.WEIGHT_MEDIUM)
        bounds()
        invalidate()
    }

    private fun bounds() {
        for (layer in listOf(rim, scale, hub, shine, cross)) layer?.setBounds(0, 0, width, height)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = bounds()

    fun turn(angle: Float, light: Float) {
        if (abs(arc(turn, angle)) < .02f && abs(light - glint) < .02f) return
        turn = angle
        glint = light
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val c = width * .5f
        canvas.save()
        canvas.rotate(glint, c, c)
        if (rim == null) {
            ink.color = 0xffa6b3c1.toInt()
            canvas.drawCircle(c, c, c * .83f, ink)
            ink.color = 0xfffdfdfd.toInt()
            canvas.drawCircle(c, c, c * .81f, ink)
        } else rim?.draw(canvas)
        canvas.restore()
        canvas.save()
        canvas.rotate(turn, c, c)
        if (scale != null) scale?.draw(canvas) else drawScale(canvas, c)
        canvas.restore()
        canvas.save()
        canvas.rotate(glint, c, c)
        hub?.draw(canvas)
        shine?.draw(canvas)
        canvas.restore()
        if (cross == null) {
            ink.color = 0xff697887.toInt()
            ink.strokeWidth = width / 540f
            canvas.drawLine(c * .95f, c, c * 1.05f, c, ink)
            canvas.drawLine(c, c * .95f, c, c * 1.05f, ink)
        } else cross?.draw(canvas)
    }

    private fun drawScale(canvas: Canvas, c: Float) {
        canvas.translate(c, c)
        for (i in 0 until 360) {
            ink.color = if (i == 0) 0xffc1392b.toInt() else 0xff465566.toInt()
            ink.strokeWidth = if (i % 10 == 0) width / 360f else width / 1080f
            val length = when {
                i % 30 == 0 -> .08f
                i % 5 == 0 -> .045f
                else -> .018f
            }
            canvas.drawLine(0f, -.75f * c, 0f, (length - .75f) * c, ink)
            if (i % 30 == 0) {
                ink.textSize = (if (i % 90 == 0) cardinal else numeric) * width / baseline
                canvas.drawText(labels[i / 30], 0f, -.56f * c + ink.textSize * .35f, ink)
            }
            canvas.rotate(1f)
        }
    }
}
