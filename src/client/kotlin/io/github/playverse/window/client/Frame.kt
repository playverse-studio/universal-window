package io.github.playverse.window.client

import icyllis.modernui.core.Context
import icyllis.modernui.text.TextUtils
import icyllis.modernui.view.Gravity
import icyllis.modernui.view.KeyEvent
import icyllis.modernui.view.MeasureSpec
import icyllis.modernui.view.MotionEvent
import icyllis.modernui.view.View
import icyllis.modernui.view.ViewGroup.LayoutParams.MATCH_PARENT
import icyllis.modernui.view.ViewGroup.LayoutParams.WRAP_CONTENT
import icyllis.modernui.widget.EditText
import icyllis.modernui.widget.FrameLayout
import icyllis.modernui.widget.LinearLayout
import icyllis.modernui.widget.TextView
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** A window with its border and title bar, like Swing's `JInternalFrame`. */
internal class Frame(context: Context, val desktop: DesktopView, val window: OpenWindow, val order: Int) : LinearLayout(context) {

    var isModal = false
        private set
    var isClosable = true
        private set

    var isMinimized = false
        set(value) {
            field = value
            content.visibility = if (value) GONE else VISIBLE
            requestLayout()
            desktop.updateActive()
        }

    private var isMaximized = false
    private var isResizable = true
    private var isMinimizable = true
    private var isMaximizable = true
    private var isActive = false
    private var isPlaced = false

    private var frameX = 0
    private var frameY = 0

    // Fits the content until the layout or the player says otherwise.
    private var frameWidth: Int? = null
    private var frameHeight: Int? = null

    private var style = Styles[Style.SWING]
    private var styled = context
    private var scale = window.scale
    private var edge = 0
    private var titleHeight = 0
    private var title = TextView(context)
    private var buttons = LinearLayout(context)
    private var content = FrameLayout(context)
    private var defaultButton: View? = null

    private var dragMode = 0
    private var lastX = 0f
    private var lastY = 0f
    private var lastTitleClick = 0L

    init {
        orientation = VERTICAL
        background = Skin { brush ->
            val border = style.color(if (isActive) "frame" else "frame_inactive")
            if (style.isMaterial) {
                val radius = if (isMaximized && !isMinimized) 0 else dp(28)
                brush.round(border, radius)
                brush.round(style.color("panel"), radius, max(1, dp(1)))
            } else {
                brush.fill(style.color("panel"))
                brush.outline(border, dp(2))
            }
        }
    }

    private fun dp(value: Number) = styled.dp(value)

    private fun buildFrame() {
        removeAllViews()
        edge = dp(5)
        titleHeight = dp(if (style.isMaterial) 44 else 24)
        setPadding(edge, edge, edge, edge)
        title = TextView(styled)
        style.text(title, size = if (style.isMaterial) 20 else 14)
        title.setSingleLine()
        title.ellipsize = TextUtils.TruncateAt.END
        val padding = dp(if (style.isMaterial) 18 else 8)
        title.setPadding(padding, 0, padding, 0)
        buttons = LinearLayout(styled)
        content = FrameLayout(styled)
        content.visibility = if (isMinimized) GONE else VISIBLE
        val bar = LinearLayout(styled)
        bar.gravity = Gravity.CENTER_VERTICAL
        if (!style.isMaterial) bar.background = Skin { brush ->
            if (isActive) brush.gradient(style.color("title_top"), style.color("title_bottom")) else brush.fill(style.color("title_inactive"))
        }
        bar.addView(title, LayoutParams(0, WRAP_CONTENT, 1f))
        bar.addView(buttons)
        addView(bar, LayoutParams(MATCH_PARENT, titleHeight))
        addView(content, LayoutParams(MATCH_PARENT, 0, 1f))
    }

    /** Applies the scale of the window, keeping its center in place. */
    fun rescale() {
        val ratio = window.scale / scale.toFloat()
        if (ratio == 1f) return
        fun grow(size: Int?, limit: Int) = size?.let { (it * ratio).roundToInt() to (min(it, limit) - min((it * ratio).roundToInt(), limit)) / 2 }
        val isMovable = isPlaced && !isMinimized && !isMaximized
        if (isMovable) {
            frameX = left
            frameY = top
        }
        grow(frameWidth, desktop.width)?.let { (size, offset) ->
            frameWidth = size
            if (isMovable) frameX = (frameX + offset).coerceIn(0, max(0, desktop.width - size))
        }
        grow(frameHeight, desktop.height)?.let { (size, offset) ->
            frameHeight = size
            if (isMovable) frameY = (frameY + offset).coerceIn(0, max(0, desktop.height - size))
        }
        build()
    }

    fun setTitle(text: String) {
        title.text = text
    }

