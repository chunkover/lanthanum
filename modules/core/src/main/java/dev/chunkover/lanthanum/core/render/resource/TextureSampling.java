package dev.chunkover.lanthanum.core.render.resource;

import java.util.Objects;

/** Sampling policy for a texture; platform adapters map it to native sampler state. */
public record TextureSampling(
    Filter minification,
    Filter magnification,
    AddressMode addressU,
    AddressMode addressV
) {
    public static final TextureSampling LINEAR_CLAMP = new TextureSampling(
        Filter.LINEAR, Filter.LINEAR, AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE
    );

    public TextureSampling {
        Objects.requireNonNull(minification, "minification");
        Objects.requireNonNull(magnification, "magnification");
        Objects.requireNonNull(addressU, "addressU");
        Objects.requireNonNull(addressV, "addressV");
    }

    public enum Filter {
        NEAREST,
        LINEAR
    }

    public enum AddressMode {
        CLAMP_TO_EDGE,
        REPEAT,
        MIRRORED_REPEAT
    }
}
