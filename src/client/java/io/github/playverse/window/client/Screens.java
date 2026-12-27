package io.github.playverse.window.client;

import icyllis.modernui.fragment.Fragment;
import icyllis.modernui.mc.MuiModApi;
import net.minecraft.client.gui.screens.Screen;

// Kotlin cannot infer the intersection type that createScreen returns.
final class Screens {

    static Screen create(Fragment fragment, Screen previous) {
        return MuiModApi.get().createScreen(fragment, null, previous);
    }

    private Screens() {
    }
}
