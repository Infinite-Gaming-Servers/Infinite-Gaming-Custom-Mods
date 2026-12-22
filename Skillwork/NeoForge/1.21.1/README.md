# Skillwork · NeoForge 1.21.1

Skillwork adds server-side noncombat progression to Minecraft. This module targets NeoForge **21.1.250** on Java 21. It uses MariaDB for its ledger and never grants combat XP. It is development source, not an endorsed mcMMO build or a production JAR.

## Ordinary gathering

Five owner-only progression categories are implemented here: Mining, Woodcutting, Excavation, Herbalism and Fishing. The [resource catalog](src/main/java/igs/skillwork/GatheringCatalog.java) specifies the subset of ordinary materials, native tools, supported catches and base XP taken from [the pinned mcMMO configuration](https://github.com/mcMMO-Dev/mcMMO/blob/2b99a73b9e6bb3ebfcd13b56cc3a52df624bc749/src/main/resources/experience.yml). No extra item, cooldown, sweep or Tree Feller effect is produced by an ordinary axe harvest.

* **Oak and birch:** An oak log gives 70 Woodcutting XP and a birch log 90 when a Survival player harvests an unmodified log from a newly generated stock-noise chunk. All six plain vanilla axes are eligible. Existing wear is allowed unless the tool is on its final use. The adapter observes the successful native break, a single ordinary damage point, and the same stock log item entity offered before NeoForge drop listeners and actually accepted by the world. Cancellation, replaced drops, modified tools, full-chunk replacements, unverified origins and duplicate coordinates grant no XP. Vanilla harvesting, drops and broken tools remain vanilla.
* **Other catalog materials:** This recovered adapter uses the observation of a native drop accepted into the level, with dimension-local placement and piston tracking; it does **not** give every material the same provenance guarantee as the oak/birch path. The fishing observer handles the live owner's accepted supported catch. This is not a complete material, perk or modpack compatibility catalog.
* **Profiles:** `/skillwork status` checks the ledger. `/skillwork levels`, `/skillwork level <skill>` and the five `/skillwork <skill>` commands report committed progression for the requesting player. The level display uses the upstream default Retro linear curve, not arbitrary custom server formulas.

## Persistence and scope

Explicit opt-in is required through `SKILLWORK_GATHERING_PREVIEW=1`. A dedicated test environment supplies `SKILLWORK_MARIADB_HOST`, `SKILLWORK_MARIADB_PORT`, `SKILLWORK_MARIADB_SCHEMA`, `SKILLWORK_MARIADB_CA`, `SKILLWORK_MARIADB_USER`, `SKILLWORK_MARIADB_PASSWORD` and a stable `SKILLWORK_WORLD` UUID. Use a separately provisioned world row and the [three-table InnoDB schema](schema.sql); no runtime DDL. Do not commit environment files or credentials. The Java build uses Gradle 9.2.1 with NeoForge ModDev and includes the unmodified MariaDB Connector/J 3.5.11 as a separate nested archive.

One fenced writer owns a database world; XP, receipt and revision commit together. Each credited block position can pay only once in its dimension and database world, independent of actor, process or time. This is a conservative rule, **not** regrowth parity. Unloaded/reloaded chunks do not qualify for the stronger timber path. If the bounded queue fills, the ledger is down or evidence is uncertain, ordinary gameplay continues without an unconfirmed award. There is no local fallback. Never repoint a world UUID to unrelated terrain or run competing database primaries.

The timber path was exercised on the official NeoForge GameTest server using real stock world generation, native Survival actions and a disposable TLS MariaDB. These were local test players, not signed-in players; cold installation in a production modpack, complete skill parity and production operations have not been verified. The scope here is NeoForge only. Fabric has its own module and feature set.
