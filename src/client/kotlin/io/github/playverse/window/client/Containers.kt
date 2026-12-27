package io.github.playverse.window.client

import icyllis.modernui.core.Context
import icyllis.modernui.graphics.drawable.ColorDrawable
import icyllis.modernui.view.Gravity
import icyllis.modernui.view.MeasureSpec
import icyllis.modernui.view.View
import icyllis.modernui.view.ViewGroup
import icyllis.modernui.view.ViewGroup.LayoutParams.MATCH_PARENT
import icyllis.modernui.view.ViewGroup.LayoutParams.WRAP_CONTENT
import icyllis.modernui.widget.FrameLayout
import icyllis.modernui.widget.LinearLayout
import icyllis.modernui.widget.ScrollView
import icyllis.modernui.widget.TextView
import io.github.playverse.window.api.Element
import io.github.playverse.window.api.Widget
import io.github.playverse.window.api.WidgetTypes
import kotlin.math.max
import kotlin.math.min

private val NARROW = setOf("button", "check_box", "switch", "image")
private val WIDE = setOf("text_field", "password_field", "text_area", "slider", "progress_bar", "scroll", "tabs", "texture", "choices", "panel")

internal fun registerContainers() {
    WidgetTypes.register("column") { Widget(box(it as LayoutElement, true)) }
    WidgetTypes.register("row") { Widget(box(it as LayoutElement, false)) }
    WidgetTypes.register("scroll") { element ->
        val scroll = ScrollView(element.context)
        scroll.isFillViewport = true
        scroll.addView(box(element as LayoutElement, true), MATCH_PARENT, WRAP_CONTENT)
        Widget(scroll)
    }
    WidgetTypes.register("flow") { element ->
        val flow = FlowPanel(element.context, element.dp("gap", 6))
        flow.pad(element)
        element.children().forEach { (child, widget) -> flow.addView(widget.view, child.size("width"), child.size("height")) }
        Widget(flow)
    }
    WidgetTypes.register("grid", ::createGrid)
    WidgetTypes.register("border", ::createBorder)
    WidgetTypes.register("group", ::createGroup)
    WidgetTypes.register("tabs", ::Tabs)
    WidgetTypes.register("panel", ::PanelWidget)
}

private fun Element.dp(name: String, default: Int) = context.dp(int(name, default))

private fun Element.size(name: String) = if (has(name)) dp(name, 0) else WRAP_CONTENT

private fun View.pad(element: Element, default: Int = 0) {
    val padding = element.dp("padding", default)
    setPadding(padding, padding, padding, padding)
}

private fun box(element: LayoutElement, isVertical: Boolean): LinearLayout {
    val box = LinearLayout(element.context)
    box.orientation = if (isVertical) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
    box.pad(element)
    val gap = element.dp("gap", 6)
    element.children().forEachIndexed { i, (child, widget) ->
        val params = boxParams(child as LayoutElement, isVertical)
        if (i > 0) if (isVertical) params.topMargin = gap else params.marginStart = gap
        box.addView(widget.view, params)
    }
    return box
}

private fun boxParams(child: LayoutElement, isVertical: Boolean): LinearLayout.LayoutParams {
    val isSpacer = child.type == "spacer"
    val isSeparator = child.type == "separator"
    val along = if (isVertical) "height" else "width"
    val across = if (isVertical) "width" else "height"
    val align = child.string("align", if (isSeparator || isVertical && child.type !in NARROW) "fill" else if (isVertical) "start" else "center")
    val weight = child.int("weight", if (child.has(along)) 0 else if (isSpacer || !isVertical && child.type in WIDE) 1 else 0)
    val alongSize = if (weight > 0) 0 else if (isSeparator) max(1, child.context.dp(1)) else child.size(along)
    val acrossSize = when {
        child.has(across) -> child.size(across)
        isSpacer -> 0
        align == "fill" -> MATCH_PARENT
        else -> WRAP_CONTENT
    }
    val params = if (isVertical) LinearLayout.LayoutParams(acrossSize, alongSize, weight.toFloat())
    else LinearLayout.LayoutParams(alongSize, acrossSize, weight.toFloat())
    params.gravity = when (align) {
        "start", "fill" -> if (isVertical) Gravity.START else Gravity.TOP
        "center" -> if (isVertical) Gravity.CENTER_HORIZONTAL else Gravity.CENTER_VERTICAL
        "end" -> if (isVertical) Gravity.END else Gravity.BOTTOM
        else -> child.fail("align", "start, center, end or fill")
    }
    return params
}

