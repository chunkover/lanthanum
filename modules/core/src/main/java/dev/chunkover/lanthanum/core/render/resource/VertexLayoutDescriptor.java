package dev.chunkover.lanthanum.core.render.resource;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Backend-neutral description of one or more interleaved vertex-buffer layouts.
 *
 * <p>Attribute locations are global to the pipeline. Each binding declares a
 * stride and attributes expressed as byte offsets within that stride. This is
 * descriptive metadata only; the loader remains free to expose native vertex
 * formats and input mechanisms beyond this portable subset.</p>
 */
public record VertexLayoutDescriptor(
    RenderResourceId id,
    List<Binding> bindings
) implements RenderResourceDescriptor {
    public VertexLayoutDescriptor {
        Objects.requireNonNull(id, "id");
        bindings = List.copyOf(Objects.requireNonNull(bindings, "bindings"));
        if (bindings.isEmpty()) throw new IllegalArgumentException("A vertex layout needs at least one binding");

        Set<Integer> bindingIndices = new HashSet<>();
        Set<Integer> locations = new HashSet<>();
        for (Binding binding : bindings) {
            Objects.requireNonNull(binding, "binding");
            if (!bindingIndices.add(binding.index())) {
                throw new IllegalArgumentException("Duplicate vertex binding index: " + binding.index());
            }
            for (Attribute attribute : binding.attributes()) {
                if (!locations.add(attribute.location())) {
                    throw new IllegalArgumentException("Duplicate vertex attribute location: " + attribute.location());
                }
                if ((attribute.offsetBytes() % attribute.format().alignment()) != 0) {
                    throw new IllegalArgumentException(
                        "Vertex attribute offset is not aligned: " + attribute.name()
                    );
                }
                if ((long) attribute.offsetBytes() + attribute.format().byteSize() > binding.strideBytes()) {
                    throw new IllegalArgumentException(
                        "Vertex attribute exceeds binding stride: " + attribute.name()
                    );
                }
            }
        }
    }

    public record Binding(int index, int strideBytes, List<Attribute> attributes) {
        public Binding {
            if (index < 0) throw new IllegalArgumentException("Binding index must not be negative");
            if (strideBytes <= 0) throw new IllegalArgumentException("Binding stride must be positive");
            attributes = List.copyOf(Objects.requireNonNull(attributes, "attributes"));
            if (attributes.isEmpty()) throw new IllegalArgumentException("A vertex binding needs attributes");
            for (Attribute attribute : attributes) Objects.requireNonNull(attribute, "attribute");
        }
    }

    public record Attribute(String name, int location, int offsetBytes, VertexAttributeFormat format) {
        public Attribute {
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(format, "format");
            if (!name.matches("[A-Za-z_][A-Za-z0-9_]*")) {
                throw new IllegalArgumentException("Invalid vertex attribute name: " + name);
            }
            if (location < 0) throw new IllegalArgumentException("Attribute location must not be negative");
            if (offsetBytes < 0) throw new IllegalArgumentException("Attribute offset must not be negative");
        }
    }
}
