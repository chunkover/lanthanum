# Lanthanum

**A developer framework for building custom spatial GUIs in Minecraft.**

Lanthanum is intended to let other mods create interactive interfaces that exist as surfaces and objects in the 3D world—not merely display an existing Minecraft screen on a floating plane.

The project is being developed in layers:

1. **Lanthanum Core** — loader- and Minecraft-independent geometry, scene graph, transforms, bounds, and spatial ray intersection.
2. **UI Framework** — retained component tree, stack layout, focus, capture/bubble events, pointer routing, basic widgets, and backend-neutral render commands.
3. **Spatial Runtime** — camera-facing, world-anchored, entity-anchored, and hand/controller-style presentation policies.
4. **Rendering Backends** — textured surfaces and native 3D geometry, implemented through supported Minecraft rendering abstractions.
5. **Loader Integrations** — platform adapters for Fabric and NeoForge, coordinated through Architectury where it provides real value.

The initial loader baseline is Minecraft Java 26.4 with Fabric and NeoForge. The repository now has common and loader bootstrap modules, while the core remains platform-independent. The Minecraft rendering and input adapters are still under development.

## Status

Early development. The core includes extensible surface geometry, scene/runtime placement, UI layout/events/focus/pointer/drag routing, basic widgets, and backend-neutral render-command extraction. Fabric and NeoForge bootstrap modules are being brought online; no in-world Minecraft renderer has been completed yet. The public API is not stable.

See [docs/](docs/README.md) for the design, architecture, API contracts, implementation status, and roadmap.

## Design principles

- **Mod-author first:** provide a usable public API, not just an end-user screen replacement.
- **No presentation ceiling:** built-in widgets and primitives only lower the barrier to entry; arbitrary custom rendering, materials, shaders, composition, and interaction must remain possible. No desired screen may be impossible solely because Lanthanum lacks a built-in widget or primitive.
- **Two rendering paths:** support both 2D UI rendered onto 3D surfaces and genuinely spatial 3D content.
- **Separate concerns:** scene geometry, UI layout, rendering, input, networking, and game-state mutation are distinct layers.
- **Minecraft-native rendering:** use the rendering abstractions supported by the chosen Minecraft version; do not assume direct OpenGL access.
- **Client/server correctness:** visual presentation is client-side, while authoritative game actions remain server-validated.
- **Incremental compatibility:** establish one tested Minecraft/loader baseline before expanding the matrix.

## Building the core

Requirements for the full multi-loader build: JDK 25 and Gradle 9.8.0 (the version used by CI). The pure core source targets Java 21; the toolchain resolver may install that compiler when needed.

```sh
# Core unit tests
gradle --no-daemon :lanthanum-core:test

# All core, common, Fabric, and NeoForge modules
gradle --no-daemon build
```

The core module has no Minecraft or loader dependency. That is intentional: geometry, UI behavior, hit testing, and render-command extraction can be tested independently of Minecraft's version-specific renderer.

## License

Lanthanum is licensed under the [Apache License, Version 2.0](LICENSE).
See [NOTICE](NOTICE) for attribution notices.
