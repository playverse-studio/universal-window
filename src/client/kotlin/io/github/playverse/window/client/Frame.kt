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

    private val edge = dp(5f)
    private val titleHeight = dp(24f)
    private val title = TextView(context)
    private val buttons = LinearLayout(context)
    private val content = FrameLayout(context)
    private var defaultButton: View? = null

    private var dragMode = 0
    private var lastX = 0f
    private var lastY = 0f
    private var lastTitleClick = 0L

    init {
        orientation = VERTICAL
        setPadding(edge, edge, edge, edge)
        background = Skin { brush ->
            brush.fill(Theme.color("panel"))
            brush.outline(Theme.color(if (isActive) "frame" else "frame_inactive"), context.dp(2))
        }
        val bar = LinearLayout(context)
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.background = Skin { brush ->
            if (isActive) brush.gradient(Theme.color("title_top"), Theme.color("title_bottom")) else brush.fill(Theme.color("title_inactive"))
        }
        title.setSingleLine()
        title.ellipsize = TextUtils.TruncateAt.END
        title.setPadding(dp(8f), 0, dp(8f), 0)
        bar.addView(title, LayoutParams(0, WRAP_CONTENT, 1f))
        bar.addView(buttons)
        addView(bar, LayoutParams(MATCH_PARENT, titleHeight))
        addView(content, LayoutParams(MATCH_PARENT, 0, 1f))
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
        content.removeAllViews()
        defaultButton = null
        Theme.style(title)
        val builder = WindowBuilder(context, window)
        try {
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
        root.known("title", "multiple")
        val padding = context.dp(root.int("padding", 10))
        content.setPadding(padding, padding, padding, padding)
        isModal = root.boolean("modal")
        isClosable = root.boolean("closable", true)
        isResizable = root.boolean("resizable", true)
        isMinimizable = root.boolean("minimizable", !isModal)
        isMaximizable = root.boolean("maximizable", isResizable)
        val width = root.int("width")
        val height = root.int("height")
        window.contentSize?.takeIf { !isPlaced }?.let { (contentWidth, contentHeight) ->
            frameWidth = context.dp(contentWidth) + (edge + padding) * 2
            frameHeight = context.dp(contentHeight) + (edge + padding) * 2 + titleHeight
        }
        if (!isPlaced) {
            if (width > 0) frameWidth = context.dp(width)
            if (height > 0) frameHeight = context.dp(height)
        }
    }

    private fun showError(message: String) {
        isModal = false
        isClosable = true
        window.attach(emptyMap())
        val text = TextView(context)
        Theme.style(text, Theme.find("error") ?: 0xFFC62828.toInt())
        text.text = "${window.id}\n$message"
        text.setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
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
        if (isClosable) addButton(window::close) { brush, color, stroke, inset ->
            val left = brush.bounds.left + inset + stroke / 2f
            val top = brush.bounds.top + inset + stroke / 2f
            val right = brush.bounds.right - inset - stroke / 2f
            val bottom = brush.bounds.bottom - inset - stroke / 2f
            brush.line(color, stroke * 2, left to top, right to bottom)
            brush.line(color, stroke * 2, left to bottom, right to top)
        }
    }

    private fun addButton(onClick: () -> Unit, icon: (Brush, Int, Int, Int) -> Unit) {
        val button = View(context)
        val stroke = max(1, dp(1f))
        button.background = Skin { brush ->
            raised(brush, stroke)
            icon(brush, Theme.color("text"), stroke, context.dp(5))
        }
        button.setOnClickListener { onClick() }
        val params = LayoutParams(dp(18f), dp(18f))
        params.marginEnd = dp(3f)
        buttons.addView(button, params)
    }

    private fun toggleMaximized() {
        if (isMinimized) desktop.restore(this) else isMaximized = !isMaximized
        requestLayout()
    }

    fun measureIn(width: Int, height: Int) {
        when {
            isMinimized -> measure(exactly(min(dp(180f), width)), exactly(titleHeight + edge * 2))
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
            val offset = if (isModal) 0 else dp(24f) * (order % 8)
            frameX = ((width - measuredWidth) / 2 + offset).coerceIn(0, max(0, width - measuredWidth))
            frameY = ((height - measuredHeight) / 2 + offset).coerceIn(0, max(0, height - measuredHeight))
        }
        val reachable = min(dp(64f), measuredWidth)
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
        val minWidth = dp(120f)
        val minHeight = titleHeight + edge * 2 + dp(16f)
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
