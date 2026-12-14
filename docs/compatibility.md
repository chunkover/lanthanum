# Compatibility and Platform Strategy

## Minecraft version policy

The first Minecraft target is now selected: Java Edition 26.4. The project will keep the pure Java core on Java 21 for broad reuse, while Minecraft-facing modules use Java 25. This is a deliberate single-version vertical-slice baseline, not a promise of multi-version support.

The baseline was selected because 26.4 is the current stable Java Edition release and the current Architectury setup documentation lists a matching Fabric/NeoForge toolchain. Minecraft 26.4.1 is still in release-candidate testing at the time of this decision, so the initial target remains 26.4.0.

Future version support must be chosen based on:
- stable mappings and toolchain support;
- Fabric and NeoForge availability;
- renderer APIs and extraction/submission lifecycle;
- required Java version;
- ecosystem adoption and mod compatibility;
- ability to run automated client tests.

Do not infer that the newest available Minecraft release is automatically the best first target. A stable, well-supported release may be a better foundation.

## Loader strategy

Architectury is the preferred coordination layer if it reduces duplicated common logic. The initial target strategy is:
- Fabric (primary development validation);
- NeoForge (parallel loader adapter, initially experimental because the published 26.4 dependency is a beta);
- common platform-independent code;
- Architectury Loom `loom-no-remap` for 26.4+ (Minecraft is no longer obfuscated);
- Architectury API 23.0.+ is included as the shared cross-loader API dependency.

Forge support is not currently committed. Add it only after evaluating demand and maintenance cost. Architectury does not erase renderer differences; rendering adapters remain loader/version-specific where necessary.

## Renderer compatibility

Minecraft's rendering internals and public abstractions evolve. The adapter must be built against a specific release and use its supported rendering lifecycle. Direct OpenGL assumptions are prohibited in shared code. Compatibility with shader, optimization, Vulkan, and VR mods is a separate test matrix, not an automatic guarantee.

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
| Architectury API | 23.0.+ |
| Gradle | 9.7.1 |

The pure `lanthanum-core` module remains Java 21. The build matrix must keep core tests and Minecraft module compilation distinct so the core's compatibility baseline is not accidentally raised.

Future upgrades must update the pinned matrix, run both loader builds, launch both development clients, and verify the renderer/input vertical slice before being called compatible.

## Compatibility reporting

The project should distinguish:
- **Build verified:** module compiles against a target.
- **Client launch verified:** game starts with the mod.
- **Feature verified:** named feature was manually/automatically tested.
- **Interoperability verified:** tested with a named third-party mod/version.
A successful compile must never be described as full compatibility.