private fun createGrid(element: Element): Widget {
    val columns = element.int("columns", 2)
    if (columns < 1) (element as LayoutElement).fail("columns", "at least 1")
    val stretch = if (element.has("stretch")) (element as LayoutElement).ints("stretch").toSet() else (0 until columns).toSet()
    val grid = GridPanel(element.context, columns, stretch, element.dp("gap", 6))
    grid.pad(element)
    element.children().forEach { (child, widget) ->
        val width = if (child.has("width")) child.size("width") else if ((child as LayoutElement).type in NARROW) WRAP_CONTENT else MATCH_PARENT
        grid.addView(widget.view, width, child.size("height"))
    }
    return Widget(grid)
}

private fun createBorder(element: Element): Widget {
    val gap = element.dp("gap", 6)
    val column = LinearLayout(element.context)
    column.orientation = LinearLayout.VERTICAL
    column.pad(element)
    val row = LinearLayout(element.context)
    fun side(name: String) = if (element.has(name)) element.child(name) else null

    side("north")?.let { (child, widget) ->
        column.addView(widget.view, LinearLayout.LayoutParams(MATCH_PARENT, child.size("height")).also { it.bottomMargin = gap })
    }
    column.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
    side("west")?.let { (child, widget) -> row.addView(widget.view, LinearLayout.LayoutParams(child.size("width"), MATCH_PARENT).also { it.marginEnd = gap }) }
    val center = side("center")?.second?.view ?: View(element.context)
    row.addView(center, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f))
    side("east")?.let { (child, widget) -> row.addView(widget.view, LinearLayout.LayoutParams(child.size("width"), MATCH_PARENT).also { it.marginStart = gap }) }
    side("south")?.let { (child, widget) ->
        column.addView(widget.view, LinearLayout.LayoutParams(MATCH_PARENT, child.size("height")).also { it.topMargin = gap })
    }
    return Widget(column)
}

private fun createGroup(element: Element): Widget {
    val context = element.context
    val title = TextView(context)
    val style = (element as LayoutElement).style
    style.text(title, size = 13)
    title.text = element.text("title")
    title.background = ColorDrawable(style.color("panel"))
    title.setPadding(context.dp(4), 0, context.dp(4), 0)
    title.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED)
    val titleHeight = if (title.text.isEmpty()) 0 else title.measuredHeight

    val box = box(element, true)
    if (!element.has("padding")) box.pad(element, 8)
    val frame = FrameLayout(context)
    val stroke = max(1, context.dp(1))
    frame.background = Skin { brush ->
        val top = brush.bounds.top + titleHeight / 2
        if (style.isMaterial) {
            brush.round(style.color("border_light"), context.dp(6), top = top)
            brush.round(style.color("panel"), context.dp(6), stroke, top = top)
        } else brush.outline(style.color("border_light"), stroke, top = top)
    }
    frame.addView(box, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT).also { it.topMargin = titleHeight / 2 + if (titleHeight > 0) context.dp(4) else 0 })
    if (titleHeight > 0) frame.addView(title, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).also { it.marginStart = context.dp(8) })
    return object : Widget(frame) {
        override fun setText(text: String) {
            title.text = text
        }
    }
}

/** Shows what [OpenWindow.setContent] puts in it. */
internal class PanelWidget(element: Element) : Widget(FrameLayout(element.context)) {

    private val id = (element as LayoutElement).id
    private val builder = (element as LayoutElement).builder
    private val panel = view as FrameLayout

    init {
        show(builder)
    }

