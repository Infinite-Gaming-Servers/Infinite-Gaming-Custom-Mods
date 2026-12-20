# Infinite Progression

Infinite Progression is an Infinite Gaming Servers dedicated-server mod that promotes players through a configurable LuckPerms track using Minecraft playtime. It reads vanilla statistics directly. FTB is optional.

| Loader | Minecraft | Java | Gradle project |
| --- | --- | --- | --- |
| NeoForge | 1.21.1 | 21 | Root |
| Forge | 1.20.1 | 17 | forge |
| Fabric with Fabric API | 1.21.1 | 21 | fabric |

Install the server JAR and LuckPerms for your loader. Start in dry run, configure the track and thresholds, and run the validation commands before enabling promotions. Follow the [AMP installation and rollback guide](INSTALLATION.md).

## Player commands

| Command | Result |
| --- | --- |
| /rank | Current rank, total playtime and upcoming milestone |
| /ranks | Configured rank roadmap |
| /progression benefits | Claim and force-load allowances where supported |
| /progression gui | Enable the book guide for this connection |
| /progression chat | Use chat for this connection |

Use /progression rank or /progression ranks when another mod owns the short alias. The optional IGS Resources pack styles the vanilla written-book guide without a client mod. Refresh reopens the current section with a new snapshot.

## Shared playtime

With network.json and MySQL Connector/J configured, servers write cumulative qualifying ticks by player UUID and stable source ID to a shared MariaDB or MySQL database. Each backend reads the sum and applies its own rank thresholds. Network mode excludes new time after the configured inactivity cutoff. Historical vanilla statistics include any AFK time already recorded. Keep world statistics and the AFK checkpoint together when backing up.

## Changes

- Fabric 1.0.7 supports New Trainer as an implicit zero-hour baseline on Cobbleverse. The 15 earned groups stay in their existing order. The validator identifies the first conflicting group.
- The mixed-loader network release imports existing world statistics, deduplicates repeated samples per source, and coordinates promotion writes by rank scope.
- The reader supports rank details, milestones, benefits, same-page Refresh, highest-rank completion, and chat fallback. Optional integrations include Open Parties and Claims, FTB Chunks, and LuckPerms prefixes with FTB Essentials nicknames on supported builds.

## Build and verify

Run these from the project directory with Gradle's wrapper. The Forge build uses the Java 17 toolchain. Replace gradlew.bat with bash gradlew on Linux.

```powershell
.\gradlew.bat build distributionChecksums
.\gradlew.bat -p forge build distributionChecksums
.\gradlew.bat -p fabric build distributionChecksums
```

Use the release JAR in each project's build/libs and its matching resource pack in build/distributions. See [verification](TESTING.md), [GUI assets](UI_ASSETS.md), and the [Cobbleverse profile](profiles/cobbleverse/ranks.json).
