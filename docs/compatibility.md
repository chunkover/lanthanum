# Compatibility and Platform Strategy

## Minecraft version policy

The project has not yet selected a Minecraft release. This is intentional. The first release must be chosen based on:
- stable mappings and toolchain support;
- Fabric and NeoForge availability;
- renderer APIs and extraction/submission lifecycle;
- required Java version;
- ecosystem adoption and mod compatibility;
- ability to run automated client tests.

Do not infer that the newest available Minecraft release is automatically the best first target. A stable, well-supported release may be a better foundation.

## Loader strategy

Architectury is the preferred coordination layer if it reduces duplicated common logic. The initial target strategy is:
- Fabric;
- NeoForge;
- common platform-independent code;
- Architectury abstractions only where they provide concrete value.

Forge support is not currently committed. Add it only after evaluating demand and maintenance cost. Architectury does not erase renderer differences; rendering adapters remain loader/version-specific where necessary.

## Renderer compatibility

Minecraft's rendering internals and public abstractions evolve. The adapter must be built against a specific release and use its supported rendering lifecycle. Direct OpenGL assumptions are prohibited in shared code. Compatibility with shader, optimization, Vulkan, and VR mods is a separate test matrix, not an automatic guarantee.

## Optional integrations

Integrations with shader packs, optimization mods, VR, or other UI frameworks must be optional. Use capability checks and documented fallback behavior. Do not make core operation depend on another mod's private implementation.

## Version support policy

Once the first target is selected:
1. publish the exact Minecraft and loader matrix;
2. pin Gradle, Java, mappings, and loader plugin versions;
3. add CI compile/test jobs;
4. define a support window;
5. test upgrades before declaring a new release compatible.

## Compatibility reporting

The project should distinguish:
- **Build verified:** module compiles against a target.
- **Client launch verified:** game starts with the mod.
- **Feature verified:** named feature was manually/automatically tested.
- **Interoperability verified:** tested with a named third-party mod/version.
A successful compile must never be described as full compatibility.
