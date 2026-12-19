package dev.chunkover.lanthanum.example.fabric;

import dev.chunkover.lanthanum.example.ExampleScenario;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;

public final class LanthanumExampleFabricClient implements ClientModInitializer {
    private static ExampleScenario scenario;

    @Override
    public void onInitializeClient() {
        scenario = ExampleScenario.start();
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            if (scenario != null) {
                scenario.close();
                scenario = null;
            }
        });
    }
}
