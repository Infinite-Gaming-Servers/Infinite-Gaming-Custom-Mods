# Infinite Gaming Custom Mods

Minecraft projects maintained by LastNahaj for Infinite Gaming Servers.

| Project | Install on | What it does | Start here |
| --- | --- | --- | --- |
| Infinite Communications Bridge 1.6.8 | Server | Network chat, Discord, verification, reports, moderation and announcements | [Server guide](Infinite-Communications/neoforge/bridge/README.md) |
| Infinite Communications Chat 0.9.10 | Client | Conversation tabs, Rooms, themes and permission-based staff tools | [Player guide](Infinite-Communications/neoforge/chat/README.md) |
| Infinite Prism | Server | Block history, rollback and entity cleanup | [Prism guide](#infinite-prism) |

[Communications downloads](https://github.com/lastnahaj/Infinite-Gaming-Custom-Mods/releases/tag/bridge-1.6.8-chat-0.9.10) · [Installation and upgrades](Infinite-Communications/docs/Install.md) · [Changes and test coverage](Infinite-Communications/CHANGELOG.md) · [Build instructions](Infinite-Communications/README.md#building)

The root Gradle project builds Prism. Communications has separate wrappers under `Infinite-Communications/`. Use the module matching your loader. Each project retains its own licensing and credits.

# Infinite Prism

Infinite Gaming Servers’ dedicated-server mod by LastNahaj. It combines player-attributed block auditing, claim-aware rollback, and configurable dropped-item and mob cleanup in one JAR per Minecraft version and loader.

| Minecraft | Loader | Java |
| --- | --- | --- |
| 1.19.2 | Forge 43 | 17 |
| 1.20.1 | Forge 47 | 17 |
| 1.21.1 | NeoForge 21.1.250 or newer 21.1.x | 21 |
| 1.21.1 | Fabric Loader 0.19.5 or newer, with Fabric API | 21 |

Install the matching JAR in the dedicated server’s `mods` directory. If ICL is currently installed, remove its JAR when switching cleanup over to avoid overlapping jobs. Configure Infinite Prism from its own generated properties file.

## Prism

- `/prism claims` checks the command position for MineColonies, Open Parties and Claims (OPAC), Flan, or FTB Chunks. Optional providers are detected by the loader. Multiple providers can be reported at the same position.
- `/prism lookup <radius> <minutes> [player]` shows up to 15 recent block changes in the current dimension. Radius is measured in blocks along all three axes around the command position. Results include the claim status at the time of the change. The maximum radius is 128 blocks and the maximum search window is seven days.
- `/prism rollback preview <radius> <minutes> <player>` stages recent changes by the named player. `/prism rollback confirm` has a two-minute confirmation window and skips claims. Use `/prism rollback confirm-claimed` to include known claims explicitly. Both skip positions with unavailable claim status, unloaded chunks, block entities, and states that differ from the preview.
- `/prism restore last` reverses the blocks changed by your latest rollback in this server session. `/prism restore last-claimed` also includes known claims. Restore checks current blocks and claims again.

Lookup and claim inspection require permission level 3. Rollback and restore require level 4. Console commands can use `execute positioned` to choose the inspection or search center. Audit records are written asynchronously as daily JSONL files under `<world>/infinite-prism/journal/`. Preserve this directory with the world backups. Journal files are retained until an administrator archives them.

The audit covers immediate block state changes caused by player break and interaction handlers. Container contents, inventories, chat, mob actions, console edits, scheduled effects, and historical Paper Prism databases are outside this release’s audit and rollback coverage. This is a native implementation inspired by [Prism](https://github.com/prism/prism).

Cobbleverse uses the Flan adapter. Tensura servers use the adapter for their installed claim provider. Tensura: Sovereign Rebirth documents FTB Chunks and MineColonies. The Tensura OPAC compatibility mod uses Open Parties and Claims. [Cobbleverse claims](https://lastnahaj.github.io/Cobbleverse-Wiki/getting-started/claims/) · [Tensura mod manifest](https://github.com/lastnahaj/Tensura-Sovereign-Rebirth/blob/main/docs/mod-manifest.md) · [Tensura OPAC compatibility](https://modrinth.com/mod/tensura-compat-open-parties-and-claims)

## ClearLag

All commands require permission level 4.

- `/clearlag preview` counts eligible dropped stacks, item units, and mobs.
- `/clearlag run` performs cleanup in loaded areas. `/clearlag cancel` stops a running job and restarts the automatic countdown.
- `/clearlag status` shows the running job or next scheduled cleanup. `/clearlag reload` validates and reloads `config/infinite-prism-clearlag.properties`.

Automatic cleanup and mob removal are off by default. Set `automatic=true` for a repeating schedule and `clearMobs=true` to allow mob cleanup. Configure `mobTypes` as an allowlist. Use `excludedMobTypes`, `excludedItemTypes`, and `excludedDimensions` to keep selected entries. Lists accept comma-separated registry IDs and patterns such as `tensura:*`. Exclusions take precedence.

ClearLag keeps NeoPlushies, plushie gacha drops, and Cobblemon items by default. It also keeps drops with custom names, data, models, or profiles, including collectibles carried by a vanilla item ID. Leave `clearCustomItemDrops=false` for this protection. The Forge 1.19.2 and 1.20.1 builds keep stacks with item NBT by default.

Pokémon cleanup is separately disabled. To opt in, set `clearWildPokemon=true` and include `cobblemon:pokemon` in `mobTypes`. ClearLag checks that a Pokémon is wild, idle, and untethered before clearing it. When NeoPlushies is installed, keep `allowPokemonCleanupWithNeoPlushies=false` to protect placed plushies that use Pokémon entities. Opting into that setting also allows eligible decorative Pokémon to be cleared.

The cleanup also keeps named entities and stacks, tamed and leashed mobs, mobs with persistence requirements, riders and mounts, vanilla bosses, items still on pickup delay, and items with an infinite despawn timer. The default minimum age for dropped items and time loaded for mobs are each 120 seconds.

## Build

Run `gradlew.bat build` with Gradle running on Java 21 or newer and Java 17 and Java 21 toolchains available. Each target’s production JAR is in `<target>/build/libs/`.
