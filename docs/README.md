# Lanthanum Documentation

This directory is the normative design record for Lanthanum. It is written for mod developers, contributors, and future maintainers. If implementation and documentation disagree, record the discrepancy and update the relevant decision document rather than silently changing the contract.

## Reading order

1. [Vision and scope](vision.md)
2. [Architecture](architecture.md)
3. [Core model and scene graph](core-model.md)
4. [UI framework](ui-framework.md)
5. [Rendering architecture](rendering.md)
6. [Spatial input](input.md)
7. [Runtime, threading, and lifecycle](runtime.md)
8. [Mod API and extension points](api.md)
9. [Networking and security](networking.md)
10. [Compatibility and platform strategy](compatibility.md)
11. [Testing and quality](testing.md)
12. [Roadmap](roadmap.md)
13. [Architecture decision records](decisions/README.md)

## Status vocabulary

- **Implemented:** present in the repository and covered by tests where practical.
- **Designed:** contract and intended behavior are documented, but implementation is incomplete.
- **Proposed:** a candidate direction that still needs a proof of concept or explicit decision.
- **Deferred:** intentionally outside the current milestone.

## Current implementation boundary

The repository contains a platform-independent Java core with spatial math, scene graph, pluggable surface geometry, retained UI, layout, events, focus/pointer routing, basic widgets, immutable render extraction, custom indexed triangle meshes, and polyline tessellation. The Minecraft 26.4 Architectury modules include common, Fabric, and NeoForge bootstraps. The Fabric adapter currently extracts immutable spatial snapshots and submits surface geometry, custom UI meshes, basic rectangles, and text through Minecraft's deferred render submission APIs. Third-party custom commands use the loader-neutral `UiCommandRenderer`, `UiRenderContext`, and `UiRenderers` API from the shared `common` module; Fabric dispatch is wired, while NeoForge dispatch remains outstanding. Camera-ray input, image texture sampling, production material/shader resource APIs, NeoForge rendering integration, and in-game validation remain incomplete.