    fun rebuild() {
        val window = builder.window
        val inner = WindowBuilder(builder.context, window, builder.style)
        try {
            val old = panel.getChildAt(0)
            show(inner)
            window.replace(panel, inner.widgets)
            old?.let(panel::removeView)
        } catch (e: LayoutException) {
            LOGGER.error("Cannot show panel {} of window {}: {}", id, window.id, e.message)
            window.replace(panel, emptyMap())
            panel.removeAllViews()
            panel.addView(TextView(builder.context).also {
                builder.style.text(it, builder.style.color("error"))
                it.text = e.message
            })
        }
    }

    private fun show(builder: WindowBuilder) {
        val (element, widget) = builder.build(builder.window.contentOf(id) ?: return, id.orEmpty())
        element.warnUnused()
        panel.addView(widget.view, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
    }
}

/** Pages that are switched with the tabs above them. The value is the index of the shown page. */
private class Tabs(private val element: Element) : Widget(LinearLayout(element.context)) {

    private val style = (element as LayoutElement).style
    private val pages = element.children()
    private val headers = pages.mapIndexed { i, (page, _) -> header(page.text("title"), i) }
    private var selected = 0

    override val value get() = selected

    init {
        val root = view as LinearLayout
        root.orientation = LinearLayout.VERTICAL
        val bar = LinearLayout(element.context)
        headers.forEach { bar.addView(it, if (style.isMaterial) LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f) else LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT)) }
        root.addView(bar, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        val body = FrameLayout(element.context)
        if (!style.isMaterial) {
            val padding = element.context.dp(8)
            body.setPadding(padding, padding, padding, padding)
            body.background = Skin { it.outline(style.color("border"), max(1, element.context.dp(1))) }
        } else body.setPadding(0, element.context.dp(8), 0, 0)
        for ((_, page) in pages) body.addView(page.view, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        root.addView(body, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        select(element.int("value"))
        for ((_, page) in pages) page.onVisibilityChange = { select(selected) }
    }

    private fun header(text: String, index: Int): TextView {
        val context = element.context
        val header = TextView(context)
        style.text(header)
        header.text = text
        val stroke = max(1, context.dp(1))
        if (style.isMaterial) {
            header.gravity = Gravity.CENTER
            header.setPadding(context.dp(12), context.dp(14), context.dp(12), context.dp(14))
            header.background = Skin { brush ->
                val bounds = brush.bounds
                if (isHovered) brush.fill(style.hover())
                brush.fill(style.color("border_light"), top = bounds.bottom - stroke)
                if (index != selected) return@Skin
                val half = context.dp(28)
                brush.round(style.color("accent"), context.dp(2), left = bounds.centerX() - half, top = bounds.bottom - context.dp(3), right = bounds.centerX() + half)
            }
        } else {
            header.setPadding(context.dp(12), context.dp(4), context.dp(12), context.dp(4))
            header.background = Skin { brush ->
                if (index == selected) brush.fill(style.color("selection")) else brush.gradient(style.color("button_top"), style.color("button_bottom"))
                brush.outline(style.color("border"), stroke, bottom = brush.bounds.bottom + context.dp(1))
            }
        }
        header.setOnClickListener {
            if (index == selected) return@setOnClickListener
            select(index)
            element.changed(index)
        }
        return header
    }

    private fun select(index: Int) {
        if (pages.isEmpty()) return
        val visible = pages.indices.filter { pages[it].second.isVisible }
        selected = index.takeIf { it in visible } ?: visible.firstOrNull() ?: index.coerceIn(pages.indices)
        // Invisible pages keep their size, so the window does not change with the tab.
        pages.forEachIndexed { i, (_, page) ->
            page.view.visibility = if (!page.isVisible) View.GONE else if (i == selected) View.VISIBLE else View.INVISIBLE
            headers[i].visibility = if (page.isVisible) View.VISIBLE else View.GONE
            if (style.isMaterial) headers[i].setTextColor(style.color(if (i == selected) "accent" else "on_surface_variant"))
            headers[i].invalidate()
        }
    }

    override fun setValue(value: Any) = select((value as Number).toInt())

    override fun setItems(items: List<String>) = headers.zip(items).forEach { (header, text) -> header.text = text }

    override fun setEnabled(isEnabled: Boolean) = headers.forEach { it.isEnabled = isEnabled }
}

/** Lays out children in rows, wrapping when a row is full. */
private class FlowPanel(context: Context, private val gap: Int) : ViewGroup(context) {

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val limit = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED) Int.MAX_VALUE else MeasureSpec.getSize(widthMeasureSpec)
        measureChildren(widthMeasureSpec, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        var right = 0
        var bottom = 0
        arrange(limit) { child, x, y ->
            right = max(right, x + child.measuredWidth)
            bottom = max(bottom, y + child.measuredHeight)
        }
        setMeasuredDimension(resolveSize(right + paddingRight, widthMeasureSpec), resolveSize(bottom + paddingBottom, heightMeasureSpec))
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) =
        arrange(right - left) { child, x, y -> child.layout(x, y, x + child.measuredWidth, y + child.measuredHeight) }

    private inline fun arrange(width: Int, place: (View, Int, Int) -> Unit) {
        var y = paddingTop
        for (row in rows(width - paddingLeft - paddingRight)) {
            val height = row.maxOf { it.measuredHeight }
            var x = paddingLeft
            for (child in row) {
                place(child, x, y + (height - child.measuredHeight) / 2)
                x += child.measuredWidth + gap
            }
            y += height + gap
        }
    }

    private fun rows(width: Int): List<List<View>> {
        val rows = ArrayList<ArrayList<View>>()
        var used = 0
        for (child in (0 until childCount).map(::getChildAt).filter { it.visibility != GONE }) {
            if (rows.isEmpty() || used + gap + child.measuredWidth > width) {
                rows += ArrayList<View>()
                used = -gap
            }
            rows.last() += child
            used += gap + child.measuredWidth
        }
        return rows
    }
}

/** Columns as wide as their widest cell. The columns in [stretch] share the rest of the width. */
private class GridPanel(context: Context, private val columns: Int, private val stretch: Set<Int>, private val gap: Int) : ViewGroup(context) {

