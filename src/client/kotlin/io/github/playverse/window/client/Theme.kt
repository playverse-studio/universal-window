package io.github.playverse.window.client

import com.google.gson.JsonObject
import icyllis.modernui.ModernUI
import icyllis.modernui.R
import icyllis.modernui.core.Context
import icyllis.modernui.graphics.Canvas
import icyllis.modernui.graphics.Paint
import icyllis.modernui.graphics.Rect
import icyllis.modernui.graphics.drawable.Drawable
import icyllis.modernui.graphics.text.FontFamily
import icyllis.modernui.resources.AssetManager
import icyllis.modernui.resources.Resources
import icyllis.modernui.text.Typeface
import icyllis.modernui.util.ColorStateList
import icyllis.modernui.util.DisplayMetrics
import icyllis.modernui.view.ContextThemeWrapper
import icyllis.modernui.widget.TextView
import kotlin.math.max
import kotlin.math.roundToInt

internal fun Context.dp(value: Number): Int = (value.toFloat() * resources.displayMetrics.density).roundToInt()

/** The colors and the kind of widgets of a window. */
internal class Style(val name: String, files: List<JsonObject>) {

    val isMaterial = name != SWING

    private val colors = files.flatMap { it.entrySet() }.mapNotNull { (name, value) ->
        val color = value.takeIf { it.isJsonPrimitive }?.let { parse(it.asString) }
        if (color == null) LOGGER.error("Invalid color {} in style {}: {}", name, this.name, value)
        color?.let { name to it }
    }.toMap()

    private val assets by lazy { MaterialTheme.createAssets(this) }

    fun color(name: String): Int = find(name) ?: throw LayoutException("Unknown color: $name")

    fun find(name: String): Int? = if (name.startsWith("#")) parse(name) else colors[name] ?: MATERIAL_NAMES[name]?.let(colors::get)

    fun text(view: TextView, color: Int = color("text"), size: Int = 14) {
        view.setTextColor(ColorStateList(arrayOf(intArrayOf(R.attr.state_enabled), intArrayOf()), intArrayOf(color, color("text_disabled"))))
        view.textSize = size.toFloat()
        view.typeface = SANS_SERIF
    }

    /** Returns a context for the views of a window, with every dp and sp at [scale] percent of its size. */
    fun context(base: Context, scale: Int): Context {
        if (!isMaterial && scale == 100) return base
        val metrics = DisplayMetrics()
        metrics.setTo(base.resources.displayMetrics)
        metrics.density *= scale / 100f
        metrics.scaledDensity *= scale / 100f
        metrics.densityDpi = (metrics.density * DisplayMetrics.DENSITY_DEFAULT).toInt()
        val theme = Resources(if (isMaterial) assets else AssetManager.getSystem(), metrics, base.resources.configuration).newTheme()
        if (isMaterial) MaterialTheme.apply(theme, this) else theme.setTo(base.theme)
        return ContextThemeWrapper(base, theme)
    }

    companion object {
        const val SWING = "swing"

        // What the names of the Swing style mean in the Material color scheme.
        private val MATERIAL_NAMES = mapOf(
            "panel" to "surface", "text" to "on_surface", "text_disabled" to "outline", "accent" to "primary", "border" to "outline",
            "border_light" to "outline_variant", "field" to "surface_container_low", "selection" to "secondary_container",
            "frame" to "outline", "frame_inactive" to "outline_variant"
        )

        // The default typeface may fall back to a serif font for Korean.
        val SANS_SERIF: Typeface by lazy {
            val families = ModernUI.getSelectedTypeface().families
            val korean = listOf("Pretendard", "Noto Sans KR", "Noto Sans CJK KR", "Malgun Gothic", "Apple SD Gothic Neo")
                .firstNotNullOfOrNull(FontFamily::getSystemFontWithAlias)
            Typeface.createTypeface(*(families.take(1) + listOfNotNull(korean) + families.drop(1)).toTypedArray())
        }

        private fun parse(text: String): Int? {
            val value = text.removePrefix("#").toLongOrNull(16) ?: return null
            return when (text.length) {
                7 -> (value or 0xFF000000).toInt()
                9 -> value.toInt()
                else -> null
            }
        }
    }
}

internal object Styles {

