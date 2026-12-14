# Public Mod API and Extension Points

## API stability

The API is pre-1.0 and may evolve. Public packages must be separated from internal implementation packages. Breaking changes before 1.0 are allowed but must be documented in release notes and migration notes.

## Desired developer flow

A typical future integration should look conceptually like this (illustrative only; names are not yet a stable contract):

    SpatialScene scene = lanthanum.scenes().create();
    scene.root().add(new PanelComponent(/* layout and content */));

    lanthanum.presentation().attach(
        scene,
        Placement.world(position, rotation, scale)
    );

    scene.onEvent(ButtonPressed.class, event -> {
        // Send a validated request through the owning mod's game integration.
    });

This snippet describes the intended shape, not a currently implemented API.

## Public API categories

- Scene creation, attachment, visibility, and disposal.
- Node transforms and hierarchy.
- UI component construction and layout.
- Theme and style tokens.
- Custom component and layout registration.
- Custom surface mapping and hit testing.
- Custom renderer/material registration.
- Placement policies.
- Input/event subscriptions.
- Capability discovery and diagnostics.
- Optional synchronization helpers.

## Extension points

### Components
A component defines measurement, semantics, state, and optional render contribution. It may provide custom hit geometry.

### Layout
A layout implementation measures children and assigns local rectangles. It must be deterministic for identical inputs.

### Surface mapping
A custom surface defines mapping from logical 2D coordinates to 3D geometry and inverse ray intersection. Visual and input mappings must be paired.

### Renderer/material
A renderer emits backend-neutral render items. A material declares capabilities and resource requirements. Platform-specific GPU objects remain private.

### Placement
A placement strategy maps a scene's local transform into world space each update. It must be deterministic and avoid world access from render submission callbacks.

### Input source
An input adapter converts platform input into pointer rays and key/text events. Optional sources are capability-gated.

## Compatibility contract

- Public API types should avoid Fabric/NeoForge types.
- Minecraft-specific convenience adapters may be published separately.
- Optional capabilities are queried, not assumed.
- Third-party mods must be able to run without optional effects or input providers.
- No undocumented reliance on private fields or mixin injection into unrelated mods.

## Naming and packaging

Root package: dev.chunkover.lanthanum.

Public packages should use api namespaces; implementation packages should use internal. The initial core package is intentionally small and may be reorganized before 1.0.
