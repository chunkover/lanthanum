# Core Model and Scene Graph

## Coordinate conventions

The core uses a right-handed Cartesian coordinate system:

- +X: local right;
- +Y: local up;
- +Z: local forward, toward the viewer for a default front-facing flat panel;
- distances are expressed in abstract world units; Minecraft adapters define the conversion to blocks/meters;
- angles are represented in radians.

A default flat panel lies on local Z = 0 and faces local +Z. Its front-side ray travels toward local -Z. Custom surface geometries own their own front/back-face policy.

## Math primitives

The initial core exposes immutable values:

- `Vec3`: 3D vector operations;
- `Quaternion`: rotation without Euler-angle storage;
- `Transform3`: translation, rotation, and positive component scale;
- `Ray3`: origin and normalized direction;
- `Bounds2`: local rectangular UI bounds;
- `RayHit`: world/local hit points, world distance, and normalized surface UV.

All public values validate finite inputs. A zero-length ray direction and zero scale are invalid. Negative scale may be supported as a mirror transform only after its winding and hit-test semantics are explicitly tested; the initial API rejects it.

## Transform composition

Each node has a local transform relative to its parent. World transform is composed from root to leaf. Transform composition preserves the documented order: parent world transform combined with child local transform. Because non-uniform scale combined with rotated descendants can introduce shear, the initial implementation uses translation + quaternion rotation + component scale and documents the approximation/limitations. If exact affine composition becomes necessary, introduce a matrix-backed transform as a compatible extension.

## Scene graph

A `SpatialScene` owns a root `SpatialNode`. Nodes form a tree and have:

- stable runtime identity;
- optional parent and ordered children;
- local transform;
- visibility and interaction-enabled flags;
- optional `SurfaceGeometry`;
- optional flat `surfaceBounds` convenience value;
- optional retained UI root associated with the surface.

A node may have one parent at a time. Adding an ancestor as a child is forbidden. Reparenting detaches from the old parent. Disposing a node detaches it and makes future mutations fail clearly. A node may reference a retained `UiElement` root with `setUiRoot`; this is a non-owning association, so the caller must close the UI tree separately.

## Surface geometry

`SurfaceGeometry` is the local-space ray-intersection extension point. It receives a normalized local ray and returns an optional `SurfaceIntersection` containing:

- the local-space hit point;
- normalized `u` and `v` coordinates in [0, 1].

The returned UV coordinates must match the visual surface parameterization. The core's `SpatialUiRouter` maps them to logical UI coordinates, with `v=1` at the top of the UI and `v=0` at the bottom.

`FlatSurfaceGeometry` is the built-in rectangle on local Z = 0. Calling `SpatialNode.setSurfaceBounds` installs this geometry automatically and preserves the convenient bounds accessor. Custom curved or mesh-backed surfaces use `setSurfaceGeometry` instead. A custom geometry may optionally implement `pointAt(u, v)` to return a local-space point for normalized UV samples so a renderer can sample its surface to build a mesh; the default returns empty when no mesh mapping is exposed.

## Hit testing

For each interactive node with a surface geometry:

1. transform the world ray into node-local coordinates;
2. ask the surface geometry for an intersection;
3. convert the local hit point back into world space;
4. compute world distance from the ray origin;
5. compare against descendant/other hits and return the nearest valid surface.

The geometry implementation controls front-face policy and UV mapping. The core verifies that a returned local hit point lies on the supplied forward ray. A custom surface must keep its intersection UVs consistent with its visual parameterization; otherwise rendered and interactive positions will diverge.

## Threading

Core values are immutable and safe to pass between threads. Scene graph mutation is not implicitly thread-safe. The owning runtime establishes a single mutation thread and may publish immutable snapshots for rendering and asynchronous consumers.

## Implemented boundary

The platform-independent core now includes vector/quaternion/transform math, generic surface-intersection dispatch, flat rectangular surfaces, normalized UV mapping, scene ownership, hierarchical transforms, retained UI layout/events/focus/pointer routing, and backend-neutral UI draw-command extraction. It still does not create Minecraft camera rays, issue GPU calls, or load Minecraft resources.
