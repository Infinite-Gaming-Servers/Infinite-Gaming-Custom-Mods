<div align="center">

<a href="https://infinitegamingservers.com/"><img src="../docs/assets/infinite-mark.png" width="120" alt="Infinite Gaming Servers"></a>

# Infinite Prism

**Server-side auditing, rollback, and entity cleanup for modded Minecraft.**<br>
Maintained by **LastNahaj** for Infinite Gaming Servers.

[**Features**](#features) &nbsp;·&nbsp; [**Compatibility**](#compatibility) &nbsp;·&nbsp; [**Database**](#database) &nbsp;·&nbsp; [**ClearLag**](#clearlag) &nbsp;·&nbsp; [**All mods**](../README.md#mod-guides)

</div>

Infinite Prism brings the functionality of [Prism](https://github.com/prism/prism) 4.5 to native Minecraft mod loaders and incorporates IGS ClearLag into the same server-side mod. The goal is full plugin-to-mod feature parity, with native support for modded worlds, claim protection, and MariaDB-backed auditing.

## Features

The following describes the intended scope of the full port.

| Feature | Purpose |
| :--- | :--- |
| **Audit history** | Record supported player, block, inventory, entity, and world activity with attribution and location. |
| **Inspection and lookup** | Inspect block history and search by player, action, position, dimension, and time. |
| **Rollback and restore** | Preview and reverse supported changes, then restore them when needed without overwriting unrelated later activity. |
| **Claim protection** | Respect supported claim systems and staff permissions when investigating or changing protected areas. |
| **MariaDB** | Persist audit records and support historical lookups and safe migration of compatible Prism data. |
| **Integrated ClearLag** | Manage eligible dropped items and mobs with configurable schedules, exclusions, and administrative controls. |

## Compatibility

| Minecraft target | Loader | Java |
| :--- | :--- | :--- |
| **1.19.2** | Forge | 17 |
| **1.20.1** | Forge | 17 |
| **1.21.1** | NeoForge | 21 |
| **1.21.1** | Fabric (with Fabric API) | 21 |

Designed for dedicated servers. No client mod, Bukkit/Paper plugin runtime, or proxy is required. The table lists the intended release targets.

## Database

MariaDB is the production database for Infinite Prism. The design keeps audit records associated with their server, world, and dimension and supports persistent history across restarts.

- Use a dedicated database identity with the minimum required privileges.
- Use verified TLS for remote database connections.
- Retain consistent database and world backups before attempting migrations or restoration.
- Never treat a legacy audit journal or an upstream Prism database as directly interchangeable without a validated migration.

## ClearLag

ClearLag is built into Infinite Prism rather than requiring a separate cleanup mod. It is designed around configurable dropped-item and mob filters, cleanup previews, scheduling, and exclusions for protected or valuable entities and items. Automatic cleanup and mob removal are opt-in.

See the [existing ClearLag command and configuration reference](../docs/Prism.md#clearlag).

## Documentation

- [Existing implementation and operator reference](../docs/Prism.md): commands, permissions, claim providers, and cleanup configuration for the existing test implementation.
- [Release verification](../docs/RELEASE-VERIFICATION.md): checks required before a supported production release.

> [!IMPORTANT]
> The full native port is not yet released. Existing source and test builds do not establish complete Prism 4.5 parity or production-safe rollback and restore.

## Source layout

| Target | Source |
| :--- | :--- |
| Fabric 1.21.1 | [Fabric](Fabric/Infinite-Prism/1.21.1/) |
| NeoForge 1.21.1 | [NeoForge](NeoForge/Infinite-Prism/1.21.1/) |
| Forge 1.20.1 | [Forge 1.20.1](Forge/Infinite-Prism/1.20.1/) |
| Forge 1.19.2 | [Forge 1.19.2](Forge/Infinite-Prism/1.19.2/) |

Common code: [shared](shared/Infinite-Prism/). Contributor build tasks are documented in the [developer build reference](../docs/Prism.md#build).

## Credits and licensing

Infinite Prism is a native port of [Prism](https://github.com/prism/prism), with integrated Infinite Gaming Servers ClearLag functionality. Credit belongs to the respective upstream authors; original IGS work and upstream components retain their applicable licenses. This project is not an official upstream Prism release.

Copyright © 2026 Infinite Gaming Servers for original work.
