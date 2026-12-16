package dev.chunkover.lanthanum.core.render.resource;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Backend-neutral declaration of a shader stage and its source resource.
 *
 * <p>The source ID is resolved by the active loader/backend. The source may
 * use that backend's supported shader language and preprocessing rules;
 * Lanthanum does not assume that every Minecraft backend accepts identical
 * shader source formats.</p>
 */
public record ShaderDescriptor(
    RenderResourceId id,
    RenderResourceId source,
    Stage stage,
    String entryPoint,
    Map<String, String> defines
) implements RenderResourceDescriptor {
    public ShaderDescriptor {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(stage, "stage");
        Objects.requireNonNull(entryPoint, "entryPoint");
        if (!entryPoint.matches("[A-Za-z_][A-Za-z0-9_]*")) {
            throw new IllegalArgumentException("Invalid shader entry point: " + entryPoint);
        }
        TreeMap<String, String> copy = new TreeMap<>();
        for (var entry : Objects.requireNonNull(defines, "defines").entrySet()) {
            String name = Objects.requireNonNull(entry.getKey(), "define name");
            String value = Objects.requireNonNull(entry.getValue(), "define value");
            if (!name.matches("[A-Za-z_][A-Za-z0-9_]*")) {
                throw new IllegalArgumentException("Invalid shader define name: " + name);
            }
            copy.put(name, value);
        }
        defines = Collections.unmodifiableMap(new LinkedHashMap<>(copy));
    }

    public enum Stage {
        VERTEX,
        FRAGMENT,
        GEOMETRY,
        TESS_CONTROL,
        TESS_EVALUATION,
        COMPUTE
    }
}
