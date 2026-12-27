package org.smartiscan.compass

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.Drawable
import android.location.Location
import android.text.SpannableString
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import org.smartiscan.sdk.theme.ThemeManager
import org.smartiscan.ui.Design
import org.smartiscan.ui.Fonts
import org.smartiscan.ui.PageBackground
import kotlin.math.roundToInt

private const val KEY = "app.compass."

internal class CompassPage(ctx: Context, private val theme: ThemeManager) : FrameLayout(ctx) {
    private fun px(n: Int) = Design.px(context, n.toFloat())
    private fun asset(name: String) = theme.getDrawable(KEY + name)
    private val sheet = FrameLayout(ctx)
    private val dial = Dial(ctx)
    private val pointer = ImageView(ctx)
    val info = ImageView(ctx)
    val light = ImageView(ctx)
    val position = LinearLayout(ctx)
    private val cells = List(3) { TextView(ctx) }
    private val rules = List(2) { ImageView(ctx) }
    private val label = TextView(ctx)
    private val words = resources.getStringArray(R.array.directions)
    private var last = -1
    private var numeralSize = 0
    private var topInset = 0
    private val dialSize = px(1080)
    private val dialMargin = px(80)
    private val pointerGap = px(258)
    private val pointerSize = px(90)
    private val lightGap = px(-10)
    private val footerGap = px(5)
    private val lineHeight = px(35)
    private val button = px(113)

