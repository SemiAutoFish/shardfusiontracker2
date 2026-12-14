client.gui.setScreen(new ShardTrackerScreen(SERVICE));
package com.shardtracker;

import com.mojang.blaze3d.platform.InputConstants;
import com.shardtracker.data.DataService;
import com.shardtracker.gui.ShardTrackerScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

public final class ShardTrackerClient implements ClientModInitializer {
    private static final DataService SERVICE = new DataService();

    private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(
            Identifier.fromNamespaceAndPath("shardtracker", "main"));

    private static final KeyMapping OPEN_KEY = KeyMappingHelper.registerKeyMapping(
            new KeyMapping("key.shardtracker.open", InputConstants.Type.KEYSYM, InputConstants.KEY_J, CATEGORY));

    @Override
    public void onInitializeClient() {
        SERVICE.start();
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            SERVICE.tick(client.gui.screen() instanceof ShardTrackerScreen);
            while (OPEN_KEY.consumeClick()) {
                if (client.player != null) {
                    Minecraft.getInstance().setScreen(new ShardTrackerScreen(SERVICE));
                }
            }
        });
    }
}
