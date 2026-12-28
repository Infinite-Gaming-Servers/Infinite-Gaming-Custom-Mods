# Uniform factory architecture | December 28, 2026

This is the engineering source checkpoint index, not a release catalog. The existing stable and beta downloads are unchanged. All source checkpoints below are private organization work. The common architecture, naming, Kotlin preference and build gates are documented in [ARCHITECTURE.md](ARCHITECTURE.md); the same scoped `.editorconfig` is present in the eight project repositories and the central index.

## Verified source checkpoints

The six utility target tuples are Forge 47.4.26 (Minecraft 1.20.1, Java 17), Fabric 0.19.5 with qualified API (Minecraft 1.21.1, Java 21), and NeoForge 21.1.248, .250, .264 and .268 (Minecraft 1.21.1, Java 21). Shared modules target Java 17; loader adapters may target Java 21. A metadata lower bound is not a certification for untested future builds.

| Project | Exact source checkpoint | Latest detached qualification | Remaining runtime gate |
| --- | --- | --- | --- |
| Infinite Progression | [1.0.9](https://github.com/Infinite-Gaming-Servers/Infinite-Progression/tree/ba72f1aa2a07c535875c8781776109215616c2fc/candidates/common-factory-1.0.9) | 8,230 checks, six mapped targets; multi-context baseline prior stage 8,710 checks; canonical 16 rank gradients | Actual authenticated promotion, shared SQL and LuckPerms, claim provider |
| Infinite Commerce | [0.4.17](https://github.com/Infinite-Gaming-Servers/Infinite-Commerce/tree/6198f6656d5ad2d309c142a72edebd913a3f4466/candidates/factory-contracts-0.4.17) | 83,570 checks; independently built common core and GUI view, all six targets, portable compiler | Actual native GUI and physical item/currency settlement; Forge/Fabric GUI remains read-only |
| Infinite Prism | [Native factory source](https://github.com/Infinite-Gaming-Servers/Infinite-Prism/tree/6ba2fb5f92b235f5f4644e8ec3af4529cc2c5521/candidates/native-factory-source) | 5,760 pure checks; Forge 454, Fabric 172, four NeoForge targets 300 detached checks; two identical builds per target | Real Mixin application, provider observation and authorized restoration/rollback |
| Infinite Holograms | [0.2.5](https://github.com/Infinite-Gaming-Servers/Infinite-Holograms/tree/f64d5cd795723c068ddc5e939b7cbafa94cbbc23/candidates/module-boundary-0.2.5) | 34,390 detached checks; separate 16-class common module; explicit qualified Fabric Kyori relocation | Real native text, item and block displays and modded-client rendering |
| Infinite Essentials | [0.1.11](https://github.com/Infinite-Gaming-Servers/Infinite-Trailhome/tree/d5dac0a33030dd1cd5f855dbf0e5670d19c33237/candidates/infinite-essentials-module-boundary-0.1.11) | 149,040 checks including optional provider present/absent tests; 84 exact embedded common classes | Actual homes, safe teleport, kits and permission/provider effects. Historical repository custody only; no standalone Trailhome release |
| Infinite Skillwork | [0.1.5](https://github.com/Infinite-Gaming-Servers/Infinite-Skillwork/tree/d088d4fd8d3ab06e188f389cf57614f78158175e/candidates/uniform-factory-0.1.5) | 5,613,740 detached assertions across 60 cycles; 590 pure checks; 34 common classes identical across all six | Real skill gain, persistence, harvesting and anti-abuse behavior |
| Infinite Network Votifier | [0.1.4](https://github.com/Infinite-Gaming-Servers/Infinite-Network-Votifier/tree/84eba6b7161be087bdde024ce67d5cf99b448ec0/candidates/uniform-factory-build-0.1.4) | 13,560 detached assertions across 60 cycles; 250 pure checks; 29 exact embedded common classes | Actual signed votes, authenticated profile mapping and reward delivery |
| Infinite Communications | [Wire and Bridge text policy](https://github.com/Infinite-Gaming-Servers/Infinite-Communications/tree/9707141019cafbc7a3567d65bc70b96a07540b25) | Six mapped Bridge/Chat role-specific target checks; 480 text policy comparisons plus five assertions per mapped target; legacy Forge 1.19.2 isolated Gradle source-preparation check | Incremental legacy architecture: Discord transport, permissions, native rendering and Chat UI still require further separation and native acceptance |

Counts are executed fixture assertions/checks, not a claim that an equivalent number of game sessions ran. Separate stages are not added together as a release readiness percentage. Every listed source ref was read back; no new release JAR was published or installed. Dedicated-server/client and live effect testing remain explicit gates.

## Supplemental verified work

- [Kotlin factory reference](../examples/kotlin-factory-reference/README.md): 70 pure Kotlin assertions over ten runs, four mapped NeoForge compiler outputs identical; not an installable mod or a Kotlin runtime packaging qualification.
- [Progression OPAC contextual suitability diagnostic](https://github.com/Infinite-Gaming-Servers/Infinite-Progression/tree/df416c28e5d1d7bee84b7b83a39ef8df8fd2e586/candidates/opac-context-suitability): 2,940 pure checks and all six mapped compiles. Existing OPAC default-context lookup cannot resolve scoped LuckPerms membership and metadata through the inspected path. Active provider replacement remains held until offline quota persistence, bonus/default behavior and authenticated checks are proven.
- No FLAN force-load equivalent has been established; claim-block and rectangle limits are provider/version-specific and should not be assigned speculative LuckPerms nodes.

## Adoption

Start new changes from the appropriate verified source checkpoint, not a stale beta binary or an unrelated candidate. Use the shared factory architecture and toolchain conventions. Preserve existing source history, configurations, published identifiers, optional-client behavior and the exact distinction between portable policy and native effects. Merge and publish only after appropriate review and native acceptance; this status page itself does not authorize any deployment.
