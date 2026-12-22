# Native snow-layer melt

The shared listener observes only stock snow layers melting to air during a natural server random tick. Block light must exceed 11, the original remove operation must succeed, and the final cell must still be plain air. It records the observed layer count, scope, time, dimension and position; it never infers a player or an inverse operation. Fabric uses intermediary selector names. The Forge/NeoForge adapter matches official names or production SRG names and requires exactly one native call site. No modded-snow or general block-fade coverage is implied.

All four targets use the [same MariaDB schema and opt-in](../../Fabric/Infinite-Prism/1.21.1/docs/NATURAL-AUDIT.md#storage) and load the same unmodified Connector/J 3.5.11. Existing ClearLag code is unchanged.

## Reproducible checks

* [verify-loader.py](verify-loader.py) accepts a loader key (`forge119`, `forge120` or `neo121`), the packaged mod, the matching official patched server JAR and its base server JAR. Supply a full JDK's `javap` with `--javap` if needed. It performs 13 detached package and bytecode checks. It does not start a game.
* [SnowFadeNative.java](SnowFadeNative.java) is a **test-only** NeoForge GameTest class. Use a separate fixture mod with ID `prism_qacheck` and an empty `prism_qacheck:empty` structure, a fresh scratch world, and an isolated TLS-enabled MariaDB instance. Do not put the fixture on a production server. The three modes are the default `prism.qa.mode=valid` with both writer properties, `default` with only the file property, and `wrongca` with verified mode and a deliberately untrusted test CA in the fixture's config. This uses NeoForge's [official GameTest server](https://docs.neoforged.net/docs/1.21.1/misc/gametest/).
* [portable-fabric-build.py](../portable-fabric-build.py) can compile the **whole** Fabric application from its source (no precompiled Prism classes), then remap and package it. Supply a Java 21 JDK, the prepared official-named Minecraft 1.21.1 server, named–intermediary mappings and TinyRemapper, Fabric and Minecraft dependency directories, the named Fabric lifecycle and command APIs, base API, MixinExtras common 0.5.3, LuckPerms API 5.4, and Connector/J 3.5.11. `--help` lists the arguments. Inputs are verified against the [SDK lock](../fabric-sdk-lock.json); prepared named SDK inputs are not redistributed here. This is a verification path, not the Loom release task.

## What was exercised

| Target | Result |
| --- | --- |
| Fabric Loader 0.19.5 / Minecraft 1.21.1 | Full public Fabric source compiled on a clean input tree. The separate eight-observer fixture made 24 native assertions; an independent MariaDB read counted one row for each natural event and zero in all four actor tables. The shared-source refactor reproduced the same validation artifact byte-for-byte. |
| NeoForge 21.1.250 / Minecraft 1.21.1 | 11 named assertions per mode on a real native GameTest. Bright one- and seven-layer snow melted and were recorded separately at the correct cells. Direct melts and dark controls produced no row. The default-off and untrusted-CA fixtures left stored data unchanged; vanilla melting still worked. No player logged in. |
| Forge 43.5.2 / Minecraft 1.19.2 and Forge 47.4.23 / Minecraft 1.20.1 | Both complete source sets compiled and were reobfuscated. Each stock launcher discovered the mod, registered the mixin configuration and prepared both observer hooks. Both stopped at the EULA prompt without starting gameplay. The 13 detached checks on each target are **not** evidence of in-world snow logging. |

The unmodified full Gradle task in the validation environment could not resolve the `net.neoforged.moddev.legacyforge:2.0.147` plugin marker, before source compilation; it is not recorded as a Gradle pass. No game binaries, mappings, databases, or test worlds are distributed here. See the [dependency notices](../../Fabric/Infinite-Prism/1.21.1/docs/SNOW-FORM-NOTICES.md).
