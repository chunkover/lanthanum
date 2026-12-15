package dev.chunkover.lanthanum;

import dev.chunkover.lanthanum.core.runtime.SpatialRuntime;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Shared mod bootstrap. Loader entrypoints call this exactly once.
 *
 * Minecraft-facing code belongs in this module or a platform adapter;
 * the reusable scene/UI model remains in lanthanum-core.
 */
public final class LanthanumCommon {
    public static final String MOD_ID = "lanthanum";

    private static final AtomicBoolean INITIALIZED = new AtomicBoolean();

    private LanthanumCommon() {}

    public static void initialize() {
        if (!INITIALIZED.compareAndSet(false, true)) return;
        System.getLogger(MOD_ID).log(
            System.Logger.Level.INFO,
            "Lanthanum common runtime initialized."
        );
    }

    /**
     * Returns the process-wide client spatial runtime used by loader render adapters.
     *
     * <p>Call this from the client thread. Mods can create and update their
     * spatial instances through this runtime; platform renderers consume only
     * immutable frame snapshots extracted from it.</p>
     */
    public static SpatialRuntime clientRuntime() {
        return ClientRuntimeHolder.RUNTIME;
    }

    private static final class ClientRuntimeHolder {
        private static final SpatialRuntime RUNTIME = new SpatialRuntime();
    }
}
