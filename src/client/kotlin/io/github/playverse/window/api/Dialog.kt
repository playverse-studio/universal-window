package io.github.playverse.window.api

import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import java.util.function.Supplier

/** A modal window that asks for a [T]. Create one with [Dialogs] and [show] it, as often as needed. */
interface Dialog<T : Any> {

    /** What is selected when the dialog opens, or null for nothing. */
    var initial: T?

    /**
     * Opens the dialog. Must be called on the client thread.
     *
     * It does not wait: [onResult] is called once on the client thread with the answer, or null if the player cancelled.
     */
    fun show(onResult: (T?) -> Unit): Window
}

/**
 * Something to pick in a [Dialogs.createSelectDialog].
 *
 * @property value what the dialog returns
 * @property name the name to show and to search for
 * @property id a second name to show and to search for, such as `minecraft:stone`
 * @property icon draws a picture, or null for none
 */
class Choice<T : Any> @JvmOverloads constructor(val value: T, val name: String, val id: String = "", val icon: ChoiceIcon? = null) {

    /** Returns the lines to show at the mouse pointer, or null to show the name and the ID. Called every frame while the mouse is over the choice. */
    var tooltip: Supplier<List<Component>>? = null
}

/** Draws the picture of a [Choice]. */
fun interface ChoiceIcon {

    /** Draws a picture of 16 by 16 GUI pixels with its top left corner at [x], [y]. */
    fun draw(graphics: GuiGraphics, x: Int, y: Int)
}
