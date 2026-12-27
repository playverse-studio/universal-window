package io.github.playverse.window.client

import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener
import net.minecraft.resources.FileToIdConverter
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.packs.resources.Resource
import net.minecraft.server.packs.resources.ResourceManager

internal class LayoutException(message: String) : RuntimeException(message)

/** A parsed layout file, or the reason why it could not be parsed. */
internal class Layout(val json: JsonObject, val error: String? = null)

internal object Layouts : SimpleSynchronousResourceReloadListener {

    private val files = FileToIdConverter.json("window")
    private val theme = ResourceLocation.fromNamespaceAndPath(MOD_ID, "theme.json")

    @Volatile
    private var layouts = emptyMap<ResourceLocation, Layout>()

    val ids: Set<ResourceLocation> get() = layouts.keys

    operator fun get(id: ResourceLocation) = layouts[id] ?: Layout(JsonObject(), "assets/${id.namespace}/window/${id.path}.json not found")

    override fun getFabricId(): ResourceLocation = ResourceLocation.fromNamespaceAndPath(MOD_ID, "layouts")

    override fun onResourceManagerReload(manager: ResourceManager) {
        val swing = Style(Style.SWING, readStack(manager.getResourceStack(theme)))
        val others = manager.listResourceStacks("theme") { it.namespace == MOD_ID && it.path.endsWith(".json") }
        Styles.load(others.map { (file, stack) -> Style(file.path.removePrefix("theme/").removeSuffix(".json"), readStack(stack)) } + swing)
        layouts = files.listMatchingResources(manager).entries.associate { (file, resource) ->
            val id = files.fileToId(file)
            id to try {
                Layout(read(resource))
            } catch (e: JsonParseException) {
                LOGGER.error("Invalid window layout {}: {}", id, e.message)
                Layout(JsonObject(), e.cause?.message ?: e.message)
            }
        }
        Desktop.rebuild()
    }

    private fun readStack(stack: List<Resource>) = stack.mapNotNull {
        try {
            read(it)
        } catch (e: JsonParseException) {
            LOGGER.error("Invalid theme in {}: {}", it.sourcePackId(), e.message)
            null
        }
    }

    private fun read(resource: Resource): JsonObject {
        val json = resource.openAsReader().use(JsonParser::parseReader)
        return json as? JsonObject ?: throw JsonParseException("Not a JSON object")
    }
}