    init {
        addView(sheet, LayoutParams(MATCH_PARENT, MATCH_PARENT))
        sheet.addView(dial, LayoutParams(dialSize, dialSize, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        sheet.addView(pointer, LayoutParams(pointerSize, pointerSize, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        info.contentDescription = context.getString(R.string.calibrate)
        sheet.addView(info, LayoutParams(button, button, Gravity.TOP or Gravity.RIGHT).apply {
            topMargin = px(35)
            rightMargin = px(35)
        })
        sheet.addView(light, LayoutParams(button, button, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        label.gravity = Gravity.CENTER
        label.setSingleLine()
        sheet.addView(label, LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM).apply {
            bottomMargin = dialMargin + lineHeight + footerGap
        })
        position.gravity = Gravity.CENTER
        position.orientation = LinearLayout.HORIZONTAL
        position.isBaselineAligned = false
        for (index in cells.indices) {
            if (index > 0) position.addView(rules[index - 1], lineHeight, lineHeight)
            cells[index].setSingleLine()
            cells[index].text = "--"
            position.addView(cells[index], WRAP_CONTENT, WRAP_CONTENT)
        }
        sheet.addView(position, LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = dialMargin
        })
        setOnApplyWindowInsetsListener { _, insets ->
            val bars = insets.getInsets(WindowInsets.Type.statusBars() or WindowInsets.Type.displayCutout())
            val bottom = insets.getInsets(WindowInsets.Type.tappableElement()).bottom
            if (bars.top != topInset || bottom != paddingBottom) {
                topInset = bars.top
                setPadding(0, bars.top, 0, bottom)
            }
            insets
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val available = MeasureSpec.getSize(heightMeasureSpec) - topInset - paddingBottom
        val side = minOf(dialSize, MeasureSpec.getSize(widthMeasureSpec), (available - button * 4).coerceAtLeast(0))
        val y = (available - side - dialMargin) / 2
        (dial.layoutParams as LayoutParams).apply { width = side; height = side; topMargin = y }
        (pointer.layoutParams as LayoutParams).topMargin = (y - pointerGap - pointerSize).coerceAtLeast(0)
        (light.layoutParams as LayoutParams).topMargin = y + side + dialMargin + lightGap
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    fun restyle(enabled: Boolean) {
        val bottomInset = paddingBottom
        background = PageBackground.create(context)
        setPadding(0, topInset, 0, bottomInset)
        sheet.background = asset("background")
        sheet.setPadding(0, 0, 0, 0)
        info.icon(asset("info"), android.R.drawable.ic_menu_info_details)
        pointer.icon(asset("pointer"), android.R.drawable.arrow_up_float)
        setLight(enabled)
        dial.restyle(theme)
        label.typeface = Fonts.typeface(context, Fonts.WEIGHT_BOLD)
        label.setTextSize(TypedValue.COMPLEX_UNIT_PX, Design.textPx(context, 75f))
        numeralSize = Design.textPx(context, 90f).roundToInt()
        label.setTextColor(theme.getColor(KEY + "direction", 0xff616161.toInt()))
        val dim = theme.getColor(KEY + "location", 0x4c000000)
        for (cell in cells) {
            cell.typeface = Fonts.typeface(context, Fonts.WEIGHT_REGULAR)
            cell.setTextColor(dim)
            cell.setTextSize(TypedValue.COMPLEX_UNIT_PX, Design.textPx(context, 25f))
        }
        for (rule in rules) {
            val line = asset("line")
            rule.setImageDrawable(line)
            rule.setBackgroundColor(if (line == null) dim else Color.TRANSPARENT)
            rule.layoutParams.width = if (line == null) px(1) else lineHeight
            val inset = if (line == null) px(16) else 0
            (rule.layoutParams as LinearLayout.LayoutParams).setMargins(inset, 0, inset, 0)
        }
        setLabel(last.coerceAtLeast(0))
        requestLayout()
    }

    private fun ImageView.icon(image: Drawable?, fallback: Int) {
        scaleType = ImageView.ScaleType.FIT_CENTER
        if (image == null) {
            setImageResource(fallback)
            setColorFilter(0xff596473.toInt())
            val inset = px(22)
            setPadding(inset, inset, inset, inset)
        } else {
            clearColorFilter()
            setImageDrawable(image)
            setPadding(0, 0, 0, 0)
        }
    }

    fun setLight(enabled: Boolean) {
        light.contentDescription = context.getString(R.string.light)
        light.isSelected = enabled
        val icon = asset(if (enabled) "light.on" else "light.off")
        light.icon(icon, android.R.drawable.ic_menu_day)
        if (icon == null && enabled) light.setColorFilter(0xffd68a12.toInt())
    }

    fun showPosition(granted: Boolean) {
        position.visibility = if (granted) VISIBLE else INVISIBLE
        if (!granted) location(null)
    }

    fun location(fix: Location?) {
        cells[0].text = if (fix != null && fix.hasAltitude() && fix.altitude.isFinite()) {
            context.getString(R.string.altitude, fix.altitude.toInt())
        } else "--"
        cells[1].text = if (fix == null) "--" else coordinate(fix.latitude, true)
        cells[2].text = if (fix == null) "--" else coordinate(fix.longitude, false)
    }

    fun render(heading: Heading) {
        dial.turn(-heading.degrees, heading.reflection)
        if (last != heading.label) setLabel(heading.label)
    }

    private fun setLabel(value: Int) {
        last = value
        val number = value.toString() + "°"
        val line = context.getString(R.string.heading, words[sector(value)], number)
        val start = line.indexOf(number)
        label.text = SpannableString(line).apply {
            setSpan(AbsoluteSizeSpan(numeralSize), start, start + number.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    fun calibrationContent(): View {
        val body = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val box = FrameLayout(context).apply {
            background = asset("calibration.box")
            setPadding(0, 0, 0, 0)
        }
        val art = asset("calibration.image")
        val illustration = if (art == null) FigureEight(context) else ImageView(context).apply { setImageDrawable(art) }
        box.addView(illustration, LayoutParams(px(475), px(238), Gravity.CENTER))
        val margin = px(45)
        body.addView(box, LinearLayout.LayoutParams(MATCH_PARENT, px(443)).apply { setMargins(margin, margin, margin, 0) })
        val instruction = TextView(context).apply {
            setText(R.string.instructions)
            typeface = Fonts.typeface(context, Fonts.WEIGHT_REGULAR)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, Design.textPx(context, 37.5f))
            setTextColor(theme.getColor(KEY + "instructions", 0x9a000000.toInt()))
            minimumHeight = px(165)
            setPadding(0, 0, 0, px(30))
        }
        body.addView(instruction, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            setMargins(margin, px(30), margin, 0)
        })
        return body
    }
}

private class FigureEight(ctx: Context) : View(ctx) {
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xff578ad9.toInt()
        strokeWidth = Design.pxF(ctx, 7f)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val path = Path()
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val x = w * .5f
        val y = h * .5f
        path.reset()
        path.moveTo(x, y)
        path.cubicTo(x * -.2f, -y * 1.5f, x * -.2f, y * 3.5f, x, y)
        path.cubicTo(x * 2.2f, -y * 1.5f, x * 2.2f, y * 3.5f, x, y)
        path.moveTo(.6f * x, .15f * y)
        path.lineTo(.48f * x, .28f * y)
        path.lineTo(.57f * x, .53f * y)
    }
    override fun onDraw(canvas: Canvas) = canvas.drawPath(path, ink)
}
