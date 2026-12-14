package dev.chunkover.lanthanum.fabric;

import dev.chunkover.lanthanum.LanthanumCommon;
import net.fabricmc.api.ModInitializer;

public final class LanthanumFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        LanthanumCommon.initialize();
    }
}
