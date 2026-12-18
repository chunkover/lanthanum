package dev.chunkover.lanthanum.fabric;

import net.fabricmc.api.ClientModInitializer;

public final class LanthanumFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        FabricLevelRenderHooks.initialize();
        FabricSpatialInput.initialize();
    }
}
