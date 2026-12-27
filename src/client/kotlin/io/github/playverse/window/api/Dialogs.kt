package io.github.playverse.window.api

import com.mojang.authlib.GameProfile
import io.github.playverse.window.client.ChoiceDialog
import io.github.playverse.window.client.ColorDialog
import io.github.playverse.window.client.FileDialog
import io.github.playverse.window.client.blockChoices
import io.github.playverse.window.client.entityChoices
import io.github.playverse.window.client.itemChoices
import io.github.playverse.window.client.playerChoices
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.entity.EntityType
import net.minecraft.world.item.Item
import net.minecraft.world.level.block.Block
import java.nio.file.Path

/**
 * Small modal windows, like Swing's `JOptionPane`. They do not wait: the answer goes to a callback on the client thread.
 *
 * The `create` methods make a [Dialog] to pick something, which opens with [Dialog.show].
 *
 * All other methods must be called on the client thread. The looks come from `assets/universal_window/window/dialog/`.
 */
object Dialogs {

    /** Shows [text] with an OK button. */
    @JvmStatic
    @JvmOverloads
    fun message(title: String, text: String, onClose: () -> Unit = {}): Window = open("message", title, text).also { it.onClose(onClose) }

    /** Asks a yes or no question. Closing the dialog counts as no. */
    @JvmStatic
    fun confirm(title: String, text: String, onAnswer: (Boolean) -> Unit): Window {
        var answer = false
        return open("confirm", title, text).also {
            it.onClick("yes") {
                answer = true
                it.close()
            }
            it.onClose { onAnswer(answer) }
        }
    }

    /** Asks for a line of text. The answer is null if the dialog was cancelled. */
    @JvmStatic
    @JvmOverloads
    fun input(title: String, text: String, initial: String = "", onAnswer: (String?) -> Unit): Window {
        var answer: String? = null
        return open("input", title, text).also {
            it["input"] = initial
            it.onClick("ok") {
                answer = it["input"] as String
                it.close()
            }
            it.onClose { onAnswer(answer) }
        }
    }

    /**
     * Creates a dialog that picks an item.
     *
     * @param type a tag such as `#minecraft:logs`, the id of a single item, or null for all items. Tags are only known in a world.
     * @throws IllegalArgumentException if [type] is not a valid id
     */
    @JvmStatic
    @JvmOverloads
    fun createItemSelectDialog(title: String, type: String? = null): Dialog<Item> = ChoiceDialog(title, true, itemChoices(type))

    /**
     * Creates a dialog that picks a block.
     *
     * @param type a tag such as `#minecraft:planks`, the id of a single block, or null for all blocks. Tags are only known in a world.
     * @throws IllegalArgumentException if [type] is not a valid id
     */
    @JvmStatic
    @JvmOverloads
    fun createBlockSelectDialog(title: String, type: String? = null): Dialog<Block> = ChoiceDialog(title, true, blockChoices(type))

    /**
     * Creates a dialog that picks an entity type.
     *
     * @param type a tag such as `#minecraft:undead`, the id of a single entity type, or null for all types. Tags are only known in a world.
     * @throws IllegalArgumentException if [type] is not a valid id
     */
    @JvmStatic
    @JvmOverloads
    fun createEntitySelectDialog(title: String, type: String? = null): Dialog<EntityType<*>> = ChoiceDialog(title, false, entityChoices(type))

    /** Creates a dialog that picks one of the players who are online when it opens. */
    @JvmStatic
    fun createPlayerSelectDialog(title: String): Dialog<GameProfile> = ChoiceDialog(title, false, ::playerChoices)

    /** Creates a dialog that picks a color, given as `0xRRGGBB`. */
    @JvmStatic
    fun createColorSelectDialog(title: String): Dialog<Int> = ColorDialog(title)

    /**
     * Creates a dialog that picks an existing file. The player can go to other folders.
     *
     * @param folder the folder to start in
     * @param extensions the file name extensions to show, such as `png`. Shows all files if there are none.
     */
    @JvmStatic
    fun createFileSelectDialog(title: String, folder: Path, vararg extensions: String): Dialog<Path> = FileDialog(title, folder, extensions.toSet())

    /**
     * Creates a dialog that picks one of [choices].
     *
     * @param isGrid whether to show only the icons, side by side
     */
    @JvmStatic
    @JvmOverloads
    fun <T : Any> createSelectDialog(title: String, choices: List<Choice<T>>, isGrid: Boolean = false): Dialog<T> = ChoiceDialog(title, isGrid) { choices }

    private fun open(name: String, title: String, text: String): Window {
        val window = Windows.open(ResourceLocation.fromNamespaceAndPath("universal_window", "dialog/$name"))
        window.title = title
        window.setText("text", text)
        return window
    }
}
