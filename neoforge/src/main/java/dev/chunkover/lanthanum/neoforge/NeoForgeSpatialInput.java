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

import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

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
        Optional<Ray3> ray = currentRay(client);
        if (ray.isEmpty()) {
            pointerOverUi = ROUTER.update(Optional.empty(), PointerButton.NONE);
            return;
        }

        pointerOverUi = ROUTER.update(ray, heldButtons(client));
    }

    @SubscribeEvent
    static void onMouseScrolling(InputEvent.MouseScrollingEvent event) {
        Optional<Ray3> ray = currentRay(Minecraft.getInstance());
        if (ROUTER.scroll(ray, event.getScrollDeltaX(), event.getScrollDeltaY())) {
            event.setCanceled(true);
        }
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

    static void shutdown() {
        pointerOverUi = false;
        ROUTER.close();
    }
}
