package io.github.playverse.window.client;

import net.fabricmc.api.ClientModInitializer;

public final class WindowClientFabric implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        WindowClient.INSTANCE.onInitializeClient();
    }
}
