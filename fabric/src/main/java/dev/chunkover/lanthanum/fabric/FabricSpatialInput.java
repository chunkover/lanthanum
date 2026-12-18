package dev.chunkover.lanthanum.fabric;

import dev.chunkover.lanthanum.LanthanumCommon;
import dev.chunkover.lanthanum.core.math.Ray3;
import dev.chunkover.lanthanum.core.math.Vec3;
import dev.chunkover.lanthanum.core.ui.SpatialRuntimeInputRouter;
import dev.chunkover.lanthanum.core.ui.event.PointerButton;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;

import java.util.Optional;

/**
 * Fabric input bridge for the first-person spatial pointer.
 *
 * <p>The locked first-person camera direction is the pointer ray. The primary
 * mouse button is routed to the nearest interactive spatial UI surface and
 * vanilla attack handling is cancelled while that surface is under the
 * crosshair. Free-cursor and screen input are intentionally left to Minecraft.</p>
 */
final class FabricSpatialInput {
    private static final SpatialRuntimeInputRouter ROUTER =
        new SpatialRuntimeInputRouter(LanthanumCommon.clientRuntime());

    private static volatile boolean pointerOverUi;

    private FabricSpatialInput() {
    }

    static void initialize() {
        ClientTickEvents.END_CLIENT_TICK.register(FabricSpatialInput::onEndClientTick);
        ClientPreAttackCallback.EVENT.register(
            (client, player, clickCount) -> pointerOverUi
        );
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            pointerOverUi = false;
            ROUTER.close();
        });
    }

    private static void onEndClientTick(Minecraft client) {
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
}
