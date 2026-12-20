# Infinite Gaming Custom Mods

Minecraft projects maintained by LastNahaj for Infinite Gaming Servers.

| Project | Install on | What it does | Start here |
| --- | --- | --- | --- |
| Infinite Communications Bridge 1.6.8 | Server | Network chat, Discord, verification, reports, moderation and announcements | [Server guide](Infinite-Communications/neoforge/bridge/README.md) |
| Infinite Communications Chat 0.9.10 | Client | Conversation tabs, Rooms, themes and permission-based staff tools | [Player guide](Infinite-Communications/neoforge/chat/README.md) |
| Infinite Progression | Server | Playtime-based LuckPerms promotions and network totals | [Progression guide](InfiniteProgression/README.md) |
| Infinite Prism | Server | Block history, rollback and entity cleanup | [Prism guide](#infinite-prism) |

[Communications downloads](https://github.com/lastnahaj/Infinite-Gaming-Custom-Mods/releases/tag/bridge-1.6.8-chat-0.9.10) · [Installation and upgrades](Infinite-Communications/docs/Install.md) · [Changes and test coverage](Infinite-Communications/CHANGELOG.md) · [Build instructions](Infinite-Communications/README.md#building)

The root Gradle project builds Prism. Communications has separate wrappers under `Infinite-Communications/`. Use the module matching your loader. Each project retains its own licensing and credits.

| Loader | Mod | Minecraft |
| --- | --- | --- |
| [Forge](Forge/) | Infinite Prism | [1.19.2](Forge/Infinite-Prism/1.19.2/) and [1.20.1](Forge/Infinite-Prism/1.20.1/) |
| [Fabric](Fabric/) | Infinite Prism | [1.21.1](Fabric/Infinite-Prism/1.21.1/) |
| [NeoForge](NeoForge/) | Infinite Prism | [1.21.1](NeoForge/Infinite-Prism/1.21.1/) |

Add future targets under `<Loader>/<Mod>/<Minecraft version>/`. Code used across loaders belongs under `shared/<Mod>/`. Code used across versions of one loader belongs under `<Loader>/<Mod>/shared/`.

## Infinite Prism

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

### Command and permission reference

| Command | Minecraft permission level | What it does |
| --- | --- | --- |
| `/prism claims` | 3 | Checks current claim protection at the command position in a loaded chunk. |
| `/prism lookup <radius> <minutes> [player]` | 3 | Shows the newest matching changes first. Omit the player to search all actors. |
| `/prism rollback preview <radius> <minutes> <player>` | 4 | Stages a candidate list for one player without editing the world. |
| `/prism rollback confirm` | 4 | Applies your current preview outside claims. |
| `/prism rollback confirm-claimed` | 4 | Applies your current preview and includes positions with known claims. |
| `/prism restore last` | 4 | Reverses your latest rollback outside claims. |
| `/prism restore last-claimed` | 4 | Reverses your latest rollback and includes positions with known claims. |
| `/clearlag preview` | 4 | Counts eligible loaded entities. |
| `/clearlag run` | 4 | Starts a cleanup using the active filters. |
| `/clearlag cancel` | 4 | Stops the current job and resets the countdown. Entities already removed stay removed. |
| `/clearlag status` | 4 | Shows the current job or the automatic cleanup schedule. |
| `/clearlag reload` | 4 | Loads the properties file and resets the schedule. Invalid settings preserve the previous active configuration. |

### LuckPerms

Install LuckPerms on the same Minecraft server to grant Prism commands to staff without OP. Prism reads the player's resolved LuckPerms permissions in their active context. An explicit denial overrides the Minecraft permission level. An unset node, an unavailable LuckPerms API, or a non-player command source uses the Minecraft level in the command table above. [LuckPerms developer API](https://luckperms.net/wiki/Developer-API-Usage)

| LuckPerms node | Grants |
| --- | --- |
| `infiniteprism.lookup` | `/prism lookup` |
| `infiniteprism.claims` | `/prism claims` |
| `infiniteprism.rollback` | `/prism rollback preview` and `/prism rollback confirm` |
| `infiniteprism.rollback.claimed` | `/prism rollback confirm-claimed` when staff also have the base rollback permission |
| `infiniteprism.restore` | `/prism restore last` |
| `infiniteprism.restore.claimed` | `/prism restore last-claimed` when staff also have the base restore permission |
| `infiniteprism.clearlag` | `/clearlag preview`, `run`, `cancel`, `status`, and `reload` |

For an existing LuckPerms group named `staff`, run these from the server console for read-only access.

```text
lp group staff permission set infiniteprism.lookup true
lp group staff permission set infiniteprism.claims true
```

For an existing `moderator` group, grant any of these independently as needed.

```text
lp group moderator permission set infiniteprism.rollback true
lp group moderator permission set infiniteprism.restore true
lp group moderator permission set infiniteprism.clearlag true
```

Grant the claimed-area nodes only to roles authorized to edit claimed land. Avoid granting `infiniteprism.*` to read-only staff. If a newly granted command is absent from tab completion, reconnect to refresh the command tree.

### Example investigation

1. Stand near the affected blocks and run `/prism claims` to check current claims.
2. Run `/prism lookup 25 60 Alex` to inspect Alex’s last hour of block changes within 25 blocks along each axis. From the console, target a location with `execute in minecraft:overworld positioned 120 64 -40 run prism lookup 25 60 Alex`.
3. Run `/prism rollback preview 25 60 Alex` and review the candidate count. Preview stages up to 4,096 candidate positions. Narrow the radius or time window for larger incidents.
4. Run `/prism rollback confirm` from the same dimension within two minutes. Use the claimed variant only when the affected claims are intentionally part of the operation. An unavailable claim provider still blocks edits at that position.
5. Run `/prism restore last` during the same server session if you need to reverse the rollback. Restore only applies where the current block still matches the rolled-back state.

Lookup and preview accept a radius from 1 to 128 and a window from 1 to 10,080 minutes. Prism checks recorded state transitions and skips edits that would overwrite later changes by another actor. Confirm and restore also skip unloaded chunks and block entities. Their completion messages show changed and skipped counts.

Audit records are written asynchronously as daily JSONL files under `<world>/infinite-prism/journal/`. Entries include UTC time, player name and UUID, action, dimension, coordinates, before and after block states, and claim status. Preserve this directory with the world backups. Journal files are retained until an administrator archives them.

The audit covers immediate block state changes caused by player break and interaction handlers. Container contents, inventories, chat, mob actions, console edits, scheduled effects, and historical Paper Prism databases are outside this release’s audit and rollback coverage. This is a native implementation inspired by [Prism](https://github.com/prism/prism).

Cobbleverse uses the Flan adapter. Tensura servers use the adapter for their installed claim provider. Tensura: Sovereign Rebirth documents FTB Chunks and MineColonies. The Tensura OPAC compatibility mod uses Open Parties and Claims. [Cobbleverse claims](https://lastnahaj.github.io/Cobbleverse-Wiki/getting-started/claims/) · [Tensura mod manifest](https://github.com/lastnahaj/Tensura-Sovereign-Rebirth/blob/main/docs/mod-manifest.md) · [Tensura OPAC compatibility](https://modrinth.com/mod/tensura-compat-open-parties-and-claims)

## ClearLag

All commands require permission level 4.

- `/clearlag preview` counts eligible dropped stacks, item units, and mobs.
- `/clearlag run` starts a five-second countdown before cleaning loaded areas. Scheduled cleanup also announces 5, 4, 3, 2, and 1 seconds in chat, in addition to the configured early warning. `/clearlag cancel` cancels a countdown or stops a running job and resets the automatic timer.
- `/clearlag status` shows the running job or next scheduled cleanup. `/clearlag reload` validates and reloads `config/infinite-prism-clearlag.properties`.

Automatic cleanup and mob removal are off by default. Set `automatic=true` for a repeating schedule and `clearMobs=true` to allow mob cleanup. Configure `mobTypes` as an allowlist. Use `excludedMobTypes`, `excludedItemTypes`, and `excludedDimensions` to keep selected entries. Lists accept comma-separated registry IDs and patterns such as `tensura:*`. Exclusions take precedence.

ClearLag keeps NeoPlushies, plushie gacha drops, and Cobblemon items by default. It also keeps drops with custom names, data, models, or profiles, including collectibles carried by a vanilla item ID. Leave `clearCustomItemDrops=false` for this protection. The Forge 1.19.2 and 1.20.1 builds keep stacks with item NBT by default.

Pokémon cleanup is separately disabled. To opt in, set `clearWildPokemon=true` and include `cobblemon:pokemon` in `mobTypes`. ClearLag checks that a Pokémon is wild, idle, and untethered before clearing it. When NeoPlushies is installed, keep `allowPokemonCleanupWithNeoPlushies=false` to protect placed plushies that use Pokémon entities. Opting into that setting also allows eligible decorative Pokémon to be cleared.

The cleanup also keeps named entities and stacks, tamed and leashed mobs, mobs with persistence requirements, riders and mounts, vanilla bosses, items still on pickup delay, and items with an infinite despawn timer. The default minimum age for dropped items and time loaded for mobs are each 120 seconds.

## Build

Run `gradlew.bat build` with Gradle running on Java 21 or newer and Java 17 and Java 21 toolchains available. Each production JAR is in `<Loader>/Infinite-Prism/<Minecraft version>/build/libs/`. The individual Gradle targets are `:forge119:build`, `:forge120:build`, `:fabric:build`, and `:neoforge:build`.

## Infinite Progression

Server-side playtime ranks, shared network totals, and an optional in-game guide. See the [Infinite Progression README](InfiniteProgression/README.md) for supported loaders, installation, commands, and changes.
