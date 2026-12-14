# Runtime, Lifecycle, and Threading

## Scene lifecycle

A scene transitions through:
- **Created:** logical objects exist but are not registered for presentation;
- **Attached:** scene is registered with a runtime and placement policy;
- **Visible:** eligible for extraction and rendering;
- **Hidden:** retained but not rendered or hit-tested;
- **Closing:** interactions are cancelled and resources begin retirement;
- **Disposed:** no further mutation is permitted.

Transitions must be idempotent where appropriate. Closing a scene must cancel pointer capture and focus before resources are retired.

## Placement policies

Planned policies:
- world anchored at a fixed transform;
- entity anchored with a local offset;
- camera/player facing;
- screen-space overlay presented through a spatial-style API;
- custom placement strategy supplied by a mod.

Placement policy is separate from scene content. A panel can be moved between placement policies without rebuilding its component tree.

## Window manager

The runtime may manage multiple scenes with:
- z/depth ordering;
- modal and non-modal policy;
- visibility and input priority;
- open/close transitions;
- focus ownership;
- per-scene render quality.

The window manager must not impose a single window metaphor on every mod. It is a runtime service, not a mandatory scene structure.

## Thread model

- Scene/UI mutation: client/UI owning thread.
- Frame extraction: coordinated with the renderer's extraction phase; reads a consistent snapshot.
- GPU submission and resource lifecycle: renderer-owned thread/phase as required by the target version.
- Background work: may prepare immutable data, but must enqueue mutations back to the owning thread.
- Server state: authoritative server thread.

The exact thread names differ by Minecraft version and loader. Public APIs expose scheduling abstractions rather than thread names.

## Snapshot model

The renderer consumes immutable snapshots. A snapshot must not contain mutable component references that can change while rendering. Snapshot creation may use copy-on-write, immutable value objects, or a carefully scoped extraction buffer. The choice is benchmark-driven.

## Resource lifecycle

Textures, buffers, pipelines, and other GPU objects are owned by the platform adapter. Each resource has explicit creation, invalidation, reload, and retirement behavior. Resource reload must rebuild or invalidate cached GPU resources without corrupting logical UI state.

## Failure handling

If a backend becomes unavailable, the runtime should:
- stop submitting invalid resources;
- cancel or suspend interactions consistently;
- report a diagnostic with scene/backend context;
- attempt a documented fallback where safe;
- avoid crashing the game for an optional visual effect failure.
