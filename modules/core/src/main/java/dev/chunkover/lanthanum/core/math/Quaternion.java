package dev.chunkover.lanthanum.core.math;

/** Immutable normalized quaternion used for 3D rotation. */
public record Quaternion(double x, double y, double z, double w) {
    public static final Quaternion IDENTITY = new Quaternion(0.0, 0.0, 0.0, 1.0);

    public Quaternion {
        if (!Double.isFinite(x) || !Double.isFinite(y)
            || !Double.isFinite(z) || !Double.isFinite(w)) {
            throw new IllegalArgumentException("Quaternion components must be finite");
        }
        double length = Math.sqrt(x * x + y * y + z * z + w * w);
        if (length <= 1.0e-12) {
            throw new IllegalArgumentException("Quaternion must not be zero-length");
        }
        x /= length;
        y /= length;
        z /= length;
        w /= length;
    }

    public static Quaternion axisAngle(Vec3 axis, double radians) {
        if (!Double.isFinite(radians)) {
            throw new IllegalArgumentException("Angle must be finite");
        }
        Vec3 normalizedAxis = axis.normalized();
        double half = radians * 0.5;
        double sine = Math.sin(half);
        return new Quaternion(
            normalizedAxis.x() * sine,
            normalizedAxis.y() * sine,
            normalizedAxis.z() * sine,
            Math.cos(half)
        );
    }

    /** Returns this rotation followed by the supplied rotation in local composition order. */
    public Quaternion multiply(Quaternion other) {
        return new Quaternion(
            w * other.x + x * other.w + y * other.z - z * other.y,
            w * other.y - x * other.z + y * other.w + z * other.x,
            w * other.z + x * other.y - y * other.x + z * other.w,
            w * other.w - x * other.x - y * other.y - z * other.z
        );
    }

    public Quaternion conjugate() {
        return new Quaternion(-x, -y, -z, w);
    }

    public Vec3 rotate(Vec3 vector) {
        Vec3 q = new Vec3(x, y, z);
        Vec3 t = q.cross(vector).multiply(2.0);
        return vector.add(t.multiply(w)).add(q.cross(t));
    }
}
