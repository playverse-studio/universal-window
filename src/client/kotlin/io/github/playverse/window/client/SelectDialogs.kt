package io.github.playverse.window.client

import com.mojang.authlib.GameProfile
import io.github.playverse.window.api.Choice
import io.github.playverse.window.api.Dialog
import io.github.playverse.window.api.Window
import net.minecraft.ChatFormatting
import net.minecraft.ResourceLocationException
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.components.PlayerFaceRenderer
import net.minecraft.client.gui.screens.Screen
import net.minecraft.core.Registry
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.tags.TagKey
import net.minecraft.world.entity.EntityType
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.SpawnEggItem
import net.minecraft.world.level.ItemLike
import net.minecraft.world.level.block.Block
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.function.Supplier
import kotlin.io.path.exists
import kotlin.io.path.extension
import kotlin.io.path.isDirectory
import kotlin.io.path.isHidden
import kotlin.io.path.name

/** Looks up a tag, a single id or everything. Looks again every time, as tags change with the world. */
private fun <T : Any> matching(registry: Registry<T>, type: String?): () -> List<Pair<ResourceLocation, T>> {
    val id = try {
        type?.removePrefix("#")?.let(ResourceLocation::parse)
    } catch (e: ResourceLocationException) {
        throw IllegalArgumentException("Invalid type: $type", e)
    }
    return {
        val values = when {
            id == null -> registry.toList()
            type!!.startsWith("#") -> registry.getTag(TagKey.create(registry.key(), id)).map { tag -> tag.map { it.value() } }.orElse(emptyList())
            else -> listOfNotNull(registry.getOptional(id).orElse(null))
        }
        values.map { registry.getKey(it)!! to it }
    }
}

private fun <T : Any> choice(id: ResourceLocation, value: T, name: String, item: ItemLike?): Choice<T> {
    val stack = item?.let(::ItemStack)?.takeUnless { it.isEmpty }
    return Choice(value, name, id.toString(), stack?.let { { graphics, x, y -> graphics.renderItem(it, x, y) } })
}

private fun <T : Any> Choice<T>.withItemTooltip(item: ItemLike): Choice<T> {
    val stack = ItemStack(item)
    if (stack.isEmpty) return this
    tooltip = Supplier {
        val client = Minecraft.getInstance()
        // Advanced tooltips have the ID already.
        val id = if (client.options.advancedItemTooltips) null else Component.literal(id).withStyle(ChatFormatting.GRAY)
        Screen.getTooltipFromItem(client, stack) + listOfNotNull(id)
    }
    return this
}

internal fun itemChoices(type: String?): () -> List<Choice<Item>> {
    val items = matching(BuiltInRegistries.ITEM, type)
    return { items().filter { it.second != Items.AIR }.map { (id, item) -> choice(id, item, item.description.string, item).withItemTooltip(item) } }
}

internal fun blockChoices(type: String?): () -> List<Choice<Block>> {
    val blocks = matching(BuiltInRegistries.BLOCK, type)
    return { blocks().filter { !it.second.defaultBlockState().isAir }.map { (id, block) -> choice(id, block, block.name.string, block).withItemTooltip(block) } }
}

internal fun entityChoices(type: String?): () -> List<Choice<EntityType<*>>> {
    val types = matching(BuiltInRegistries.ENTITY_TYPE, type)
    return { types().map { (id, entity) -> choice(id, entity, entity.description.string, SpawnEggItem.byId(entity)) } }
}

internal fun playerChoices(): List<Choice<GameProfile>> = Minecraft.getInstance().connection?.onlinePlayers.orEmpty()
    .sortedBy { it.profile.name.lowercase() }
    .map { player ->
        val name = player.tabListDisplayName?.string ?: player.profile.name
        Choice(player.profile, name, player.profile.name) { graphics, x, y -> PlayerFaceRenderer.draw(graphics, player.skin, x, y, 16) }
    }

internal class ChoiceDialog<T : Any>(private val title: String, private val isGrid: Boolean, private val choices: () -> List<Choice<T>>) : Dialog<T> {

    override var initial: T? = null

