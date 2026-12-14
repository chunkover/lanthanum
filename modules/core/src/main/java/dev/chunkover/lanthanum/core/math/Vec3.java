package dev.chunkover.lanthanum.core.math;

/** Immutable three-dimensional vector. */
public record Vec3(double x, double y, double z) {
    public static final Vec3 ZERO = new Vec3(0.0, 0.0, 0.0);
    public static final Vec3 ONE = new Vec3(1.0, 1.0, 1.0);

    public Vec3 {
        requireFinite(x, "x");
        requireFinite(y, "y");
        requireFinite(z, "z");
    }

    public Vec3 add(Vec3 other) {
        return new Vec3(x + other.x, y + other.y, z + other.z);
    }

    public Vec3 subtract(Vec3 other) {
        return new Vec3(x - other.x, y - other.y, z - other.z);
    }

    public Vec3 multiply(double scalar) {
        requireFinite(scalar, "scalar");
        return new Vec3(x * scalar, y * scalar, z * scalar);
    }

    public Vec3 multiply(Vec3 other) {
        return new Vec3(x * other.x, y * other.y, z * other.z);
    }

    public Vec3 divide(Vec3 other) {
        if (other.x == 0.0 || other.y == 0.0 || other.z == 0.0) {
            throw new IllegalArgumentException("Cannot divide by a zero vector component");
        }
        return new Vec3(x / other.x, y / other.y, z / other.z);
    }

    public double dot(Vec3 other) {
        return x * other.x + y * other.y + z * other.z;
    }

    public Vec3 cross(Vec3 other) {
        return new Vec3(
            y * other.z - z * other.y,
            z * other.x - x * other.z,
            x * other.y - y * other.x
        );
    }

    public double lengthSquared() {
        return dot(this);
    }

    public double length() {
        return Math.sqrt(lengthSquared());
    }

    public Vec3 normalized() {
        double length = length();
        if (length <= 1.0e-12) {
            throw new IllegalStateException("Cannot normalize a zero-length vector");
        }
        return multiply(1.0 / length);
    }

    public double distanceTo(Vec3 other) {
        return subtract(other).length();
    }

    private static void requireFinite(double value, String name) {
        if (!Double.isFinite(value)) {
            throw new IllegalArgumentException(name + " must be finite");
        }
    }
}
