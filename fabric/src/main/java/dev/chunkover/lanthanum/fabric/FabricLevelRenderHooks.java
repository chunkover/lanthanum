package dev.chunkover.lanthanum.fabric;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.renderer.rendertype.RenderTypes;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Owns the Fabric-specific boundary between frame extraction and world rendering.
 *
 * <p>The diagnostic panel is deliberately camera-relative and uses Minecraft's
 * deferred custom-geometry submission path. It proves that the loader adapter
 * can submit geometry without performing immediate GPU work in the callback.
 * It is not yet connected to Lanthanum's scene or UI snapshots.</p>
 */
final class FabricLevelRenderHooks {
    private static final AtomicLong EXTRACTED_FRAME_SEQUENCE = new AtomicLong();

    private static final float PANEL_DISTANCE = 2.0F;
    private static final float PANEL_HALF_WIDTH = 0.65F;
    private static final float PANEL_HALF_HEIGHT = 0.38F;

    private static volatile long lastSubmittedFrameSequence;

    private FabricLevelRenderHooks() {
    }

    static void initialize() {
        LevelExtractionEvents.END_EXTRACTION.register(FabricLevelRenderHooks::onEndExtraction);
        LevelRenderEvents.COLLECT_SUBMITS.register(FabricLevelRenderHooks::onCollectSubmits);
    }

    private static void onEndExtraction(LevelExtractionContext context) {
        EXTRACTED_FRAME_SEQUENCE.incrementAndGet();
    }

    private static void onCollectSubmits(LevelSubmitContext context) {
        lastSubmittedFrameSequence = EXTRACTED_FRAME_SEQUENCE.get();
        submitDiagnosticPanel(context);
    }

    private static void submitDiagnosticPanel(LevelSubmitContext context) {
        PoseStack poseStack = context.poseStack();
        if (poseStack == null) {
            return;
        }

        poseStack.pushPose();
        try {
            // The level submit pose is camera-oriented. A negative local Z offset
            // places this temporary diagnostic quad directly in front of the view.
            poseStack.translate(0.0D, 0.0D, -PANEL_DISTANCE);
            context.submitNodeCollector().submitCustomGeometry(
                    poseStack,
                    RenderTypes.debugQuads(),
                    FabricLevelRenderHooks::emitDiagnosticPanel
            );
        } finally {
            poseStack.popPose();
        }
    }

    private static void emitDiagnosticPanel(PoseStack.Pose pose, VertexConsumer vertices) {
        vertices.addVertex(pose, -PANEL_HALF_WIDTH, -PANEL_HALF_HEIGHT, 0.0F)
                .setColor(0.12F, 0.72F, 0.92F, 1.0F);
        vertices.addVertex(pose, PANEL_HALF_WIDTH, -PANEL_HALF_HEIGHT, 0.0F)
                .setColor(0.12F, 0.72F, 0.92F, 1.0F);
        vertices.addVertex(pose, PANEL_HALF_WIDTH, PANEL_HALF_HEIGHT, 0.0F)
                .setColor(0.12F, 0.72F, 0.92F, 1.0F);
        vertices.addVertex(pose, -PANEL_HALF_WIDTH, PANEL_HALF_HEIGHT, 0.0F)
                .setColor(0.12F, 0.72F, 0.92F, 1.0F);
    }

    static long extractedFrameSequence() {
        return EXTRACTED_FRAME_SEQUENCE.get();
    }

    static long lastSubmittedFrameSequence() {
        return lastSubmittedFrameSequence;
    }
}
