package io.github.playverse.window.api

import icyllis.modernui.core.Context
import icyllis.modernui.view.View
import icyllis.modernui.widget.TextView
import io.github.playverse.window.client.WidgetRegistry

/** The kinds of widgets that a layout can use as `type`. */
object WidgetTypes {

    /**
     * Adds a widget type. Call this when the mod is initialized.
     *
     * @throws IllegalArgumentException if [name] is already taken
     */
    @JvmStatic
    fun register(name: String, type: WidgetType) = WidgetRegistry.register(name, type)
}

/** Creates the widgets of one type. */
fun interface WidgetType {

    /** Creates a widget from its layout. Called on the UI thread, again whenever resources are reloaded. */
    fun create(element: Element): Widget
}

/** A widget in a window. Everything here is called on the UI thread. */
open class Widget(
    /** The Modern UI view to show. */
    val view: View
) {

    /** The current value, or null if this kind of widget has none. */
    open val value: Any? get() = null

    /** Shows a value set by code. */
    open fun setValue(value: Any) {}

    /** Shows a text set by code. */
    open fun setText(text: String) {
        (view as? TextView)?.text = text
    }

    /** Shows options set by code. */
    open fun setItems(items: List<String>) {}

    /** Shows what a painter draws. */
    open fun setPainter(painter: TexturePainter) {}

    /** Shows or hides the widget. A hidden widget takes no space. */
    open fun setVisible(isVisible: Boolean) {
        view.visibility = if (isVisible) View.VISIBLE else View.GONE
        this.isVisible = isVisible
        onVisibilityChange()
    }

    internal var isVisible = true
        private set
    internal var onVisibilityChange = {}

    /** Enables or disables the widget. */
    open fun setEnabled(isEnabled: Boolean) {
        view.isEnabled = isEnabled
    }
}

/** A widget as written in a layout file. Reading a property of the wrong type makes the window show an error. */
interface Element {

    /** The context to create views with. */
    val context: Context

    /** Whether the property is present. */
    fun has(name: String): Boolean

    /** Returns a string property. */
    fun string(name: String, default: String = ""): String

    /** Returns a text property, which can be a plain string or a Minecraft text component such as `{"translate": "gui.ok"}`. */
    fun text(name: String, default: String = ""): String

    /** Returns a whole number property. */
    fun int(name: String, default: Int = 0): Int

    /** Returns a boolean property. */
    fun boolean(name: String, default: Boolean = false): Boolean

    /** Returns a color property, written as `#RRGGBB`, `#AARRGGBB` or the name of a theme color. */
    fun color(name: String, default: String): Int

    /** Creates the widgets in an array property. */
    fun children(name: String = "children"): List<Pair<Element, Widget>>

    /** Creates the widget in an object property. */
    fun child(name: String): Pair<Element, Widget>

    /** Reports that the player clicked the widget. */
    fun clicked()

    /** Reports that the player changed the value of the widget. */
    fun changed(value: Any)
}
