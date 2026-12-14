package dev.chunkover.lanthanum.core.math;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class Transform3Test {
    @Test
    void transformsAndInvertsPoint() {
        Transform3 transform = new Transform3(
            new Vec3(4, -2, 8),
            Quaternion.axisAngle(new Vec3(0, 1, 0), Math.PI / 2),
            new Vec3(2, 2, 2)
        );
        Vec3 original = new Vec3(1, 3, -2);
        Vec3 restored = transform.inverseTransformPoint(transform.transformPoint(original));

        assertEquals(original.x(), restored.x(), 1.0e-9);
        assertEquals(original.y(), restored.y(), 1.0e-9);
        assertEquals(original.z(), restored.z(), 1.0e-9);
    }

    @Test
    void rejectsZeroScale() {
        assertThrows(IllegalArgumentException.class, () ->
            new Transform3(Vec3.ZERO, Quaternion.IDENTITY, new Vec3(1, 0, 1))
        );
    }

    @Test
    void composesParentAndChildTransforms() {
        Transform3 parent = new Transform3(
            new Vec3(10, 0, 0), Quaternion.IDENTITY, new Vec3(2, 2, 2)
        );
        Transform3 child = new Transform3(
            new Vec3(1, 0, 0), Quaternion.IDENTITY, Vec3.ONE
        );

        assertEquals(new Vec3(12, 0, 0), parent.combine(child).translation());
    }
}
