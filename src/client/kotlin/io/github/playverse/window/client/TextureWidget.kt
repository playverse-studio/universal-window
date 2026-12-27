package io.github.playverse.window.client

import com.mojang.blaze3d.pipeline.TextureTarget
import com.mojang.blaze3d.platform.GlStateManager
import com.mojang.blaze3d.platform.Lighting
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.VertexSorting
import icyllis.arc3d.granite.GraniteImage
import icyllis.arc3d.opengl.GLTexture
import icyllis.modernui.core.Context
import icyllis.modernui.graphics.Bitmap
import icyllis.modernui.graphics.Canvas
import icyllis.modernui.graphics.Image
import icyllis.modernui.mc.MuiModApi
import icyllis.modernui.view.View
import io.github.playverse.window.api.Element
import io.github.playverse.window.api.TextureFrame
import io.github.playverse.window.api.TexturePainter
import io.github.playverse.window.api.Widget
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.navigation.ScreenRectangle
import net.minecraft.network.chat.Component
import org.joml.Matrix4f
import org.lwjgl.opengl.GL33C
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.ceil
import kotlin.math.max

internal class TextureWidget(element: Element) : Widget(TextureView(element.context)) {

    init {
        if (element.has("on_click")) view.setOnClickListener { element.clicked() }
    }

    override fun setPainter(painter: TexturePainter) {
        (view as TextureView).surface.painter = painter
    }
}

/** Shows an image of Modern UI that the render thread keeps filling, so that other windows can cover it like any other view. */
internal open class TextureView(context: Context) : View(context) {

    val surface = TextureSurface(::invalidate)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) = setMeasuredDimension(resolveSize(0, widthMeasureSpec), resolveSize(0, heightMeasureSpec))

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        super.onSizeChanged(width, height, oldWidth, oldHeight)
        if (isAttachedToWindow) createImage()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        createImage()
        TextureSurfaces += surface
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        TextureSurfaces -= surface
        surface.image?.close()
        surface.image = null
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        surface.isVisible = isVisible
    }

    private fun createImage() {
        val old = surface.image
        surface.image = if (width <= 0 || height <= 0) null
        else Bitmap.createBitmap(width, height, Bitmap.Format.RGBA_8888).use { Image.createTextureFromBitmap(it) }
        old?.close()
    }

    override fun onDraw(canvas: Canvas) {
        surface.image?.let { canvas.drawImage(it, 0f, 0f, null) }
    }
}

internal object TextureSurfaces {

    private val surfaces = CopyOnWriteArrayList<TextureSurface>()

    /** Shown at the mouse pointer above all windows. Has to be set again in every frame. */
    var tooltip = emptyList<Component>()

    fun register() = ScreenEvents.AFTER_INIT.register { _, screen, _, _ ->
        if (!Desktop.isShownBy(screen)) return@register
        ScreenEvents.beforeRender(screen).register { _, graphics, _, _, _ ->
            graphics.flush()
            tooltip = emptyList()
            val partialTick = Minecraft.getInstance().timer.getGameTimeDeltaPartialTick(false)
            surfaces.forEach { it.paint(partialTick) }
        }
        ScreenEvents.afterRender(screen).register { _, graphics, mouseX, mouseY, _ ->
            if (tooltip.isNotEmpty()) graphics.renderComponentTooltip(Minecraft.getInstance().font, tooltip, mouseX, mouseY)
        }
    }

    operator fun plusAssign(surface: TextureSurface) {
        surfaces += surface
    }

    operator fun minusAssign(surface: TextureSurface) {
        surfaces -= surface
        Minecraft.getInstance().execute(surface::release)
    }
}

/** Paints into a framebuffer and copies the result into [image]. */
internal class TextureSurface(private val onPainted: () -> Unit) : TextureFrame {

    @Volatile
    var painter: TexturePainter? = null

    @Volatile
    var image: Image? = null

    @Volatile
    var isVisible = false

    private var buffer: TextureTarget? = null
    private var copyBuffer = 0

    override val target get() = buffer ?: error("The frame is only valid while painting")
    override val width get() = target.width
    override val height get() = target.height
    override var partialTick = 0f
        private set

    fun paint(partialTick: Float) {
        val painter = painter ?: return
        val image = image ?: return
        if (!isVisible) return
        val texture = ((image.nativeImage as? GraniteImage)?.imageProxyView?.proxy?.image as? GLTexture)?.handle ?: return
        if (texture == 0) return

        val old = buffer
        if (old == null) buffer = TextureTarget(image.width, image.height, true, Minecraft.ON_OSX)
        else if (old.width != image.width || old.height != image.height) old.resize(image.width, image.height, Minecraft.ON_OSX)
        this.partialTick = partialTick
        RenderSystem.disableScissor()
        RenderSystem.backupProjectionMatrix()
        val modelView = RenderSystem.getModelViewStack().pushMatrix()
        try {
            target.setClearColor(0f, 0f, 0f, 1f)
            target.clear(Minecraft.ON_OSX)
            target.bindWrite(true)
            painter.paint(this)
            present(texture)
        } finally {
            modelView.popMatrix()
            RenderSystem.applyModelViewMatrix()
            RenderSystem.restoreProjectionMatrix()
            Minecraft.getInstance().mainRenderTarget.bindWrite(true)
        }
        MuiModApi.postToUiThread(onPainted)
    }

