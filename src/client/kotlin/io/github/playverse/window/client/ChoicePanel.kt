package io.github.playverse.window.client

import icyllis.modernui.core.Context
import icyllis.modernui.view.MotionEvent
import io.github.playverse.window.api.Choice
import io.github.playverse.window.api.Element
import io.github.playverse.window.api.TextureFrame
import io.github.playverse.window.api.TexturePainter
import io.github.playverse.window.api.Widget
import net.minecraft.ChatFormatting
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import kotlin.math.max

private const val CELL = 20
private const val SCROLLBAR = 6

/** A scrolling grid or list of choices. Lives on the client thread and works in GUI pixels. */
internal class ChoicePanel<T : Any>(private val isGrid: Boolean, private val onSelect: (Choice<T>?) -> Unit, private val onAccept: (Choice<T>) -> Unit) : TexturePainter {

    @Volatile
    lateinit var style: Style

    var choices = emptyList<Choice<T>>()
        set(value) {
            field = value
            hasIcons = value.any { it.icon != null }
            search("")
        }

    var selected: Choice<T>? = null
        private set

    private var shown = emptyList<Choice<T>>()
    private var hasIcons = false
    private var scroll = 0
    private var width = 1
    private var height = 1
    private var hoverX = -1
    private var hoverY = -1
    private var isScrolling = false
    private var shouldReveal = false
    private var lastClick = 0L

    private val columns get() = if (isGrid) max(1, (width - SCROLLBAR) / CELL) else 1
    private val contentHeight get() = (shown.size + columns - 1) / columns * CELL
    private val maxScroll get() = max(0, contentHeight - height)

    fun search(query: String) {
        val text = query.trim()
        shown = if (text.isEmpty()) choices else choices.filter { it.name.contains(text, true) || it.id.contains(text, true) }
        scroll = 0
        select(if (text.isEmpty()) null else shown.firstOrNull())
    }

    fun select(choice: Choice<T>?) {
        selected = choice
        shouldReveal = choice != null
        onSelect(choice)
    }

    override fun paint(frame: TextureFrame) = frame.gui { graphics, width, height ->
        this.width = width
        this.height = height
        if (shouldReveal) reveal()
        scroll = scroll.coerceIn(0, maxScroll)
        graphics.fill(0, 0, width, height, style.color("field"))
        val columns = columns
        val hovered = indexAt(hoverX, hoverY)
        for (index in scroll / CELL * columns until minOf(shown.size, ((scroll + height) / CELL + 1) * columns)) {
            drawChoice(graphics, shown[index], index % columns * CELL, index / columns * CELL - scroll, index == hovered)
        }
        // A dialog that opens above this one does not end the hover until the mouse moves.
        if (hovered != null && Desktop.windows.lastOrNull { it.isModal }?.choices === this) TextureSurfaces.tooltip = tooltipOf(shown[hovered])
        val font = Minecraft.getInstance().font
        if (shown.isEmpty()) {
            val text = Component.translatable("universal_window.empty")
            graphics.drawString(font, text, (width - font.width(text)) / 2, (height - font.lineHeight) / 2, style.color("text_disabled"), false)
        }
        drawScrollbar(graphics)
        graphics.renderOutline(0, 0, width, height, style.color("border"))
    }

    private fun tooltipOf(choice: Choice<T>) = choice.tooltip?.get() ?: listOfNotNull(
        Component.literal(choice.name),
        choice.id.takeIf { it.isNotEmpty() && it != choice.name }?.let { Component.literal(it).withStyle(ChatFormatting.GRAY) }
    )

