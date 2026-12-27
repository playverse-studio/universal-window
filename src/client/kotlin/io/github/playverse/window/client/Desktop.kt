package io.github.playverse.window.client

import icyllis.modernui.fragment.Fragment
import icyllis.modernui.mc.MuiModApi
import icyllis.modernui.mc.MuiScreen
import icyllis.modernui.mc.ScreenCallback
import icyllis.modernui.util.DataSet
import icyllis.modernui.view.KeyEvent
import icyllis.modernui.view.LayoutInflater
import icyllis.modernui.view.View
import icyllis.modernui.view.ViewGroup
import io.github.playverse.window.api.TexturePainter
import io.github.playverse.window.api.Window
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen
import net.minecraft.resources.ResourceLocation
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/** Keeps the open windows and the screen that shows them. Runs on the client thread. */
internal object Desktop {

    private val TEXTURE = ResourceLocation.fromNamespaceAndPath(MOD_ID, "texture")

    val windows = CopyOnWriteArrayList<OpenWindow>()

    private val setups = ConcurrentHashMap<ResourceLocation, CopyOnWriteArrayList<(Window) -> Unit>>()
    private val client get() = Minecraft.getInstance()
    private var fragment: DesktopFragment? = null

    fun register(id: ResourceLocation, setup: (Window) -> Unit) {
        setups.computeIfAbsent(id) { CopyOnWriteArrayList() } += setup
    }

    fun open(id: ResourceLocation): Window {
        check(client.isSameThread) { "Windows must be opened on the client thread" }
        windows.find { it.id == id && !it.isMultiple }?.let {
            it.toFront()
            return it
        }
        return show(OpenWindow(id, Layouts[id]))
    }

    fun openTexture(title: String, width: Int, height: Int, painter: TexturePainter): Window {
        check(client.isSameThread) { "Windows must be opened on the client thread" }
        val window = OpenWindow(TEXTURE, Layouts[TEXTURE], width to height)
        window.title = title
        window.setPainter("texture", painter)
        return show(window)
    }

    fun openDialog(name: String, title: String, choices: ChoicePanel<*>? = null): Window {
        check(client.isSameThread) { "Dialogs must be opened on the client thread" }
        val id = ResourceLocation.fromNamespaceAndPath(MOD_ID, "dialog/$name")
        val window = OpenWindow(id, Layouts[id])
        window.title = title
        window.choices = choices
        // A dialog looks like the window it belongs to.
        windows.lastOrNull()?.let { window.defaultStyle = it.styleName }
        return show(window)
    }

    fun isShownBy(screen: Screen) = fragment != null && (screen as? MuiScreen)?.fragment === fragment

    private fun show(window: OpenWindow): Window {
        windows += window
        setups[window.id]?.forEach { it(window) }
        val fragment = fragment ?: DesktopFragment().also {
            fragment = it
            client.setScreen(Screens.create(it, client.screen))
        }
        MuiModApi.postToUiThread { fragment.view?.show(window) }
        return window
    }

    fun close(window: OpenWindow) {
        if (!windows.remove(window)) return
        window.isOpen = false
        MuiModApi.postToUiThread { window.frame?.let { it.desktop.remove(it) } }
        window.notifyClosed()
        // Later, so that a window closed to open another one keeps the screen.
        client.tell { if (windows.isEmpty()) closeScreen() }
    }

    fun rebuild() = windows.forEach {
        it.layout = Layouts[it.id]
        MuiModApi.postToUiThread { it.frame?.build() }
    }

    fun onDestroyed(destroyed: DesktopFragment) = client.execute {
        if (fragment !== destroyed) return@execute
        fragment = null
        closeAll()
    }

    private fun closeScreen() {
        val screen = client.screen as? MuiScreen ?: return
        if (screen.fragment !== fragment) return
        fragment = null
        client.setScreen(screen.previousScreen)
    }

    private fun closeAll() {
        val closed = windows.toList()
        windows.clear()
        closed.forEach {
            it.isOpen = false
            it.notifyClosed()
        }
    }
}

internal class DesktopFragment : Fragment(), ScreenCallback {

    var view: DesktopView? = null
        private set

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: DataSet?): View =
        DesktopView(requireContext()).also {
            view = it
            Desktop.windows.forEach(it::show)
        }

    override fun onDestroyView() {
        super.onDestroyView()
        view = null
        Desktop.onDestroyed(this)
    }

    override fun isPauseScreen() = false

    // Without a world there is nothing else to draw behind the windows.
    override fun hasDefaultBackground() = Minecraft.getInstance().level == null

    override fun shouldBlurBackground() = false

    // The inventory key must stay typeable.
    override fun isBackKey(keyCode: Int, event: KeyEvent) = keyCode == KeyEvent.KEY_ESCAPE

    override fun shouldClose(): Boolean {
        MuiModApi.postToUiThread { view?.closeActive() }
        return false
    }
}
