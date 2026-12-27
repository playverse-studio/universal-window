package io.github.playverse.window.client

import icyllis.modernui.core.Context
import icyllis.modernui.view.MeasureSpec
import icyllis.modernui.view.MotionEvent
import icyllis.modernui.view.ViewGroup

/** The area that windows move around in. The last child is the topmost window. */
internal class DesktopView(context: Context) : ViewGroup(context) {

    private val frames get() = (0 until childCount).map { getChildAt(it) as Frame }
    private val active get() = frames.lastOrNull { !it.isMinimized } ?: frames.lastOrNull()
    private var opened = 0

    fun show(window: OpenWindow) {
        if (!window.isOpen || window.frame?.desktop === this) return
        val frame = Frame(context, this, window, opened++)
        window.frame = frame
        addView(frame)
        frame.build()
        activate(frame)
    }

    fun remove(frame: Frame) {
        removeView(frame)
        frame.window.frame = null
        active?.let(::activate)
    }

    fun restore(frame: Frame) {
        frame.isMinimized = false
        activate(frame)
    }

    /** Puts [frame] on top, but never above a modal window. */
    fun activate(frame: Frame) {
        val top = frames.lastOrNull { it.isModal && it !== frame }?.takeIf { !frame.isModal } ?: frame
        if (getChildAt(childCount - 1) !== top) bringChildToFront(top)
        updateActive()
    }

    fun updateActive() {
        val active = active
        val modal = frames.lastOrNull { it.isModal }
        for (frame in frames) {
            frame.setActive(frame === active)
            frame.descendantFocusability = if (modal == null || frame === modal) FOCUS_AFTER_DESCENDANTS else FOCUS_BLOCK_DESCENDANTS
            if (frame !== active) frame.findFocus()?.clearFocus()
        }
    }

    fun closeActive() {
        active?.takeIf { it.isClosable }?.window?.requestClose()
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        if (event.action != MotionEvent.ACTION_DOWN) return false
        val touched = frames.lastOrNull { event.x >= it.left && event.x < it.right && event.y >= it.top && event.y < it.bottom }
        val modal = frames.lastOrNull { it.isModal }
        if (modal != null && touched !== modal) return true
        if (touched != null && !touched.isMinimized) activate(touched)
        return false
    }

    override fun onTouchEvent(event: MotionEvent) = true

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = MeasureSpec.getSize(heightMeasureSpec)
        frames.forEach { it.measureIn(width, height) }
        setMeasuredDimension(width, height)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        var iconX = 0
        for (frame in frames.sortedBy { it.order }) {
            if (frame.isMinimized) {
                frame.layout(iconX, height - frame.measuredHeight, iconX + frame.measuredWidth, height)
                iconX += frame.measuredWidth
            } else frame.placeIn(width, height)
        }
    }
}