    fun setActive(isActive: Boolean) {
        if (this.isActive == isActive) return
        this.isActive = isActive
        invalidate()
        getChildAt(0).invalidate()
    }

    /** Creates the content from the layout, or shows what is wrong with it. */
    fun build() {
        defaultButton = null
        scale = window.scale
        val (found, styleError) = try {
            Styles[window.styleName] to null
        } catch (e: LayoutException) {
            Styles[Style.SWING] to e
        }
        style = found
        styled = style.context(context, scale)
        buildFrame()
        val builder = WindowBuilder(styled, window, style)
        try {
            styleError?.let { throw it }
            window.layout.error?.let { throw LayoutException(it) }
            val root = LayoutElement(builder, window.layout.json, "window")
            setOptions(root)
            val (_, widget) = root.child("content")
            content.addView(widget.view, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            root.warnUnused()
            defaultButton = builder.defaultButton
            window.attach(builder.widgets)
        } catch (e: LayoutException) {
            LOGGER.error("Cannot show window {}: {}", window.id, e.message)
            showError(e.message.orEmpty())
        }
        setTitle(window.title)
        updateButtons()
        desktop.updateActive()
        requestLayout()
    }

    private fun setOptions(root: LayoutElement) {
        root.known("title", "multiple", "style")
        val padding = dp(root.int("padding", if (style.isMaterial) 16 else 10))
        content.setPadding(padding, if (style.isMaterial) min(padding, dp(4)) else padding, padding, padding)
        isModal = root.boolean("modal")
        isClosable = root.boolean("closable", true)
        isResizable = root.boolean("resizable", true)
        isMinimizable = root.boolean("minimizable", !isModal)
        isMaximizable = root.boolean("maximizable", isResizable)
        val width = root.int("width")
        val height = root.int("height")
        window.contentSize?.takeIf { !isPlaced }?.let { (contentWidth, contentHeight) ->
            frameWidth = dp(contentWidth) + (edge + padding) * 2
            frameHeight = dp(contentHeight) + edge * 2 + content.paddingTop + padding + titleHeight
        }
        if (!isPlaced) {
            if (width > 0) frameWidth = dp(width)
            if (height > 0) frameHeight = dp(height)
        }
    }

    private fun showError(message: String) {
        isModal = false
        isClosable = true
        window.attach(emptyMap())
        val text = TextView(styled)
        style.text(text, style.find("error") ?: 0xFFC62828.toInt())
        text.text = "${window.id}\n$message"
        text.setPadding(dp(12), dp(12), dp(12), dp(12))
        content.removeAllViews()
        content.addView(text)
    }

    private fun updateButtons() {
        buttons.removeAllViews()
        if (isMinimizable) addButton({ if (isMinimized) desktop.restore(this) else isMinimized = true }) { brush, color, stroke, inset ->
            val bounds = brush.bounds
            brush.fill(color, bounds.left + inset, bounds.bottom - inset - stroke * 2, bounds.right - inset, bounds.bottom - inset)
        }
        if (isMaximizable) addButton(::toggleMaximized) { brush, color, stroke, inset ->
            val bounds = brush.bounds
            brush.outline(color, stroke, bounds.left + inset, bounds.top + inset, bounds.right - inset, bounds.bottom - inset)
            brush.fill(color, bounds.left + inset, bounds.top + inset, bounds.right - inset, bounds.top + inset + stroke * 2)
        }
        if (isClosable) addButton(window::requestClose) { brush, color, stroke, inset ->
            val left = brush.bounds.left + inset + stroke / 2f
            val top = brush.bounds.top + inset + stroke / 2f
            val right = brush.bounds.right - inset - stroke / 2f
            val bottom = brush.bounds.bottom - inset - stroke / 2f
            brush.line(color, stroke * 2, left to top, right to bottom)
            brush.line(color, stroke * 2, left to bottom, right to top)
        }
    }

    private fun addButton(onClick: () -> Unit, icon: (Brush, Int, Int, Int) -> Unit) {
        val button = View(styled)
        val stroke = max(1, dp(1))
        val inset = dp(if (style.isMaterial) 11 else 5)
        button.background = Skin { brush ->
            if (!style.isMaterial) raised(style, brush, stroke) else if (isHovered) brush.circle(style.hover(), brush.bounds.width() / 2f)
            icon(brush, style.color(if (style.isMaterial) "on_surface_variant" else "text"), stroke, inset)
        }
        button.setOnClickListener { onClick() }
        val size = dp(if (style.isMaterial) 32 else 18)
        val params = LayoutParams(size, size)
        params.marginEnd = dp(if (style.isMaterial) 6 else 3)
        buttons.addView(button, params)
    }

    private fun toggleMaximized() {
        if (isMinimized) desktop.restore(this) else isMaximized = !isMaximized
        requestLayout()
    }

    fun measureIn(width: Int, height: Int) {
        when {
            isMinimized -> measure(exactly(min(dp(180), width)), exactly(titleHeight + edge * 2))
            isMaximized -> measure(exactly(width), exactly(height))
            else -> measure(limited(frameWidth, width), limited(frameHeight, height))
        }
    }

    private fun exactly(size: Int) = MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY)

