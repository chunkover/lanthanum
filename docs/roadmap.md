# Roadmap

This roadmap is ordered by dependency and risk. It is not a promise of release dates.

## Phase 0 — Foundation

- [x] Define project vision, goals, non-goals, and architectural boundaries.
- [x] Document surface and native spatial rendering paths.
- [x] Document input, lifecycle, networking, compatibility, and testing.
- [x] Establish a pure Java core module.
- [x] Implement vector, quaternion, transform, ray, and bounds primitives.
- [x] Implement scene ownership, hierarchical transforms, and flat-surface hit testing.
- [x] Add deterministic unit tests for core geometry and scene behavior.
- [x] Obtain a green reproducible CI run for all modules and the complete core test suite.

## Phase 1 — Core correctness

- [x] Implement initial vector/quaternion/transform operations.
- [x] Implement scene ownership and hierarchical transform behavior.
- [x] Implement flat-surface ray hit testing and nearest-hit selection.
- [x] Cover invalid inputs, visibility, and disposal in tests.
- [ ] Expand tests for nested rotated/non-uniformly scaled transforms and reparenting.
- [ ] Review transform composition semantics before stabilizing public packages.

## Phase 2 — UI framework prototype (in progress)

- [x] Retained UI element tree and lifecycle.
- [x] Parent/child ownership and cycle prevention.
- [x] Preferred sizes and deterministic horizontal/vertical stack layout.
- [x] Recursive parent-before-child layout traversal.
- [x] Typed event envelope and capture/target/bubble dispatcher.
- [x] Event propagation controls and listener subscription handles.
- [x] Immutable pointer payload and logical button records.
- [x] Focus manager, traversal, and keyboard-event dispatch.
- [x] Hover, pointer down/up, click synthesis, scroll, cancellation, and independent pointer IDs.
- [x] Pointer capture for active presses, with move/up routing and cancellation notifications.
- [x] Drag start/move/end synthesis with configurable threshold and click suppression.
- [ ] Automatic scene/window lifecycle cancellation integration.
- [x] 2D retained-tree hit testing with nested coordinates and sibling z-order.
- [x] 2D pointer routing from logical surface coordinates into the UI tree.
- [x] World-space ray-to-surface mapping and nearest-surface routing in the platform-independent core.
- [x] Pluggable surface geometry contract with flat geometry and normalized UV hit results.
- [x] Placement strategies and a runtime owner for scene instances.
- [x] Initial panel, text, image, and button components with backend-neutral visuals.
- [x] Immutable render command extraction and custom visual extension point.
- [x] Backend-neutral custom indexed triangle mesh command as one optional geometry path.
- [ ] General custom render-command contract with loader-specific renderer registration for arbitrary rendering operations.
- [x] Backend-neutral texture identity, format, dimensions, mipmap intent, and sampler descriptors.
- [x] Thread-safe resource descriptor catalog with duplicate-safe registration, stable snapshots, and closeable registrations.
- [x] Typed image resource references and normalized texture subregion extraction.
- [x] Loader-local texture lookup through Minecraft's `TextureManager`, reusing its reload and GPU-retirement lifecycle.
- [x] Lanthanum-owned texture allocation, retained upload replay, synchronization boundaries, and fence-backed retirement lifecycle.
- [ ] Built-in `ImageCommand` sampling renderer.
- [ ] Render-target resource lifecycle.
- [x] Custom shader/material and pipeline resource declarations, realization stores, and native pipeline construction.
- [ ] Clipping, depth, stencil, blend, and compositing controls.
- [ ] Native 3D/custom render-pass submission for spatial content.
- [x] Custom UI vertex UV and optional per-vertex RGBA attributes.
- [x] Fabric submission of custom mesh per-vertex colors.
- [x] Polyline-to-mesh tessellation helper with bounded miter joins.
- [x] Initial Fabric submission of custom UI triangle meshes mapped through surface UVs.
- [x] Immutable spatial surface frame snapshots with configurable UV tessellation.
- [x] Associate retained UI roots with spatial surfaces and capture immutable UI render commands.
- [ ] Deterministic UI testkit and full UI frame snapshot integration.

## Phase 3 — Minecraft vertical slice

- [x] Select Minecraft Java 26.4 and pin the Java 25 game toolchain.
- [x] Add Architectury common, Fabric, and NeoForge Gradle modules and loader entrypoints.
- [ ] Validate Fabric and NeoForge renderer hooks independently.
- [x] Connect immutable spatial surface snapshots to the Fabric submit adapter.
- [x] Submit surface mesh triangles and rectangle UI primitives through Minecraft's deferred geometry collector.
- [ ] Validate one world-anchored flat surface in-game on Minecraft 26.4.
- [x] Submit basic text commands through Minecraft's deferred text collector.
- [ ] Render a panel with text and one interactive control.
- [ ] Convert camera pointer ray to local UI coordinates.
- [ ] Verify render/input alignment under translation, rotation, and scale.
- [ ] Verify resource reload and world/client shutdown.

## Phase 4 — Developer-facing API

- [ ] Stable scene creation and attachment API.
- [x] Initial Fabric custom UI command renderer SPI for third-party immutable command types.
- [ ] Complete cross-loader custom renderer dispatch and material/shader resource registration, with matching public names but loader-local native implementations.
- [ ] Verify that no built-in primitive catalog limits what third-party mods can render.
- [ ] Surface/material capabilities and fallbacks.
- [ ] API documentation and example mod.
- [ ] Compatibility and migration policy.

## Phase 5 — Spatial features

- [ ] Entity-anchored and camera-facing placement.
- [x] Custom curved surface hit mapping through the `SurfaceGeometry` extension point.
- [x] Map UI rectangle primitives over curved surfaces using the captured UV mesh.
- [ ] Built-in curved-surface renderer and matching visual UV parameterization.
- [ ] Native 3D primitives and hit volumes.
- [ ] Multi-window manager and modal policy.
- [ ] Animation and theme system.
- [ ] Keyboard/text focus integration.

## Phase 6 — Production readiness

- [ ] Performance instrumentation and profiling.
- [ ] Shader/optimization interoperability matrix.
- [ ] Accessibility metadata and keyboard navigation.
- [ ] Multiplayer request helpers and protocol guidance.
- [ ] Version support policy, release automation, and examples.

## Explicitly deferred

- VR-specific controller and hand tracking;
- advanced blur/glass and temporal post-processing;
- GPU-driven UI, SIMD optimization, or compute-based layout;
- automatic conversion of arbitrary vanilla screens;
- broad Forge support before demand is established.
