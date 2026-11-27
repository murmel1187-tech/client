package dev.sinus.client;

import dev.sinus.client.modrinth.ModrinthClient;
import dev.sinus.client.ui.theme.ThemeManager;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class SinusClient implements ClientModInitializer {

    public static final String MOD_ID = "sinusclient";
    public static final String NAME = "Sinus Client";
    public static final Logger LOGGER = LoggerFactory.getLogger(NAME);

    private static ModrinthClient modrinth;

    @Override
    public void onInitializeClient() {
        ThemeManager.get();
        modrinth = new ModrinthClient();
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> modrinth.close());
        LOGGER.info("{} initialisiert.", NAME);
    }

    public static ModrinthClient modrinth() {
        return modrinth;
    }
}
