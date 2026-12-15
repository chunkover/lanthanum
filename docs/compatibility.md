# Compatibility and Platform Strategy

## Minecraft version policy

The first Minecraft target is Java Edition 26.4. The project keeps the pure Java core on Java 21 for broad reuse, while Minecraft-facing modules use Java 25. This is a deliberate single-version vertical-slice baseline, not a promise of multi-version support.

Future version support must be chosen based on:
- stable mappings and toolchain support;
- Fabric and NeoForge availability;
- renderer APIs and extraction/submission lifecycle;
- required Java version;
- ecosystem adoption and mod compatibility;
- ability to run automated client tests.

Do not infer that the newest available Minecraft release is automatically the best first target. A stable, well-supported release may be a better foundation.

## Loader strategy

Architectury is the coordination layer for shared initialization and platform modules. The initial target strategy is:
- Fabric (primary development validation);
- NeoForge (parallel loader adapter, initially experimental because the published 26.4 dependency is a beta);
- common platform-independent code;
- Architectury Loom `loom-no-remap` for 26.4+ (Minecraft is no longer obfuscated);
- Architectury API 23.1.+ as the shared cross-loader API dependency.

Forge support is not currently committed. Add it only after evaluating demand and maintenance cost. Architectury does not erase renderer differences; rendering adapters remain loader/version-specific where necessary.

## Renderer compatibility

Minecraft 26.4 uses a renderer lifecycle with explicit extraction and drawing events. Fabric's 26.4 API exposes level extraction through `LevelExtractionEvents` and render-pass callbacks through `LevelRenderEvents`. Extracted state must be immutable and thread-safe; drawing must consume prepared state through the supported render abstractions.

The renderer adapter must not assume raw OpenGL access or leak loader/version-specific types into the public cross-loader API. In particular, the existence of a render callback is not proof that the adapter has been validated with Vulkan, shader mods, or alternate renderers.

## Optional integrations

Integrations with shader packs, optimization mods, VR, or other UI frameworks must be optional. Use capability checks and documented fallback behavior. Do not make core operation depend on another mod's private implementation.

## Version support policy

The first target is pinned as follows:

| Dependency | Baseline |
|---|---|
| Minecraft Java | 26.4 |
| Java toolchain for game modules | 25 |
| Fabric Loader | 0.20.1+ |
| Fabric API | 0.169.2+26.4 |
| NeoForge | 26.4.0.16-beta |
| Architectury Loom | 1.17-SNAPSHOT, `loom-no-remap` |
| Architectury Plugin | 3.5-SNAPSHOT |
| Architectury API | 23.1.+ |
| Gradle | 9.8.0 |

The pure `lanthanum-core` module remains Java 21. The build matrix must keep core tests and Minecraft module compilation distinct so the core's compatibility baseline is not accidentally raised.

Future upgrades must update the pinned matrix, run both loader builds, launch both development clients, and verify the renderer/input vertical slice before being called compatible.

## Compatibility reporting

The project should distinguish:
- **Build verified:** module compiles against a target.
- **Client launch verified:** game starts with the mod.
- **Feature verified:** named feature was manually/automatically tested.
- **Interoperability verified:** tested with a named third-party mod/version.

A successful compile must never be described as full compatibility.
