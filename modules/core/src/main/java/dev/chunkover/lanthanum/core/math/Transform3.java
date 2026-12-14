package dev.chunkover.lanthanum.core.math;

/**
 * Translation, rotation, and positive component scale.
 *
 * Composition uses TRS values and therefore cannot represent shear produced by
 * arbitrary combinations of rotated non-uniform scales.
 */
public record Transform3(Vec3 translation, Quaternion rotation, Vec3 scale) {
    public static final Transform3 IDENTITY =
        new Transform3(Vec3.ZERO, Quaternion.IDENTITY, Vec3.ONE);

    public Transform3 {
        if (translation == null || rotation == null || scale == null) {
            throw new IllegalArgumentException("Transform values must not be null");
        }
        if (scale.x() <= 0.0 || scale.y() <= 0.0 || scale.z() <= 0.0) {
            throw new IllegalArgumentException("Scale components must be greater than zero");
        }
    }

    public Vec3 transformPoint(Vec3 point) {
        return translation.add(rotation.rotate(point.multiply(scale)));
    }

    public Vec3 inverseTransformPoint(Vec3 point) {
        return rotation.conjugate().rotate(point.subtract(translation)).divide(scale);
    }

    public Vec3 transformDirection(Vec3 direction) {
        return rotation.rotate(direction.multiply(scale));
    }

    public Vec3 inverseTransformDirection(Vec3 direction) {
        return rotation.conjugate().rotate(direction).divide(scale);
    }

    /** Combines a parent world transform with a child local transform. */
    public Transform3 combine(Transform3 child) {
        return new Transform3(
            transformPoint(child.translation),
            rotation.multiply(child.rotation),
            scale.multiply(child.scale)
        );
    }
}
