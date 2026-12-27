package io.github.playverse.window.api

import net.minecraft.resources.ResourceLocation

/**
 * Small modal windows, like Swing's `JOptionPane`. They do not wait: the answer goes to a callback on the client thread.
 *
 * All methods must be called on the client thread. The looks come from `assets/universal_window/window/dialog/`.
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

    private fun open(name: String, title: String, text: String): Window {
        val window = Windows.open(ResourceLocation.fromNamespaceAndPath("universal_window", "dialog/$name"))
        window.title = title
        window.setText("text", text)
        return window
    }
}
