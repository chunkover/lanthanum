# Core Model and Scene Graph

## Coordinate conventions

The core uses a right-handed Cartesian coordinate system:

- +X: local right;
- +Y: local up;
- +Z: local forward, toward the viewer for a default front-facing panel;
- distances are expressed in abstract world units; Minecraft adapters define the conversion to blocks/meters;
- angles are represented in radians.

A panel's default interaction plane is local Z = 0. Its front face is the side toward local +Z. Back-face interaction is disabled unless a component explicitly opts in.

## Math primitives

The initial core exposes immutable values:

- Vec3: 3D vector operations;
- Quaternion: rotation without Euler-angle storage;
- Transform3: translation, rotation, and non-zero scale;
- Ray3: origin and normalized direction;
- Bounds2: local rectangular UI bounds;
- RayHit: distance, point, and local coordinates.

All public values validate finite inputs. A zero-length ray direction and zero scale are invalid. Negative scale may be supported as a mirror transform only after its winding and hit-test semantics are explicitly tested; the initial API should reject it unless implemented deliberately.

## Transform composition

Each node has a local transform relative to its parent. World transform is composed from root to leaf. Transform composition must preserve the documented order: parent world transform multiplied by child local transform. Because non-uniform scale combined with rotated descendants can introduce shear, the initial implementation uses translation + quaternion rotation + component scale and documents the approximation/limitations. If exact affine composition becomes necessary, introduce a matrix-backed transform as a compatible extension.

## Scene graph

A SpatialScene owns one or more root SpatialNode objects. Nodes form a tree and have:

- stable identity within the scene;
- optional parent;
- ordered children;
- local transform;
- visibility and interaction-enabled flags;
- optional local bounds;
- optional custom metadata owned by higher layers.

A node may have one parent at a time. Adding an ancestor as a child is forbidden. Reparenting must detach from the old parent atomically. Disposing a node detaches it and makes future mutations fail clearly.

## Hit testing

For surface nodes:

1. transform the world ray into node-local coordinates;
2. intersect it with local plane Z = 0;
3. reject intersections behind the ray origin;
4. apply front-face policy;
5. test the local point against the node's bounds;
6. transform the hit point back to world space and compute world distance.

Nested child nodes are tested in scene order, with an explicit policy for overlapping nodes. The first core milestone returns the nearest valid hit; later UI routing can refine priority, capture, and modal behavior.

## Threading

Core values are immutable and safe to pass between threads. Scene graph mutation is not implicitly thread-safe. The owning runtime establishes a single mutation thread and may publish immutable snapshots for rendering and asynchronous consumers.

## Implemented boundary

The first implementation includes vector math, quaternion rotation, transform conversion, ray-plane intersection, rectangular bounds, scene ownership, hierarchical transforms, and surface hit testing. It intentionally does not yet implement arbitrary mesh intersection, layout, rendering, or Minecraft world conversion.
