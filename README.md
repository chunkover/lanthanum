# Lanthanum

**A developer framework for building custom spatial GUIs in Minecraft.**

Lanthanum is intended to let other mods create interactive interfaces that exist as surfaces and objects in the 3D world—not merely display an existing Minecraft screen on a floating plane.

The project is being developed in layers:

1. **Lanthanum Core** — loader- and Minecraft-independent geometry, scene graph, transforms, bounds, and hit testing.
2. **UI Framework** — component tree, layout, state, focus, events, widgets, and accessibility primitives.
3. **Spatial Runtime** — camera-facing, world-anchored, entity-anchored, and hand/controller-style presentation policies.
4. **Rendering Backends** — textured surfaces and native 3D geometry, implemented through supported Minecraft rendering abstractions.
5. **Loader Integrations** — platform adapters for Fabric and NeoForge, coordinated through Architectury where it provides real value.

The repository currently starts with the platform-independent core. Minecraft version and loader targets will be selected after validating the rendering integration against a concrete supported release. This avoids prematurely coupling the public API to a moving renderer.

## Status

Early development. The core API is not yet stable and no Minecraft runtime integration is available yet.

See [docs/](docs/README.md) for the design, architecture, API contracts, implementation status, and roadmap.

## Design principles

- **Mod-author first:** provide a usable public API, not just an end-user screen replacement.
- **Extensible by design:** built-in widgets are conveniences; custom components, renderers, materials, and input handlers must remain possible.
- **Two rendering paths:** support both 2D UI rendered onto 3D surfaces and genuinely spatial 3D content.
- **Separate concerns:** scene geometry, UI layout, rendering, input, networking, and game-state mutation are distinct layers.
- **Minecraft-native rendering:** use the rendering abstractions supported by the chosen Minecraft version; do not assume direct OpenGL access.
- **Client/server correctness:** visual presentation is client-side, while authoritative game actions remain server-validated.
- **Incremental compatibility:** establish one tested Minecraft/loader baseline before expanding the matrix.

## Building the core

Requirements: JDK 21 and Gradle 8.10 or newer.

```sh
gradle --no-daemon :lanthanum-core:test
```

The initial core module has no Minecraft or loader dependency. That is intentional: it allows its geometry and scene behavior to be tested independently.

## License

The project license has not yet been selected. Until a license is added, do not assume the source is available for unrestricted reuse.
