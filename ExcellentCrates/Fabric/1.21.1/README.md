# ExcellentCrates native port · Fabric 1.21.1

**Server** · The Fabric module exposes read-only crate browsing, configured reward odds, milestones and validation of supported copied configuration. Openings are deliberately disabled. This branch contains source, not an installable release.

## Reward selection

A roll first chooses one eligible rarity, then one eligible reward within that rarity. The same weighted buckets power the preview calculation. Adding more rewards to one rarity does not raise the rarity’s overall odds. Equal weights are supported; stable configuration IDs order tied buckets. This preserves relative odds, not a specific seeded sequence from upstream hash-map iteration. The preview describes configured chances, not player-specific chances after permissions or cooldowns.

## Contributor checks

- `bash verify-odds.sh` runs deterministic boundary, distribution, and validation tests with a local JDK 17 or newer.
- `bash build-fabric.sh` compiles the server module with JDK 21 and a pre-provisioned **intermediary-mapped Fabric 1.21.1** compilation classpath. Supply that classpath in `FABRIC_COMPILE_CLASSPATH` (Minecraft server, Loader 0.19.5, matching Fabric API 0.116.18 modules and their compile dependencies) and the original Maven Central SnakeYAML Engine 2.10 JAR in `SNAKEYAML_ENGINE_JAR`. No game binaries or dependency downloads are included.

An exact cloud Fabric GameTest is not a signed-in player session. Neither the odds tests nor a successful compilation enables or qualifies live reward delivery.

## License and attribution

IGS native implementation: GPL-3.0-only. See [COPYING](COPYING). Compatibility target: [ExcellentCrates 6.6.1](https://github.com/nulli0n/ExcellentCrates-spigot/tree/d9ba2393a5dc812368379acc907f61a34aabb7bb) by its upstream authors, including its NightCore 2.10.0 integration. This is not an official upstream release. Upstream server/plugin JARs, Minecraft binaries, and Fabric tooling are not distributed here. SnakeYAML Engine is an Apache-2.0 dependency; the build accepts the original Maven JAR (SHA-256 `c99d9fd6…`), adds only a pinned Fabric descriptor (wrapper `07cdaaa5…`), and checks both identities. All original entries are preserved, while the outer module carries [the upstream license and packaging notice](licenses/THIRD-PARTY.txt).

[Opening custody and MariaDB verification source](qa/opening-custody/SOURCE-INDEX.md) lives in a separate test-only directory. For the supported one-virtual-key, plain-item, fixed-window subset, the actual YAML parser now exports the same item/weight terms the browser shows. The lab verifies a persisted planning decision from those terms; it never opens a crate for a signed-in player.
