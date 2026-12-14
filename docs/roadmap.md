# Roadmap

This roadmap is ordered by dependency and risk. It is not a promise of release dates.

## Phase 0 — Foundation (started)

- [x] Define project vision, goals, non-goals, and architectural boundaries.
- [x] Document surface and native spatial rendering paths.
- [x] Document input, lifecycle, networking, compatibility, and testing.
- [x] Establish a pure Java core module.
- [x] Implement initial vector, quaternion, transform, ray, and bounds primitives.
- [x] Implement scene ownership, hierarchical transforms, and flat-surface hit testing.
- [x] Add deterministic unit tests for the initial core behaviors.
- [ ] Run tests in a reproducible CI environment.

## Phase 1 — Core correctness

- [x] Complete initial vector/quaternion/transform operations.
- [x] Complete scene ownership and hierarchical transform behavior.
- [x] Complete flat-surface ray hit testing.
- [x] Add tests for invalid inputs, visibility, lifecycle, and nearest-hit selection.
- [ ] Expand tests for nested rotated/scaled transforms and reparenting.
- [ ] Publish an internal API review before freezing package names.

## Phase 2 — UI framework prototype

- [ ] Component tree and lifecycle.
- [ ] Layout measurement and arrangement.
- [ ] Typed events with capture/target/bubble.
- [ ] Focus and pointer capture.
- [ ] Minimal panel, text, and button components.
- [ ] Deterministic UI testkit.

## Phase 3 — Minecraft vertical slice

- [ ] Select a concrete Minecraft release and Java/toolchain baseline.
- [ ] Validate Fabric and NeoForge renderer hooks independently.
- [ ] Implement one world-anchored flat surface.
- [ ] Render a panel with text and one interactive control.
- [ ] Convert camera pointer ray to local UI coordinates.
- [ ] Verify render/input alignment under translation, rotation, and scale.
- [ ] Verify resource reload and world/client shutdown.

## Phase 4 — Developer-facing API

- [ ] Stable scene creation and placement API.
- [ ] Custom component and renderer SPI.
- [ ] Surface/material capabilities and fallbacks.
- [ ] API documentation and example mod.
- [ ] Compatibility and migration policy.

## Phase 5 — Spatial features

- [ ] Entity-anchored and camera-facing placement.
- [ ] Curved surface mapping.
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
