# ADR-0005: Minecraft 26.4 and Architectury multiloader baseline

- Status: Accepted for the first Minecraft vertical slice
- Date: 2026-12-15

## Context

The pure Java core is now substantial enough to begin a real Minecraft integration. The project needs a concrete target for its first client runtime and renderer adapter. Keeping the game version undecided would block validation of the most version-sensitive subsystem: Minecraft rendering.

Minecraft Java Edition 26.4 was released on 2026-12-08. Architectury's current 26.4 setup guide lists Java 25+, Fabric Loader 0.20.0+, Fabric API 0.169.2+, NeoForge 26.4.0.0-beta+, Architectury Loom 1.17+, and Architectury Plugin 3.5+. Minecraft 26.1+ is shipped with Java 25 and is no longer obfuscated, so Architectury's `loom-no-remap` plugin variant is the documented path.

The 26.4.1 hotfix is still in release-candidate testing on the date of this decision. The baseline therefore stays on the stable 26.4 release instead of tracking an RC.

## Decision

1. Target Minecraft Java Edition 26.4 for the first integration.
2. Use Java 25 for all Minecraft-facing modules.
3. Keep `:lanthanum-core` on Java 21. Its platform-independent data model remains reusable outside Minecraft.
4. Use Architectury Loom's `dev.architectury.loom-no-remap` plugin variant and the Architectury common/Fabric/NeoForge project split.
5. Build Fabric and NeoForge adapters. Fabric is the first runtime validation target; NeoForge is included but remains explicitly experimental until its 26.4 dependency exits beta and its renderer path is independently verified.
6. Do not add Forge or multi-version support in this milestone.

## Pinned initial dependency matrix

- Minecraft: `26.4`
- Java game toolchain: `25`
- Fabric Loader: `0.20.1`
- Fabric API: `0.169.2+26.4`
- NeoForge: `26.4.0.16-beta`
- Architectury Loom: `1.17-SNAPSHOT`, `loom-no-remap`
- Architectury Plugin: `3.5-SNAPSHOT`
- Architectury API: `23.1.+`
- Gradle: `9.7.1`

The exact dependency matrix is recorded in `docs/compatibility.md` and Gradle properties. Versions must be pinned and upgraded deliberately.

## Consequences

- The project can now build loader entrypoints and validate client startup.
- Rendering remains behind loader/version-specific adapters; Architectury does not erase renderer lifecycle differences.
- Minecraft-facing builds require JDK 25, while the core CI target remains Java 21.
- NeoForge's beta status must be visible in compatibility reporting; a successful compile does not imply full feature compatibility.
- The first vertical slice is a world-anchored flat surface with a panel, text, and one interactive control. It is not yet a general release-ready rendering backend.

## References

- Minecraft Java Edition 26.4 release: https://www.minecraft.net/en-us/article/minecraft-java-edition-26-4
- Architectury 26.4 setup: https://docs.architectury.dev/api/getting-started/setup/
- Architectury project structure: https://docs.architectury.dev/api/getting-started/project-structure/
- Architectury Loom introduction: https://docs.architectury.dev/loom/introduction/
