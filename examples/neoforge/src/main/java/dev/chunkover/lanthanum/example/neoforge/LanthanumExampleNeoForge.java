package dev.chunkover.lanthanum.example.neoforge;

import dev.chunkover.lanthanum.example.ExampleScenario;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.lifecycle.ClientStoppingEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod("lanthanum_example")
public final class LanthanumExampleNeoForge {
    private static ExampleScenario scenario;

    public LanthanumExampleNeoForge(IEventBus modEventBus) {
        modEventBus.addListener(this::onClientSetup);
        NeoForge.EVENT_BUS.addListener(this::onClientStopping);
    }

    private void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> scenario = ExampleScenario.start());
    }

    private void onClientStopping(ClientStoppingEvent event) {
        if (scenario != null) {
            scenario.close();
            scenario = null;
        }
    }
}
