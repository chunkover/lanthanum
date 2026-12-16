package dev.chunkover.lanthanum.core.render.resource;

import java.util.Objects;

/** One unresolved or incompatible reference in a render resource snapshot. */
public record RenderResourceValidationIssue(
    RenderResourceId owner,
    String code,
    String message
) {
    public RenderResourceValidationIssue {
        Objects.requireNonNull(owner, "owner");
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(message, "message");
    }
}