    private fun limited(size: Int?, limit: Int) = if (size != null) exactly(min(size, limit)) else MeasureSpec.makeMeasureSpec(limit, MeasureSpec.AT_MOST)

    fun placeIn(width: Int, height: Int) {
        if (isMaximized) {
            layout(0, 0, width, height)
            return
        }
        if (!isPlaced) {
            isPlaced = true
            val offset = if (isModal) 0 else dp(24) * (order % 8)
            frameX = ((width - measuredWidth) / 2 + offset).coerceIn(0, max(0, width - measuredWidth))
            frameY = ((height - measuredHeight) / 2 + offset).coerceIn(0, max(0, height - measuredHeight))
        }
        val reachable = min(dp(64), measuredWidth)
        val x = frameX.coerceIn(reachable - measuredWidth, max(0, width - reachable))
        val y = frameY.coerceIn(0, max(0, height - titleHeight - edge))
        layout(x, y, x + measuredWidth, y + measuredHeight)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val button = defaultButton
        val isEnter = event.keyCode == KeyEvent.KEY_ENTER || event.keyCode == KeyEvent.KEY_KP_ENTER
        val field = findFocus() as? EditText
        if (isEnter && button != null && button.isEnabled && field?.maxLines == 1) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) button.performClick()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        if (event.action != MotionEvent.ACTION_DOWN) return false
        dragMode = findDragMode(event.x, event.y)
        return dragMode != 0
    }

    private fun findDragMode(x: Float, y: Float): Int {
        val isInTitle = y >= edge && y < edge + titleHeight && x < edge + buttons.left
        if (isMinimized || isMaximized) return if (isInTitle) MOVE else 0
        var mode = 0
        if (isResizable) {
            val corner = edge * 3
            val isOnEdge = x < edge || y < edge || x >= width - edge || y >= height - edge
            if (isOnEdge) {
                if (x < edge || x < corner && (y < edge || y >= height - edge)) mode = mode or LEFT
                if (x >= width - edge || x >= width - corner && (y < edge || y >= height - edge)) mode = mode or RIGHT
                if (y < edge || y < corner && (x < edge || x >= width - edge)) mode = mode or TOP
                if (y >= height - edge || y >= height - corner && (x < edge || x >= width - edge)) mode = mode or BOTTOM
            }
        }
        return if (mode == 0 && isInTitle) MOVE else mode
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                lastX = event.rawX
                lastY = event.rawY
                if (!isMinimized && !isMaximized) {
                    frameX = left
                    frameY = top
                }
                if (dragMode == MOVE) onTitleClick(event.eventTime)
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = (event.rawX - lastX).toInt()
                val dy = (event.rawY - lastY).toInt()
                if (dx == 0 && dy == 0 || isMinimized || isMaximized || dragMode == 0) return true
                lastX += dx
                lastY += dy
                drag(dx, dy)
                requestLayout()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> dragMode = 0
        }
        // Clicks must not reach the windows below.
        return true
    }

    private fun onTitleClick(time: Long) {
        val isDouble = time - lastTitleClick < 300
        lastTitleClick = if (isDouble) 0 else time
        if (isMinimized) {
            desktop.restore(this)
            dragMode = 0
        } else if (isDouble && isMaximizable) {
            toggleMaximized()
            dragMode = 0
        }
    }

    private fun drag(dx: Int, dy: Int) {
        if (dragMode == MOVE) {
            frameX += dx
            frameY += dy
            return
        }
        val minWidth = dp(120)
        val minHeight = titleHeight + edge * 2 + dp(16)
        if (dragMode and (LEFT or RIGHT) != 0) {
            val old = frameWidth ?: width
            val new = max(minWidth, if (dragMode and LEFT != 0) old - dx else old + dx)
            if (dragMode and LEFT != 0) frameX += old - new
            frameWidth = new
        }
        if (dragMode and (TOP or BOTTOM) != 0) {
            val old = frameHeight ?: height
            val new = max(minHeight, if (dragMode and TOP != 0) old - dy else old + dy)
            if (dragMode and TOP != 0) frameY += old - new
            frameHeight = new
        }
    }

    private companion object {
        const val MOVE = 1
        const val LEFT = 2
        const val RIGHT = 4
        const val TOP = 8
        const val BOTTOM = 16
    }
}
