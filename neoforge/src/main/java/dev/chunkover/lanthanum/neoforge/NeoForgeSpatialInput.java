package dev.chunkover.lanthanum.neoforge;

import dev.chunkover.lanthanum.LanthanumCommon;
import dev.chunkover.lanthanum.core.math.Ray3;
import dev.chunkover.lanthanum.core.math.Vec3;
import dev.chunkover.lanthanum.core.ui.SpatialRuntimeInputRouter;
import dev.chunkover.lanthanum.core.ui.event.PointerButton;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;

import java.util.Optional;

/**
 * NeoForge input bridge for the first-person spatial pointer.
 *
 * <p>The locked first-person camera direction is the pointer ray. The primary
 * mouse button is routed to the nearest interactive spatial UI surface and
 * vanilla attack handling is cancelled while that surface is under the
 * crosshair. Free-cursor and screen input are intentionally left to Minecraft.</p>
 */
@EventBusSubscriber(modid = LanthanumCommon.MOD_ID, value = Dist.CLIENT)
final class NeoForgeSpatialInput {
    private static final SpatialRuntimeInputRouter ROUTER =
        new SpatialRuntimeInputRouter(LanthanumCommon.clientRuntime());

    private static volatile boolean pointerOverUi;

    private NeoForgeSpatialInput() {
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null || client.screen != null
            || !client.mouseHandler.isMouseGrabbed()) {
            pointerOverUi = ROUTER.update(Optional.empty(), PointerButton.NONE);
            return;
        }

        Camera camera = client.gameRenderer.mainCamera();
        if (camera == null || !camera.isInitialized()) {
            pointerOverUi = ROUTER.update(Optional.empty(), PointerButton.NONE);
            return;
        }

        var position = camera.position();
        var forward = camera.forwardVector();
        Ray3 ray = new Ray3(
            new Vec3(position.x, position.y, position.z),
            new Vec3(forward.x(), forward.y(), forward.z())
        );
        PointerButton button = client.mouseHandler.isLeftPressed()
            ? PointerButton.PRIMARY
            : PointerButton.NONE;
        pointerOverUi = ROUTER.update(Optional.of(ray), button);
    }

    @SubscribeEvent
    static void onInteractionKey(InputEvent.InteractionKeyMappingTriggered event) {
        if (pointerOverUi && event.isAttack()) {
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    static void shutdown() {
        pointerOverUi = false;
        ROUTER.close();
    }
}
