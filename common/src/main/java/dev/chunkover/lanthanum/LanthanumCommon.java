package dev.chunkover.lanthanum;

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
}
