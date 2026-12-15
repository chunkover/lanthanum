package dev.chunkover.lanthanum.fabric;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Owns the Fabric-specific boundary between frame extraction and world rendering.
 *
 * <p>The callbacks intentionally do not issue graphics commands yet. The first
 * renderer implementation will consume immutable Lanthanum frame snapshots
 * from the submit phase; keeping the two lifecycle hooks isolated here avoids
 * leaking Fabric event types into the shared core.</p>
 */
final class FabricLevelRenderHooks {
    private static final AtomicLong EXTRACTED_FRAME_SEQUENCE = new AtomicLong();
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
    }

    static long extractedFrameSequence() {
        return EXTRACTED_FRAME_SEQUENCE.get();
    }

    static long lastSubmittedFrameSequence() {
        return lastSubmittedFrameSequence;
    }
}