    override fun show(onResult: (T?) -> Unit): Window {
        var answer: T? = null
        lateinit var window: Window
        fun accept(choice: Choice<T>) {
            answer = choice.value
            window.close()
        }
        val panel = ChoicePanel(isGrid, { window.showSelection(it) }, ::accept)
        window = Desktop.openDialog("select", title, panel)
        panel.choices = choices()
        panel.choices.find { it.value == initial }?.let(panel::select)
        window.onChange("search") { panel.search(it as String) }
        window.onClick("ok") { panel.selected?.let(::accept) }
        window.onClose { onResult(answer) }
        return window
    }
}

private fun Window.showSelection(choice: Choice<*>?) {
    setText("detail", if (choice == null) "" else if (choice.id.isEmpty() || choice.id == choice.name) choice.name else "${choice.name} (${choice.id})")
    setEnabled("ok", choice != null)
}

internal class ColorDialog(private val title: String) : Dialog<Int> {

    override var initial: Int? = null

    override fun show(onResult: (Int?) -> Unit): Window {
        var answer: Int? = null
        var color = (initial ?: 0xFFFFFF) and 0xFFFFFF
        val window = Desktop.openDialog("color", title)
        val channels = listOf("red" to 16, "green" to 8, "blue" to 0)
        fun showChannels() = channels.forEach { (name, shift) -> window[name] = color shr shift and 0xFF }
        fun showHex() {
            window["hex"] = "%06X".format(color)
            window.setEnabled("ok", true)
        }
        showChannels()
        showHex()
        window.setPainter("preview") { frame -> frame.gui { graphics, width, height -> graphics.fill(0, 0, width, height, color or 0xFF000000.toInt()) } }
        for ((name, shift) in channels) window.onChange(name) {
            color = color and (0xFF shl shift).inv() or ((it as Int) shl shift)
            showHex()
        }
        window.onChange("hex") {
            val typed = (it as String).takeIf { text -> text.length == 6 }?.toIntOrNull(16)?.takeIf { value -> value >= 0 }
            window.setEnabled("ok", typed != null)
            if (typed != null) {
                color = typed
                showChannels()
            }
        }
        window.onClick("ok") {
            answer = color
            window.close()
        }
        window.onClose { onResult(answer) }
        return window
    }
}

internal class FileDialog(private val title: String, folder: Path, private val extensions: Set<String>) : Dialog<Path> {

    private val start = folder.toAbsolutePath().normalize()

    override var initial: Path? = null

    override fun show(onResult: (Path?) -> Unit): Window {
        var answer: Path? = null
        lateinit var window: Window
        lateinit var panel: ChoicePanel<Path>
        fun open(folder: Path) {
            window.setText("folder", folder.toString())
            window["search"] = ""
            panel.choices = list(folder)
        }
        fun accept(choice: Choice<Path>) {
            if (choice.value.isDirectory()) return open(choice.value)
            answer = choice.value
            window.close()
        }
        panel = ChoicePanel(false, { window.showSelection(it) }, ::accept)
        window = Desktop.openDialog("file", title, panel)
        val selected = initial?.toAbsolutePath()?.normalize()?.takeIf { it.exists() }
        open(selected?.parent ?: start)
        panel.choices.find { it.value == selected }?.let(panel::select)
        window.onChange("search") { panel.search(it as String) }
        window.onClick("ok") { panel.selected?.let(::accept) }
        window.onClose { onResult(answer) }
        return window
    }

    private fun list(folder: Path): List<Choice<Path>> {
        val files = try {
            Files.list(folder).use { it.toList() }
        } catch (e: IOException) {
            LOGGER.warn("Cannot list {}: {}", folder, e.toString())
            emptyList()
        }
        val visible = files.filter { !it.isHidden() && (it.isDirectory() || extensions.isEmpty() || extensions.any { extension -> extension.equals(it.extension, true) }) }
        val sorted = visible.sortedWith(compareBy({ !it.isDirectory() }, { it.name.lowercase() }))
        val chest = ItemStack(Items.CHEST)
        val paper = ItemStack(Items.PAPER)
        fun choice(path: Path, name: String): Choice<Path> {
            val icon = if (path.isDirectory()) chest else paper
            return Choice(path, name) { graphics, x, y -> graphics.renderItem(icon, x, y) }
        }
        return listOfNotNull(folder.parent?.let { choice(it, "..") }) + sorted.map { choice(it, it.name) }
    }
}
