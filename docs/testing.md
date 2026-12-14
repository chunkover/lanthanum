# Testing and Quality Strategy

## Test layers

### Core unit tests
Test vector and quaternion math, transform composition, flat and custom surface intersection, UV mapping, scene ownership, reparenting, placement strategies, runtime availability, and spatial hit testing. These tests run without Minecraft.

### UI tests
Use synthetic UI trees and logical pointer coordinates. Verify stack layout, immutable render-command extraction, custom visuals, focus traversal, event propagation, pointer capture, drag thresholds, cancellation, and spatial-to-UI routing.

### Runtime tests
Use a fake platform adapter to test scene lifecycle, placement, snapshot extraction, resource invalidation, and capability fallback.

### Minecraft integration tests
The 26.4 Fabric and NeoForge bootstrap modules are being established. Once the renderer adapter exists, launch a client for each loader and verify entrypoint, resource loading, render hook registration, camera-ray conversion, reload, world transitions, and shutdown.

### Interoperability tests
Test named combinations with popular render/shader/optimization mods. Report exact versions and tested features; do not make broad compatibility claims from one successful launch.

## Required invariants

- No core package imports Minecraft or loader namespaces.
- A ray hit is consistent with the same transform used for rendering.
- Disposed nodes cannot be reattached or mutated.
- A node cannot become its own ancestor.
- Scene mutation does not occur during GPU submission.
- Invalid or stale GPU resources are not submitted.
- Server actions are validated independently of UI state.

## Performance tests

Measure:
- scene traversal time;
- hit-test time by node count;
- snapshot extraction allocations;
- number and pixel area of render targets;
- draw submissions and material switches;
- UI update and layout duration.

Optimization should follow profiling. SIMD/GPU acceleration is not a first milestone: typical UI scenes are likely dominated by renderer submission, text, overdraw, and synchronization before simple vector arithmetic becomes the bottleneck.

## Quality gates

Every implementation change should:
- compile;
- pass relevant unit tests;
- preserve module dependency boundaries;
- update docs for public behavior changes;
- include regression coverage for fixed bugs.
