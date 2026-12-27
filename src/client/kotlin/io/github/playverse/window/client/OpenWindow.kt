package io.github.playverse.window.client

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import icyllis.modernui.mc.MuiModApi
import icyllis.modernui.view.View
import io.github.playverse.window.api.TexturePainter
import io.github.playverse.window.api.Widget
import io.github.playverse.window.api.Window
import net.minecraft.client.Minecraft
import net.minecraft.resources.ResourceLocation
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/** @param contentSize the size of the content in dp, if it is not up to the layout */
internal class OpenWindow(override val id: ResourceLocation, @Volatile var layout: Layout, val contentSize: Pair<Int, Int>? = null) : Window {

    // Applied in this order: a value may need the items.
    private enum class Property { ITEMS, VALUE, TEXT, PAINTER, ENABLED, VISIBLE }

    private val state = ConcurrentHashMap<String, ConcurrentHashMap<Property, Any>>()
    private val contents = ConcurrentHashMap<String, JsonObject>()
    private val clickListeners = ConcurrentHashMap<String, CopyOnWriteArrayList<() -> Unit>>()
    private val changeListeners = ConcurrentHashMap<String, CopyOnWriteArrayList<(Any) -> Unit>>()
    private val closingListeners = CopyOnWriteArrayList<() -> Boolean>()
    private val closeListeners = CopyOnWriteArrayList<() -> Unit>()

    @Volatile
    private var customTitle: String? = null

    /** What a dialog lets the player pick from. */
    var choices: ChoicePanel<*>? = null

    /** The style to use if the layout does not name one. */
    @Volatile
    var defaultStyle = Style.SWING

    val styleName get() = (layout.json.get("style") as? JsonPrimitive)?.asString ?: defaultStyle

    /** Only touched on the UI thread. */
    var frame: Frame? = null
    private var widgets = emptyMap<String, Widget>()

    @Volatile
    override var isOpen = true

    override var title: String
        get() = customTitle ?: layoutTitle()
        set(value) {
            customTitle = value
            MuiModApi.postToUiThread { frame?.setTitle(value) }
        }

    @Volatile
    override var scale = 100
        set(value) {
            require(value in 10..1000) { "Scale out of range: $value" }
            field = value
            MuiModApi.postToUiThread { frame?.rescale() }
        }

    val isMultiple get() = (layout.json.get("multiple") as? JsonPrimitive)?.asBoolean ?: false
    val isModal get() = (layout.json.get("modal") as? JsonPrimitive)?.asBoolean ?: false

    private fun layoutTitle() = try {
        textOf(layout.json, "title") ?: id.toString()
    } catch (_: LayoutException) {
        id.toString()
    }

    override fun get(widget: String) = state[widget]?.get(Property.VALUE)
    override fun set(widget: String, value: Any) = change(widget, Property.VALUE, value)
    override fun setText(widget: String, text: String) = change(widget, Property.TEXT, text)
    override fun setItems(widget: String, items: List<String>) = change(widget, Property.ITEMS, items.toList())
    override fun setPainter(widget: String, painter: TexturePainter) = change(widget, Property.PAINTER, painter)
    override fun setEnabled(widget: String, isEnabled: Boolean) = change(widget, Property.ENABLED, isEnabled)
    override fun setVisible(widget: String, isVisible: Boolean) = change(widget, Property.VISIBLE, isVisible)

    override fun setContent(widget: String, content: JsonObject) {
        contents.put(widget, content)?.let(::forget)
        MuiModApi.postToUiThread {
            if (frame == null) return@postToUiThread
            (widgets[widget] as? PanelWidget)?.rebuild() ?: LOGGER.warn("Window {} has no panel {}", id, widget)
        }
    }

    fun contentOf(widget: String?) = widget?.let(contents::get)

    private fun forget(json: JsonElement) {
        if (json is JsonArray) json.forEach(::forget)
        if (json !is JsonObject) return
        (json.get("id") as? JsonPrimitive)?.asString?.let {
            state -= it
            clickListeners -= it
            changeListeners -= it
            contents.remove(it)?.let(::forget)
        }
        json.asMap().values.forEach(::forget)
    }