    /** Modern UI wants the top row first and, as blending in Minecraft leaves holes in it, an opaque alpha channel. */
    private fun present(texture: Int) {
        RenderSystem.disableScissor()
        attach(GL33C.GL_DRAW_FRAMEBUFFER, texture)
        GlStateManager._glBindFramebuffer(GL33C.GL_READ_FRAMEBUFFER, target.frameBufferId)
        GL33C.glBlitFramebuffer(0, 0, width, height, 0, height, width, 0, GL33C.GL_COLOR_BUFFER_BIT, GL33C.GL_NEAREST)
        RenderSystem.colorMask(false, false, false, true)
        RenderSystem.clearColor(0f, 0f, 0f, 1f)
        RenderSystem.clear(GL33C.GL_COLOR_BUFFER_BIT, Minecraft.ON_OSX)
        RenderSystem.colorMask(true, true, true, true)
        detach(GL33C.GL_DRAW_FRAMEBUFFER)
    }

    override fun copy(texture: Int, width: Int, height: Int, isTopFirst: Boolean) {
        RenderSystem.disableScissor()
        attach(GL33C.GL_READ_FRAMEBUFFER, texture)
        GlStateManager._glBindFramebuffer(GL33C.GL_DRAW_FRAMEBUFFER, target.frameBufferId)
        val bottom = if (isTopFirst) this.height else 0
        GL33C.glBlitFramebuffer(0, 0, width, height, 0, bottom, this.width, this.height - bottom, GL33C.GL_COLOR_BUFFER_BIT, GL33C.GL_LINEAR)
        detach(GL33C.GL_READ_FRAMEBUFFER)
        target.bindWrite(true)
    }

    private fun attach(binding: Int, texture: Int) {
        if (copyBuffer == 0) copyBuffer = GlStateManager.glGenFramebuffers()
        GlStateManager._glBindFramebuffer(binding, copyBuffer)
        GL33C.glFramebufferTexture2D(binding, GL33C.GL_COLOR_ATTACHMENT0, GL33C.GL_TEXTURE_2D, texture, 0)
    }

    // An attached texture would stay alive after its owner deletes it.
    private fun detach(binding: Int) = GL33C.glFramebufferTexture2D(binding, GL33C.GL_COLOR_ATTACHMENT0, GL33C.GL_TEXTURE_2D, 0, 0)

    override fun gui(draw: (GuiGraphics, Int, Int) -> Unit) {
        val client = Minecraft.getInstance()
        val scale = client.window.guiScale.toFloat()
        val modelView = RenderSystem.getModelViewStack().pushMatrix()
        RenderSystem.backupProjectionMatrix()
        // The same depth range as in GameRenderer.
        RenderSystem.setProjectionMatrix(Matrix4f().setOrtho(0f, width / scale, height / scale, 0f, 1000f, 21000f), VertexSorting.ORTHOGRAPHIC_Z)
        modelView.translation(0f, 0f, -11000f)
        RenderSystem.applyModelViewMatrix()
        Lighting.setupFor3DItems()
        try {
            val graphics = FrameGraphics(client, height, scale)
            draw(graphics, ceil(width / scale).toInt(), ceil(height / scale).toInt())
            graphics.flush()
        } finally {
            RenderSystem.disableScissor()
            modelView.popMatrix()
            RenderSystem.applyModelViewMatrix()
            RenderSystem.restoreProjectionMatrix()
        }
    }

    fun release() {
        buffer?.destroyBuffers()
        buffer = null
        if (copyBuffer != 0) GlStateManager._glDeleteFramebuffers(copyBuffer)
        copyBuffer = 0
    }
}

/** Clips to a frame of [frameHeight] pixels, while the original takes the height of the game window. */
private class FrameGraphics(client: Minecraft, private val frameHeight: Int, private val scale: Float) : GuiGraphics(client, client.renderBuffers().bufferSource()) {

    private val clips = ArrayDeque<ScreenRectangle>()

    override fun enableScissor(minX: Int, minY: Int, maxX: Int, maxY: Int) {
        val clip = ScreenRectangle(minX, minY, maxX - minX, maxY - minY)
        clips += clips.lastOrNull()?.let { it.intersection(clip) ?: ScreenRectangle.empty() } ?: clip
        applyClip()
    }

    override fun disableScissor() {
        check(clips.isNotEmpty()) { "Scissor stack underflow" }
        clips.removeLast()
        applyClip()
    }

    override fun containsPointInScissor(x: Int, y: Int) = clips.lastOrNull()?.containsPoint(x, y) ?: true

    private fun applyClip() {
        flush()
        val clip = clips.lastOrNull()
        if (clip == null) RenderSystem.disableScissor()
        else RenderSystem.enableScissor(
            (clip.left() * scale).toInt(), (frameHeight - clip.bottom() * scale).toInt(),
            max(0, (clip.width() * scale).toInt()), max(0, (clip.height() * scale).toInt())
        )
    }
}
