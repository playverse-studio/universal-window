package io.github.playverse.window.api

import com.google.gson.JsonObject
import net.minecraft.resources.ResourceLocation

/**
 * An open window. Get one from [Windows.open].
 *
 * Every member can be used from any thread, and every listener is called on the Minecraft client thread.
 * Widgets are addressed by the `id` they have in the layout file.
 */
interface Window {

    /** The layout this window was opened from. */
    val id: ResourceLocation

    /** Whether the window has not been closed yet. A minimized window is still open. */
    val isOpen: Boolean

    /** The text in the title bar. Replaces the `title` of the layout. */
    var title: String

    /** The size of everything in the window in percent, 100 at first. The window grows and shrinks with it. */
    var scale: Int

    /**
     * Returns the current value of a widget, or null if it has none or the window has not been shown yet.
     *
     * Text fields, combo boxes, lists and radio groups hold a [String], check boxes a [Boolean],
     * sliders, progress bars and tabs an [Int]. Widget types of other mods can take values of any class.
     */
    operator fun get(widget: String): Any?

    /** Changes the value of a widget without calling its change listeners. */
    operator fun set(widget: String, value: Any)

    /** Replaces the text of a label, button or check box. */
    fun setText(widget: String, text: String)

    /** Replaces the options of a combo box, list or radio group. */
    fun setItems(widget: String, items: List<String>)

    /**
     * Fills a `panel` widget with [content], a widget written as in a layout file. Use this for content that is only known at run time.
     *
     * What was in the panel before is gone, including the values and listeners of its widgets.
     * Listeners and values for the new widgets can be set right after this.
     */
    fun setContent(widget: String, content: JsonObject)

    /** Lets [painter] draw a `texture` widget, every frame from now on. */
    fun setPainter(widget: String, painter: TexturePainter)

    /** Enables or disables a widget. */
    fun setEnabled(widget: String, isEnabled: Boolean)

    /** Shows or hides a widget. A hidden widget takes no space. */
    fun setVisible(widget: String, isVisible: Boolean)

    /** Calls [listener] when a widget is clicked, after the `on_click` actions of the layout. */
    fun onClick(widget: String, listener: () -> Unit)

    /** Calls [listener] with the new value when the player changes a widget, after the `on_change` actions of the layout. */
    fun onChange(widget: String, listener: (Any) -> Unit)

    /**
     * Calls [listener] when the player tries to close the window, before it closes. It stays open if [listener] returns false.
     *
     * [close] does not ask, and neither does leaving the screen in another way, such as by dying.
     */
    fun onClosing(listener: () -> Boolean)

    /** Calls [listener] once when the window is closed, whether by the player, by code or by leaving the screen. */
    fun onClose(listener: () -> Unit)

    /** Restores the window if it is minimized and puts it above the others. */
    fun toFront()

    /** Closes the window. The screen closes together with the last window. */
    fun close()
}