    override fun onClick(widget: String, listener: () -> Unit) {
        clickListeners.computeIfAbsent(widget) { CopyOnWriteArrayList() } += listener
    }

    override fun onChange(widget: String, listener: (Any) -> Unit) {
        changeListeners.computeIfAbsent(widget) { CopyOnWriteArrayList() } += listener
    }

    override fun onClosing(listener: () -> Boolean) {
        closingListeners += listener
    }

    override fun onClose(listener: () -> Unit) {
        closeListeners += listener
    }

    override fun toFront() = MuiModApi.postToUiThread { frame?.let { it.desktop.restore(it) } }

    override fun close() = Minecraft.getInstance().execute { Desktop.close(this) }

    /** Closes the window on behalf of the player. */
    fun requestClose() = Minecraft.getInstance().execute { if (isOpen && closingListeners.all { it() }) close() }

    fun notifyClosed() = closeListeners.forEach { it() }

    private fun change(widget: String, property: Property, value: Any) {
        state.computeIfAbsent(widget) { ConcurrentHashMap() }[property] = value
        MuiModApi.postToUiThread {
            if (frame == null) return@postToUiThread
            val target = widgets[widget]
            if (target != null) apply(widget, target, property, value) else LOGGER.warn("Window {} has no widget {}", id, widget)
        }
    }

    /** Takes over newly built widgets, bringing back everything set by code or by the player. */
    fun attach(widgets: Map<String, Widget>) {
        this.widgets = widgets
        restore(widgets)
    }

    /** Swaps the widgets inside of [panel] for [added]. */
    fun replace(panel: View, added: Map<String, Widget>) {
        val kept = widgets.filterValues { widget -> generateSequence(widget.view.parent) { it.parent }.none { it === panel } }
        added.keys.find { it in kept }?.let { throw LayoutException("The id $it is used again") }
        widgets = kept + added
        restore(added)
    }

    private fun restore(widgets: Map<String, Widget>) {
        for ((name, widget) in widgets) {
            val properties = state.computeIfAbsent(name) { ConcurrentHashMap() }
            for (property in Property.entries)
                properties[property]?.let { apply(name, widget, property, it) }
            widget.value?.let { properties.putIfAbsent(Property.VALUE, it) }
        }
    }

    private fun apply(name: String, widget: Widget, property: Property, value: Any) {
        try {
            when (property) {
                Property.VALUE -> widget.setValue(value)
                Property.TEXT -> widget.setText(value as String)
                @Suppress("UNCHECKED_CAST")
                Property.ITEMS -> {
                    widget.setItems(value as List<String>)
                    // The view may have to select another item, which is not a change by the player.
                    val properties = state.getValue(name)
                    if (properties[Property.VALUE] !in value) widget.value?.let { properties[Property.VALUE] = it }
                }
                Property.PAINTER -> widget.setPainter(value as TexturePainter)
                Property.ENABLED -> widget.setEnabled(value as Boolean)
                Property.VISIBLE -> widget.setVisible(value as Boolean)
            }
        } catch (e: ClassCastException) {
            LOGGER.error("Wrong value for {} in window {}: {}", name, id, value, e)
        }
    }

    fun clicked(widget: String?, actions: List<Action>) = Minecraft.getInstance().execute {
        if (!isOpen) return@execute
        actions.forEach { it.run(this) }
        if (widget != null) clickListeners[widget]?.forEach { it() }
    }

    fun changed(widget: String?, value: Any, actions: List<Action>) {
        // Views also report changes made by code, which are in the state already.
        if (widget != null && state.computeIfAbsent(widget) { ConcurrentHashMap() }.put(Property.VALUE, value) == value) return
        Minecraft.getInstance().execute {
            if (!isOpen) return@execute
            actions.forEach { it.run(this) }
            if (widget != null) changeListeners[widget]?.forEach { it(value) }
        }
    }
}