    @Volatile
    private var styles = emptyMap<String, Style>()

    fun load(styles: List<Style>) {
        this.styles = styles.associateBy { it.name }
    }

    operator fun get(name: String): Style = styles[name] ?: throw LayoutException("Unknown style: $name")
}

/** Draws with [draw], and again whenever the state or level changes. */
internal class Skin(private val width: Int = -1, private val height: Int = -1, private val padding: Rect? = null, private val draw: Skin.(Brush) -> Unit) : Drawable() {

    val isEnabled get() = has(R.attr.state_enabled)
    val isPressed get() = has(R.attr.state_pressed)
    val isHovered get() = has(R.attr.state_hovered)
    val isChecked get() = has(R.attr.state_checked)
    val isFocused get() = has(R.attr.state_focused)

    private fun has(state: Int) = state in this.state

    override fun draw(canvas: Canvas) {
        val paint = Paint.obtain()
        draw(Brush(canvas, paint, bounds))
        paint.recycle()
    }

    override fun getIntrinsicWidth() = width
    override fun getIntrinsicHeight() = height
    override fun isStateful() = true

    override fun getPadding(padding: Rect): Boolean {
        this.padding?.let(padding::set)
        return this.padding != null
    }

    override fun onStateChange(state: IntArray): Boolean {
        invalidateSelf()
        return true
    }

    override fun onLevelChange(level: Int): Boolean {
        invalidateSelf()
        return true
    }
}

/** Makes a color see-through, as Material does to show that the mouse is over something. */
internal fun Style.hover() = color("on_surface") and 0xFFFFFF or 0x1F000000

internal class Brush(private val canvas: Canvas, private val paint: Paint, val bounds: Rect) {

    fun fill(color: Int, left: Int = bounds.left, top: Int = bounds.top, right: Int = bounds.right, bottom: Int = bounds.bottom) {
        paint.color = color
        canvas.drawRect(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat(), paint)
    }

    fun outline(color: Int, stroke: Int, left: Int = bounds.left, top: Int = bounds.top, right: Int = bounds.right, bottom: Int = bounds.bottom) {
        fill(color, left, top, right, top + stroke)
        fill(color, left, bottom - stroke, right, bottom)
        fill(color, left, top + stroke, left + stroke, bottom - stroke)
        fill(color, right - stroke, top + stroke, right, bottom - stroke)
    }

    fun round(color: Int, radius: Int, inset: Int = 0, left: Int = bounds.left, top: Int = bounds.top, right: Int = bounds.right, bottom: Int = bounds.bottom) {
        paint.color = color
        canvas.drawRoundRect((left + inset).toFloat(), (top + inset).toFloat(), (right - inset).toFloat(), (bottom - inset).toFloat(), max(0, radius - inset).toFloat(), paint)
    }

    fun gradient(top: Int, bottom: Int) {
        val height = bounds.height()
        for (y in 0 until height) fill(mix(top, bottom, y / height.toFloat()), top = bounds.top + y, bottom = bounds.top + y + 1)
    }

    fun circle(color: Int, radius: Float) {
        paint.color = color
        canvas.drawCircle(bounds.exactCenterX(), bounds.exactCenterY(), radius, paint)
    }

    fun line(color: Int, thickness: Int, vararg points: Pair<Float, Float>) {
        paint.color = color
        points.toList().zipWithNext { (x0, y0), (x1, y1) -> canvas.drawLine(x0, y0, x1, y1, thickness.toFloat(), paint) }
    }

    private fun mix(from: Int, to: Int, ratio: Float): Int {
        var color = 0
        for (shift in 0..24 step 8) {
            val a = from ushr shift and 0xFF
            val b = to ushr shift and 0xFF
            color = color or ((a + (b - a) * ratio).roundToInt() shl shift)
        }
        return color
    }
}

/** The raised look shared by buttons, combo boxes and slider thumbs. */
internal fun Skin.raised(style: Style, brush: Brush, stroke: Int) {
    when {
        !isEnabled -> brush.fill(style.color("panel"))
        isPressed -> brush.fill(style.color("button_pressed"))
        else -> brush.gradient(style.color("button_top"), style.color("button_bottom"))
    }
    brush.outline(style.color(if (isEnabled && (isHovered || isFocused)) "accent" else "border"), stroke)
}
