package dev.chunkover.lanthanum.neoforge;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.chunkover.lanthanum.api.client.render.GpuTextureResource;
import dev.chunkover.lanthanum.LanthanumCommon;
import dev.chunkover.lanthanum.core.math.Quaternion;
import dev.chunkover.lanthanum.core.math.Transform3;
import dev.chunkover.lanthanum.core.math.Vec3;
import dev.chunkover.lanthanum.core.placement.PlacementContext;
import dev.chunkover.lanthanum.core.render.SpatialFrameExtractor;
import dev.chunkover.lanthanum.core.render.SpatialFrameSnapshot;
import net.minecraft.client.Camera;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.lifecycle.ClientStoppingEvent;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Owns NeoForge's client boundary between render-state extraction and geometry submission.
 *
 * <p>Only immutable frame snapshots cross the phase boundary. Live world and UI
 * objects are read during extraction and are not retained by the submit callback.</p>
 */
@EventBusSubscriber(modid = LanthanumCommon.MOD_ID, value = Dist.CLIENT)
final class NeoForgeLevelRenderHooks {
    private static final AtomicLong EXTRACTED_FRAME_SEQUENCE = new AtomicLong();
    private static final SpatialFrameExtractor FRAME_EXTRACTOR = new SpatialFrameExtractor();

    private static volatile SpatialFrameSnapshot latestFrame =
        new SpatialFrameSnapshot(List.of());
    private static volatile long lastSubmittedFrameSequence;

    private NeoForgeLevelRenderHooks() {
    }

    @SubscribeEvent
    static void onClientStopping(ClientStoppingEvent event) {
        NeoForgeSpatialInput.shutdown();
        GpuTextureResource.shutdownRetiredResources();
    }

    @SubscribeEvent
    static void onExtractLevelRenderState(ExtractLevelRenderStateEvent event) {
        GpuTextureResource.collectRetiredResources();
        Camera camera = event.getCamera();
        if (camera == null || !camera.isInitialized()) {
            latestFrame = new SpatialFrameSnapshot(List.of());
            EXTRACTED_FRAME_SEQUENCE.incrementAndGet();
            return;
        }

        var position = camera.position();
        var rotation = camera.rotation();
        Transform3 cameraTransform = new Transform3(
            new Vec3(position.x, position.y, position.z),
            new Quaternion(rotation.x, rotation.y, rotation.z, rotation.w),
            Vec3.ONE
        );

        var runtime = LanthanumCommon.clientRuntime();
        runtime.update(PlacementContext.camera(cameraTransform));
        latestFrame = FRAME_EXTRACTOR.extract(runtime);
        EXTRACTED_FRAME_SEQUENCE.incrementAndGet();
    }

    @SubscribeEvent
    static void onSubmitCustomGeometry(SubmitCustomGeometryEvent event) {
        lastSubmittedFrameSequence = EXTRACTED_FRAME_SEQUENCE.get();
        PoseStack poseStack = event.getPoseStack();
        if (poseStack == null) return;

        NeoForgeSpatialRenderer.submit(
            latestFrame,
            poseStack,
            event.getSubmitNodeCollector()
        );
    }

    static long extractedFrameSequence() {
        return EXTRACTED_FRAME_SEQUENCE.get();
    }

    static long lastSubmittedFrameSequence() {
        return lastSubmittedFrameSequence;
    }
}
