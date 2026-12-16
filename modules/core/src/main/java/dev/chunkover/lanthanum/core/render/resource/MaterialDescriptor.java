package dev.chunkover.lanthanum.core.render.resource;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Immutable material declaration referencing a pipeline and named resources
 * and values. It contains no native GPU objects and performs no allocation.
 */
public record MaterialDescriptor(
    RenderResourceId id,
    RenderResourceId pipeline,
    List<TextureBinding> textures,
    List<Parameter> parameters
) implements RenderResourceDescriptor {
    public MaterialDescriptor {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(pipeline, "pipeline");
        textures = List.copyOf(Objects.requireNonNull(textures, "textures"));
        parameters = List.copyOf(Objects.requireNonNull(parameters, "parameters"));

        Set<String> textureSlots = new HashSet<>();
        for (TextureBinding binding : textures) {
            Objects.requireNonNull(binding, "texture binding");
            if (!textureSlots.add(binding.slot())) {
                throw new IllegalArgumentException("Duplicate material texture slot: " + binding.slot());
            }
        }

        Set<String> parameterNames = new HashSet<>();
        for (Parameter parameter : parameters) {
            Objects.requireNonNull(parameter, "parameter");
            if (!parameterNames.add(parameter.name())) {
                throw new IllegalArgumentException("Duplicate material parameter: " + parameter.name());
            }
        }
    }

    /** Maps a shader sampler name to a declared texture resource. */
    public record TextureBinding(String slot, RenderResourceId texture) {
        public TextureBinding {
            validateName(slot, "texture slot");
            Objects.requireNonNull(texture, "texture");
        }
    }

    /** Supplies a typed value to a named shader parameter. */
    public record Parameter(String name, MaterialValue value) {
        public Parameter {
            validateName(name, "parameter name");
            Objects.requireNonNull(value, "value");
        }
    }

    private static void validateName(String value, String label) {
        Objects.requireNonNull(value, label);
        if (!value.matches("[A-Za-z_][A-Za-z0-9_]*")) {
            throw new IllegalArgumentException("Invalid " + label + ": " + value);
        }
    }
}
