package dev.chunkover.lanthanum.core.math;

/** Ray with a normalized direction and a non-negative parameter domain. */
public record Ray3(Vec3 origin, Vec3 direction) {
    public Ray3 {
        if (origin == null || direction == null) {
            throw new IllegalArgumentException("Ray values must not be null");
        }
        direction = direction.normalized();
    }

    public Vec3 pointAt(double distance) {
        if (!Double.isFinite(distance)) {
            throw new IllegalArgumentException("Distance must be finite");
        }
        return origin.add(direction.multiply(distance));
    }

    public Ray3 inverseTransformedBy(Transform3 transform) {
        Vec3 localOrigin = transform.inverseTransformPoint(origin);
        Vec3 localDirection = transform.inverseTransformDirection(direction);
        return new Ray3(localOrigin, localDirection);
    }
}
