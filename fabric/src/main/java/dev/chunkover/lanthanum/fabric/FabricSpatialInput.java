package dev.chunkover.lanthanum.fabric;

import dev.chunkover.lanthanum.LanthanumCommon;
import dev.chunkover.lanthanum.core.math.Ray3;
import dev.chunkover.lanthanum.core.math.Vec3;
import dev.chunkover.lanthanum.core.ui.SpatialRuntimeInputRouter;
import dev.chunkover.lanthanum.core.ui.event.PointerButton;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.client.player.ClientHotbarScrollEvents;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;

import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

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
        ClientHotbarScrollEvents.ALLOW.register((inventory, currentSlot, newSlot, scrollX, scrollY) -> {
            Optional<Ray3> ray = currentRay(Minecraft.getInstance());
            return ray.isEmpty() || !ROUTER.scroll(ray, scrollX, scrollY);
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            pointerOverUi = false;
            ROUTER.close();
        });
    }

    private static void onEndClientTick(Minecraft client) {
        Optional<Ray3> ray = currentRay(client);
        if (ray.isEmpty()) {
            pointerOverUi = ROUTER.update(Optional.empty(), PointerButton.NONE);
            return;
        }

        pointerOverUi = ROUTER.update(ray, heldButtons(client));
    }

    private static Set<PointerButton> heldButtons(Minecraft client) {
        EnumSet<PointerButton> buttons = EnumSet.noneOf(PointerButton.class);
        if (client.options.keyAttack.isDown()) buttons.add(PointerButton.PRIMARY);
        if (client.options.keyUse.isDown()) buttons.add(PointerButton.SECONDARY);
        if (client.options.keyPickItem.isDown()) buttons.add(PointerButton.MIDDLE);
        return buttons;
    }

    private static Optional<Ray3> currentRay(Minecraft client) {
        if (client.level == null || client.player == null || !client.mouseHandler.isMouseGrabbed()) {
            return Optional.empty();
        }

        Camera camera = client.gameRenderer.mainCamera();
        if (camera == null || !camera.isInitialized()) return Optional.empty();

        var position = camera.position();
        var forward = camera.forwardVector();
        return Optional.of(new Ray3(
            new Vec3(position.x, position.y, position.z),
            new Vec3(forward.x(), forward.y(), forward.z())
        ));
    }
}
