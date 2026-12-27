package io.github.playverse.window.client

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import com.mojang.serialization.JsonOps
import icyllis.modernui.core.Context
import icyllis.modernui.view.View
import io.github.playverse.window.api.Element
import io.github.playverse.window.api.Widget
import io.github.playverse.window.api.WidgetType
import net.minecraft.network.chat.ComponentSerialization
import java.util.concurrent.ConcurrentHashMap

internal object WidgetRegistry {

    private val types = ConcurrentHashMap<String, WidgetType>()

    fun register(name: String, type: WidgetType) = require(types.putIfAbsent(name, type) == null) { "Widget type $name is already registered" }

    operator fun get(name: String) = types[name]
}

internal fun textOf(json: JsonObject, name: String): String? {
    val value = json.get(name) ?: return null
    if (value is JsonPrimitive) return value.asString
    return ComponentSerialization.CODEC.parse(JsonOps.INSTANCE, value).getOrThrow { LayoutException("$name is not a text: $it") }.string
}

/** An option of a combo box, list or radio group. */
internal class Option(val value: String, val text: String)

/** Creates the widgets of one window. */
internal class WindowBuilder(val context: Context, val window: OpenWindow, val style: Style) {

    val widgets = LinkedHashMap<String, Widget>()
    var defaultButton: View? = null

    fun build(json: JsonElement, path: String): Pair<LayoutElement, Widget> {
        if (json !is JsonObject) throw LayoutException("$path is not an object")
        val element = LayoutElement(this, json, path)
        val type = WidgetRegistry[element.type] ?: throw LayoutException("$path has an unknown type: ${element.type}")
        val widget = type.create(element)
        val view = widget.view
        if (element.has("tooltip")) view.tooltipText = element.text("tooltip")
        if (!element.boolean("enabled", true)) widget.setEnabled(false)
        if (!element.boolean("visible", true)) widget.setVisible(false)
        element.id?.let { if (widgets.put(it, widget) != null) throw LayoutException("$path uses the id $it again") }
        return element to widget
    }
}

internal class LayoutElement(val builder: WindowBuilder, private val json: JsonObject, private val path: String) : Element {

    private val used = hashSetOf("on_click", "on_change", "width", "height", "weight", "align")
    private val children = ArrayList<LayoutElement>()

    val type = string("type")
    val id = string("id").ifEmpty { null }

    private val clickActions = actions("on_click")
    private val changeActions = actions("on_change")

    override val context get() = builder.context

    val style get() = builder.style

    override fun has(name: String) = json.has(name)

    override fun string(name: String, default: String) = primitive(name)?.asString ?: default

    override fun text(name: String, default: String): String {
        used += name
        return try {
            textOf(json, name) ?: default
        } catch (e: LayoutException) {
            throw LayoutException("$path: ${e.message}")
        }
    }

    override fun int(name: String, default: Int): Int {
        val value = primitive(name) ?: return default
        return value.takeIf { it.isNumber }?.asInt ?: fail(name, "a number")
    }

    override fun boolean(name: String, default: Boolean): Boolean {
        val value = primitive(name) ?: return default
        return value.takeIf { it.isBoolean }?.asBoolean ?: fail(name, "true or false")
    }

    override fun color(name: String, default: String): Int {
        val color = string(name, default)
        return style.find(color) ?: throw LayoutException("$path.$name is not a color: $color")
    }

    override fun children(name: String) = array(name).mapIndexed { i, child -> builder.build(child, "$path.$name[$i]").also { children += it.first } }

    override fun child(name: String): Pair<LayoutElement, Widget> {
        used += name
        return builder.build(json.get(name) ?: throw LayoutException("$path needs $name"), "$path.$name").also { children += it.first }
    }

    fun ints(name: String) = array(name).map { (it as? JsonPrimitive)?.takeIf(JsonPrimitive::isNumber)?.asInt ?: fail(name, "a list of numbers") }

    fun options() = array("items").mapIndexed { i, item ->
        if (item is JsonObject && item.has("value")) {
            val option = LayoutElement(builder, item, "$path.items[$i]")
            val value = option.string("value")
            Option(value, option.text("text", value))
        } else {
            val text = textOf(JsonObject().also { it.add("item", item) }, "item").orEmpty()
            Option(text, text)
        }
    }

    override fun clicked() = builder.window.clicked(id, clickActions)

    override fun changed(value: Any) = builder.window.changed(id, value, changeActions)

    fun known(vararg names: String) {
        used += names
    }

    /** Points out misspelled properties, which would otherwise do nothing. */
    fun warnUnused() {
        val unused = json.keySet() - used
        if (unused.isNotEmpty()) LOGGER.warn("Window {}: {} does not use {}", builder.window.id, path, unused)
        children.forEach { it.warnUnused() }
    }

    fun fail(name: String, expected: String): Nothing = throw LayoutException("$path.$name must be $expected")

    private fun primitive(name: String): JsonPrimitive? {
        used += name
        val value = json.get(name) ?: return null
        return value as? JsonPrimitive ?: fail(name, "a single value")
    }

    private fun array(name: String): List<JsonElement> {
        used += name
        val value = json.get(name) ?: return emptyList()
        return (value as? JsonArray)?.asList() ?: fail(name, "a list")
    }

    private fun actions(name: String) = try {
        parseActions(json.get(name))
    } catch (e: LayoutException) {
        throw LayoutException("$path.$name: ${e.message}")
    }
}
