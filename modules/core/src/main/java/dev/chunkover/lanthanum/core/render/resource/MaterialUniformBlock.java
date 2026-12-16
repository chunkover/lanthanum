package dev.chunkover.lanthanum.core.render.resource;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Packed std140-compatible uniform-block data for the built-in material values.
 *
 * <p>Members retain descriptor order. Scalars use four-byte alignment, vec2
 * uses eight-byte alignment, and vec3/vec4/mat4 use sixteen-byte alignment.
 * A vec3 occupies twelve bytes while the following member is independently
 * aligned. The complete block size is rounded up to sixteen bytes.</p>
 *
 * <p>This packs only the common scalar/vector/matrix value model. Custom
 * MaterialValue implementations and richer shader interfaces must use the
 * native extension path rather than being silently coerced.</p>
 */
public final class MaterialUniformBlock {
    private final byte[] bytes;
    private final Map<String, Integer> offsets;

    private MaterialUniformBlock(byte[] bytes, Map<String, Integer> offsets) {
        this.bytes = bytes.clone();
        this.offsets = Collections.unmodifiableMap(new LinkedHashMap<>(offsets));
    }

    public static MaterialUniformBlock pack(MaterialDescriptor material) {
        Objects.requireNonNull(material, "material");
        if (material.parameters().isEmpty()) {
            throw new IllegalArgumentException("Material has no parameters to pack");
        }

        int cursor = 0;
        Map<String, Integer> offsets = new LinkedHashMap<>();
        for (MaterialDescriptor.Parameter parameter : material.parameters()) {
            Shape shape = shape(parameter.value());
            cursor = align(cursor, shape.alignment());
            offsets.put(parameter.name(), cursor);
            cursor = Math.addExact(cursor, shape.size());
        }
        int totalSize = align(cursor, 16);
        ByteBuffer output = ByteBuffer.allocate(totalSize).order(ByteOrder.nativeOrder());
        for (MaterialDescriptor.Parameter parameter : material.parameters()) {
            output.position(offsets.get(parameter.name()));
            write(output, parameter.value());
        }
        return new MaterialUniformBlock(output.array(), offsets);
    }

    /** Returns an independent read-only view of the packed bytes. */
    public ByteBuffer data() {
        return ByteBuffer.wrap(bytes).asReadOnlyBuffer().order(ByteOrder.nativeOrder());
    }

    public int sizeBytes() {
        return bytes.length;
    }

    /** Byte offset of a named member in this block. */
    public int offsetOf(String name) {
        Integer offset = offsets.get(Objects.requireNonNull(name, "name"));
        if (offset == null) throw new IllegalArgumentException("Unknown material parameter: " + name);
        return offset;
    }

    public Map<String, Integer> offsets() {
        return offsets;
    }

    private static Shape shape(MaterialValue value) {
        Objects.requireNonNull(value, "value");
        if (value instanceof MaterialValue.FloatValue) return new Shape(4, 4);
        if (value instanceof MaterialValue.IntegerValue) return new Shape(4, 4);
        if (value instanceof MaterialValue.BooleanValue) return new Shape(4, 4);
        if (value instanceof MaterialValue.VectorValue vector) {
            return switch (vector.components().size()) {
                case 2 -> new Shape(8, 8);
                case 3 -> new Shape(16, 12);
                case 4 -> new Shape(16, 16);
                default -> throw new IllegalArgumentException("Unsupported vector width");
            };
        }
        if (value instanceof MaterialValue.Matrix4Value) return new Shape(16, 64);
        throw new IllegalArgumentException(
            "Unsupported MaterialValue implementation for std140 packing: " + value.getClass().getName()
        );
    }

    private static void write(ByteBuffer output, MaterialValue value) {
        if (value instanceof MaterialValue.FloatValue scalar) {
            float converted = (float) scalar.value();
            if (!Float.isFinite(converted)) throw new IllegalArgumentException("Float value exceeds 32-bit range");
            output.putFloat(converted);
        } else if (value instanceof MaterialValue.IntegerValue integer) {
            output.putInt(Math.toIntExact(integer.value()));
        } else if (value instanceof MaterialValue.BooleanValue bool) {
            output.putInt(bool.value() ? 1 : 0);
        } else if (value instanceof MaterialValue.VectorValue vector) {
            for (double component : vector.components()) putFiniteFloat(output, component);
        } else if (value instanceof MaterialValue.Matrix4Value matrix) {
            for (double component : matrix.components()) putFiniteFloat(output, component);
        } else {
            throw new IllegalArgumentException(
                "Unsupported MaterialValue implementation for std140 packing: " + value.getClass().getName()
            );
        }
    }

    private static void putFiniteFloat(ByteBuffer output, double value) {
        float converted = (float) value;
        if (!Float.isFinite(converted)) throw new IllegalArgumentException("Value exceeds 32-bit float range");
        output.putFloat(converted);
    }

    private static int align(int value, int alignment) {
        return Math.addExact(value, alignment - 1) & -alignment;
    }

    private record Shape(int alignment, int size) {}
}
