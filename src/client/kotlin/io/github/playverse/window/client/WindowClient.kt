package io.github.playverse.window.client

import io.github.playverse.window.api.WidgetTypes
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback
import net.fabricmc.fabric.api.resource.ResourceManagerHelper
import net.minecraft.commands.SharedSuggestionProvider
import net.minecraft.commands.arguments.ResourceLocationArgument
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.packs.PackType
import org.slf4j.Logger
import org.slf4j.LoggerFactory

internal const val MOD_ID = "universal_window"
internal val LOGGER: Logger = LoggerFactory.getLogger("Universal Window")

internal object WindowClient : ClientModInitializer {

    override fun onInitializeClient() {
        registerControls()
        registerContainers()
        WidgetTypes.register("choices", ::ChoicesWidget)
        TextureSurfaces.register()
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(Layouts)
        ClientCommandRegistrationCallback.EVENT.register { dispatcher, _ ->
            dispatcher.register(
                literal("window").then(
                    argument("id", ResourceLocationArgument.id())
                        .suggests { _, builder -> SharedSuggestionProvider.suggestResource(Layouts.ids, builder) }
                        .executes {
                            val id = it.getArgument("id", ResourceLocation::class.java)
                            // The chat screen closes itself after running the command.
                            it.source.client.tell { Desktop.open(id) }
                            1
                        }
                )
            )
        }
    }
}
