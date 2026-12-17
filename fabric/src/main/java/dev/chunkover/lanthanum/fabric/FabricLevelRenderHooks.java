package dev.chunkover.lanthanum.fabric;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.chunkover.lanthanum.api.client.render.GpuTextureResource;
import dev.chunkover.lanthanum.LanthanumCommon;
import dev.chunkover.lanthanum.core.math.Quaternion;
import dev.chunkover.lanthanum.core.math.Transform3;
import dev.chunkover.lanthanum.core.math.Vec3;
import dev.chunkover.lanthanum.core.placement.PlacementContext;
import dev.chunkover.lanthanum.core.render.SpatialFrameExtractor;
import dev.chunkover.lanthanum.core.render.SpatialFrameSnapshot;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Owns the Fabric-specific boundary between frame extraction and world rendering.
 *
 * <p>Mutable scene and UI state is read only during extraction. The submit phase
 * consumes the resulting immutable snapshot and does not access ClientLevel,
 * SpatialNode, SurfaceGeometry, or live UI elements.</p>
 */
final class FabricLevelRenderHooks {
    private static final AtomicLong EXTRACTED_FRAME_SEQUENCE = new AtomicLong();
    private static final SpatialFrameExtractor FRAME_EXTRACTOR = new SpatialFrameExtractor();

    private static volatile SpatialFrameSnapshot latestFrame = new SpatialFrameSnapshot(java.util.List.of());
    private static volatile long lastSubmittedFrameSequence;

    private FabricLevelRenderHooks() {
    }

    static void initialize() {
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> GpuTextureResource.shutdownRetiredResources());
        LevelExtractionEvents.END_EXTRACTION.register(FabricLevelRenderHooks::onEndExtraction);
        LevelRenderEvents.COLLECT_SUBMITS.register(FabricLevelRenderHooks::onCollectSubmits);
    }

    private static void onEndExtraction(LevelExtractionContext context) {
        GpuTextureResource.collectRetiredResources();
        var camera = context.camera();
        if (camera == null || !camera.isInitialized()) {
            latestFrame = new SpatialFrameSnapshot(java.util.List.of());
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

    private static void onCollectSubmits(LevelSubmitContext context) {
        lastSubmittedFrameSequence = EXTRACTED_FRAME_SEQUENCE.get();
        PoseStack poseStack = context.poseStack();
        if (poseStack == null) return;
        FabricSpatialRenderer.submit(
            latestFrame,
            poseStack,
            context.submitNodeCollector()
        );
    }

    static long extractedFrameSequence() {
        return EXTRACTED_FRAME_SEQUENCE.get();
    }

    static long lastSubmittedFrameSequence() {
        return lastSubmittedFrameSequence;
    }
}