    private fun drawChoice(graphics: GuiGraphics, choice: Choice<T>, x: Int, y: Int, isHovered: Boolean) {
        val right = if (isGrid) x + CELL else width - SCROLLBAR
        if (choice === selected) {
            graphics.fill(x, y, right, y + CELL, style.color("selection"))
            graphics.renderOutline(x, y, right - x, CELL, style.color("accent"))
        } else if (isHovered) graphics.renderOutline(x, y, right - x, CELL, style.color("border_light"))
        choice.icon?.draw(graphics, x + 2, y + 2)
        if (isGrid) return
        val font = Minecraft.getInstance().font
        val textX = x + if (hasIcons) CELL + 2 else 4
        val textY = y + (CELL - font.lineHeight) / 2 + 1
        graphics.drawString(font, choice.name, textX, textY, style.color("text"), false)
        if (choice.id.isEmpty() || choice.id == choice.name) return
        val idX = right - font.width(choice.id) - 4
        if (idX > textX + font.width(choice.name) + 8) graphics.drawString(font, choice.id, idX, textY, style.color("text_disabled"), false)
    }

    private fun drawScrollbar(graphics: GuiGraphics) {
        if (maxScroll == 0) return
        val size = thumbSize()
        val top = scroll * (height - size) / maxScroll
        graphics.fill(width - SCROLLBAR, 0, width, height, style.color("panel"))
        graphics.fill(width - SCROLLBAR + 1, top + 1, width - 1, top + size - 1, style.color("border"))
    }

    private fun thumbSize() = max(12, height * height / contentHeight)

    private fun reveal() {
        shouldReveal = false
        val index = shown.indexOf(selected)
        if (index < 0) return
        val top = index / columns * CELL
        if (top < scroll) scroll = top else if (top + CELL > scroll + height) scroll = top + CELL - height
    }

    private fun indexAt(x: Int, y: Int): Int? {
        if (x < 0 || y < 0 || y >= height || x >= if (isGrid) columns * CELL else width - SCROLLBAR) return null
        return ((y + scroll) / CELL * columns + if (isGrid) x / CELL else 0).takeIf { it in shown.indices }
    }

    fun hover(x: Int, y: Int) {
        hoverX = x
        hoverY = y
    }

    fun wheel(amount: Float) {
        scroll = (scroll - (amount * CELL * 2).toInt()).coerceIn(0, maxScroll)
    }

    fun press(x: Int, y: Int) {
        isScrolling = maxScroll > 0 && x >= width - SCROLLBAR
        if (isScrolling) return drag(y)
        val choice = indexAt(x, y)?.let(shown::get) ?: return
        val now = Util.getMillis()
        val isDouble = choice === selected && now - lastClick < 300
        lastClick = if (isDouble) 0 else now
        if (isDouble) onAccept(choice) else select(choice)
    }

    fun drag(y: Int) {
        if (!isScrolling) return
        val size = thumbSize()
        scroll = ((y - size / 2) * maxScroll / max(1, height - size)).coerceIn(0, maxScroll)
    }
}

/** Hands the input over to the [ChoicePanel] of the window. */
internal class ChoicesWidget(element: Element) : Widget(
    ChoicesView(element.context, (element as LayoutElement).builder.window.choices?.also { it.style = element.style } ?: throw LayoutException("choices only work in dialogs"))
)

private class ChoicesView(context: Context, private val panel: ChoicePanel<*>) : TextureView(context) {

    init {
        surface.painter = panel
        isClickable = true
    }

    private inline fun send(event: MotionEvent, crossinline action: (Int, Int) -> Unit) {
        val scale = Minecraft.getInstance().window.guiScale
        val x = (event.x / scale).toInt()
        val y = (event.y / scale).toInt()
        Minecraft.getInstance().execute { action(x, y) }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> send(event, panel::press)
            MotionEvent.ACTION_MOVE -> send(event) { _, y -> panel.drag(y) }
        }
        return true
    }

    override fun onHoverEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_HOVER_EXIT) send(event) { _, _ -> panel.hover(-1, -1) } else send(event, panel::hover)
        return super.onHoverEvent(event)
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.action != MotionEvent.ACTION_SCROLL) return super.onGenericMotionEvent(event)
        val amount = event.getAxisValue(MotionEvent.AXIS_VSCROLL)
        send(event) { _, _ -> panel.wheel(amount) }
        return true
    }
}
