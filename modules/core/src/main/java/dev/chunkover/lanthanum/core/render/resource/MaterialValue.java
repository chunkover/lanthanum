package dev.chunkover.lanthanum.core.render.resource;

import java.util.List;
import java.util.Objects;

/**
 * Immutable, backend-neutral value supplied to a material parameter.
 *
 * <p>These common value types cover frequent shader inputs. Loader-specific
 * extension APIs remain available for backend-native structures and buffers.</p>
 */
public sealed interface MaterialValue permits MaterialValue.FloatValue,
    MaterialValue.IntegerValue, MaterialValue.BooleanValue, MaterialValue.VectorValue,
    MaterialValue.Matrix4Value {

    record FloatValue(double value) implements MaterialValue {
        public FloatValue {
            if (!Double.isFinite(value)) throw new IllegalArgumentException("Float value must be finite");
        }
    }

    record IntegerValue(long value) implements MaterialValue {}

    record BooleanValue(boolean value) implements MaterialValue {}

    /** A finite vector containing two, three, or four components. */
    record VectorValue(List<Double> components) implements MaterialValue {
        public VectorValue {
            components = List.copyOf(Objects.requireNonNull(components, "components"));
            if (components.size() < 2 || components.size() > 4) {
                throw new IllegalArgumentException("A vector must contain two, three, or four components");
            }
            for (Double component : components) {
                if (component == null || !Double.isFinite(component)) {
                    throw new IllegalArgumentException("Vector components must be finite");
                }
            }
        }
    }

    /** A column-major 4x4 matrix with sixteen finite components. */
    record Matrix4Value(List<Double> components) implements MaterialValue {
        public Matrix4Value {
            components = List.copyOf(Objects.requireNonNull(components, "components"));
            if (components.size() != 16) {
                throw new IllegalArgumentException("A 4x4 matrix must contain sixteen components");
            }
            for (Double component : components) {
                if (component == null || !Double.isFinite(component)) {
                    throw new IllegalArgumentException("Matrix components must be finite");
                }
            }
        }
    }
}
