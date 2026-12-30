package io.github.playverse.window.client;

import net.neoforged.fml.common.Mod;

@Mod(value = "universal_window", dist = net.neoforged.api.distmarker.Dist.CLIENT)
public final class WindowClientNeoForge {
    public WindowClientNeoForge(net.neoforged.bus.api.IEventBus bus) {
        io.github.playverse.window.neoforge.ClientHooks.INSTANCE.setBus(bus);
        WindowClient.INSTANCE.onInitializeClient();
    }
}