    private var widths = IntArray(columns)

    private val cells get() = (0 until childCount).map(::getChildAt).filter { it.visibility != GONE }
    private val rows get() = cells.chunked(columns)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val free = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        val gaps = gap * (columns - 1) + paddingLeft + paddingRight
        widths = IntArray(columns)
        cells.forEachIndexed { i, cell ->
            cell.measure(if (cell.layoutParams.width > 0) exactly(cell.layoutParams.width) else free, free)
            widths[i % columns] = max(widths[i % columns], cell.measuredWidth)
        }
        val natural = widths.sum() + gaps
        val mode = MeasureSpec.getMode(widthMeasureSpec)
        val size = MeasureSpec.getSize(widthMeasureSpec)
        val width = if (mode == MeasureSpec.EXACTLY) size else if (mode == MeasureSpec.AT_MOST) min(size, natural) else natural
        val stretched = stretch.filter { it in 0 until columns }
        stretched.forEachIndexed { i, column ->
            val extra = width - gaps - widths.sum()
            widths[column] = max(0, widths[column] + extra / (stretched.size - i))
        }
        cells.forEachIndexed { i, cell ->
            val column = widths[i % columns]
            val params = cell.layoutParams
            val spec = if (params.width == MATCH_PARENT) exactly(column) else if (params.width > 0) exactly(min(params.width, column)) else MeasureSpec.makeMeasureSpec(column, MeasureSpec.AT_MOST)
            cell.measure(spec, if (params.height > 0) exactly(params.height) else free)
        }
        val rows = rows
        val height = rows.sumOf { row -> row.maxOf { it.measuredHeight } } + gap * max(0, rows.size - 1) + paddingTop + paddingBottom
        setMeasuredDimension(width, resolveSize(height, heightMeasureSpec))
    }

    private fun exactly(size: Int) = MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY)

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        var y = paddingTop
        for (row in rows) {
            val rowHeight = row.maxOf { it.measuredHeight }
            var x = paddingLeft
            row.forEachIndexed { column, cell ->
                val cellY = y + (rowHeight - cell.measuredHeight) / 2
                cell.layout(x, cellY, x + cell.measuredWidth, cellY + cell.measuredHeight)
                x += widths[column] + gap
            }
            y += rowHeight + gap
        }
    }
}
