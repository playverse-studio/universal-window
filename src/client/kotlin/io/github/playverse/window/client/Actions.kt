package io.github.playverse.window.client

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import io.github.playverse.window.api.Dialogs
import net.minecraft.ResourceLocationException
import net.minecraft.client.Minecraft
import net.minecraft.resources.ResourceLocation
import net.minecraft.util.StringUtil

/** Something a layout does by itself when a widget is clicked or changed. */
internal fun interface Action {
    fun run(window: OpenWindow)
}

private val PLACEHOLDER = Regex("\\{([a-z0-9_]+)}")

private fun OpenWindow.fill(template: String) = PLACEHOLDER.replace(template) { this[it.groupValues[1]]?.toString() ?: it.value }

internal fun parseActions(json: JsonElement?): List<Action> = when (json) {
    null -> emptyList()
    is JsonArray -> json.map(::parseAction)
    else -> listOf(parseAction(json))
}

private fun parseAction(json: JsonElement): Action {
    if (json !is JsonObject) throw LayoutException("An action must be an object")
    fun string(name: String) = textOf(json, name) ?: throw LayoutException("The action needs $name")
    return when (val type = string("type")) {
        "close" -> Action(OpenWindow::requestClose)
        "open" -> {
            val id = try {
                ResourceLocation.parse(string("window"))
            } catch (e: ResourceLocationException) {
                throw LayoutException(e.message.orEmpty())
            }
            Action { Desktop.open(id) }
        }
        "command" -> {
            val command = string("command").removePrefix("/")
            Action { Minecraft.getInstance().connection?.sendCommand(StringUtil.filterText(it.fill(command))) }
        }
        "message" -> {
            val text = string("text")
            val title = textOf(json, "title")
            Action { Dialogs.message(title ?: it.title, it.fill(text)) }
        }
        else -> throw LayoutException("Unknown action: $type")
    }
}
