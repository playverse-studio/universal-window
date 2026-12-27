package io.github.playverse.window.api

import io.github.playverse.window.client.Desktop
import net.minecraft.resources.ResourceLocation

/**
 * Opens windows laid out in `assets/<namespace>/window/<path>.json`.
 *
 * Any number of windows can be open at once. They share one screen and can be moved, resized, minimized and maximized.
 */
object Windows {

    /** The windows that are open now. */
    @JvmStatic
    val opened: List<Window> get() = Desktop.windows

    /**
     * Calls [setup] on the client thread for every new window of layout [id], however it was opened.
     *
     * Register listeners and fill in values here. Call this once, when the mod is initialized.
     */
    @JvmStatic
    fun register(id: ResourceLocation, setup: (Window) -> Unit) = Desktop.register(id, setup)

    /**
     * Opens a window of layout [id]. Must be called on the client thread.
     *
     * If one is already open it is brought to the front and returned instead, unless the layout has `"multiple": true`.
     * A missing or broken layout opens a window that shows the error.
     */
    @JvmStatic
    fun open(id: ResourceLocation): Window = Desktop.open(id)
}
