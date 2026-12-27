package io.github.playverse.window.api

import com.mojang.blaze3d.pipeline.RenderTarget
import net.minecraft.client.gui.GuiGraphics

/** Draws what a `texture` widget shows. */
fun interface TexturePainter {

    /**
     * Draws one frame. Called on the client thread, which is also the render thread, for every frame while the widget is visible.
     *
     * [TextureFrame.target] is already bound and cleared to black. Bindings of framebuffers, the projection and the
     * model view matrix are restored afterwards; other render state must be left as it was found.
     */
    fun paint(frame: TextureFrame)
}

/** The texture that a [TexturePainter] draws into. Only valid during the call. */
interface TextureFrame {

    /** The framebuffer with a color texture and a depth buffer. It is replaced or resized when the widget changes size. */
    val target: RenderTarget

    /** The width of the texture in pixels, the same as the widget has on the screen. */
    val width: Int

    /** The height of the texture in pixels, the same as the widget has on the screen. */
    val height: Int

    /** The part of a tick that has passed since the last one. */
    val partialTick: Float

    /**
     * Fills the frame with an OpenGL texture that was rendered elsewhere, without leaving the GPU.
     *
     * The texture must be a 2D texture with a color format that belongs to Minecraft's context or one that shares with it.
     *
     * @param texture the OpenGL name of the texture
     * @param width the width of the texture in pixels
     * @param height the height of the texture in pixels
     * @param isTopFirst whether the first row is the top one, as in uploaded pictures. Rendered textures start at the bottom.
     */
    fun copy(texture: Int, width: Int, height: Int, isTopFirst: Boolean = false)

    /**
     * Draws with Minecraft's GUI functions, such as items, entities and text.
     *
     * [draw] gets the graphics and the size of the frame in GUI pixels.
     */
    fun gui(draw: (graphics: GuiGraphics, width: Int, height: Int) -> Unit)
}
