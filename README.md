<div align="center">

<a href="https://infinitegamingservers.com/"><img src="docs/assets/infinite-mark.png" width="120" alt="Infinite Gaming Servers"></a>

# Infinite Gaming Custom Mods

**Minecraft tools for a connected server network.**<br>
Network chat, playtime ranks, server moderation, rewards, travel, and skills. Maintained by **LastNahaj**.

[**Download**](#find-your-download) &nbsp;·&nbsp; [**Beta builds**](#beta-builds) &nbsp;·&nbsp; [**Explore the mods**](#mod-guides) &nbsp;·&nbsp; [**Player guides**](#player-guides) &nbsp;·&nbsp; [**Operator guide**](docs/OPERATIONS.md)

</div>

<a name="compatibility"></a>

## Find your download

**Infinite Communications** · [Bridge 1.6.8 + Chat 0.9.10](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/releases/tag/bridge-1.6.8-chat-0.9.10)

Put **Bridge** in the server’s `mods/` folder and **Chat** in the player’s client profile. Pick the row that matches the loader and Minecraft version; the pack names are shortcuts.

| Minecraft target | Server | Client |
| :--- | :--- | :--- |
| **Forge 1.20.1** · Java 17<br>Soulrend, Craft to Exile 2 | [Bridge JAR](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/releases/download/bridge-1.6.8-chat-0.9.10/infinite-communications-bridge-forge-1.20.1-1.6.8.jar) | [Chat JAR](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/releases/download/bridge-1.6.8-chat-0.9.10/infinite-communications-chat-forge-1.20.1-0.9.10.jar) |
| **NeoForge 1.21.1** · Java 21<br>All the Mods 10, Tensura: Sovereign Rebirth | [Bridge JAR](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/releases/download/bridge-1.6.8-chat-0.9.10/infinite-communications-bridge-neoforge-1.21.1-1.6.8.jar) | [Chat JAR](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/releases/download/bridge-1.6.8-chat-0.9.10/infinite-communications-chat-neoforge-1.21.1-0.9.10.jar) |
| **Fabric 1.21.1** · Java 21<br>Cobbleverse | [Bridge JAR](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/releases/download/bridge-1.6.8-chat-0.9.10/infinite-communications-bridge-fabric-1.21.1-1.6.8.jar) | [Chat JAR](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/releases/download/bridge-1.6.8-chat-0.9.10/infinite-communications-chat-fabric-1.21.1-0.9.10.jar) |
| **Forge 1.19.2** · Java 17<br>Other Forge 1.19.2 instances | [Bridge JAR](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/releases/download/bridge-1.6.8-chat-0.9.10/infinite-communications-bridge-forge-1.19.2-1.6.8.jar) | [Chat JAR](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/releases/download/bridge-1.6.8-chat-0.9.10/infinite-communications-chat-forge-1.19.2-0.9.10.jar) |

> [!NOTE]
> Fabric builds also require Fabric API.

**Other server tools**

| Project | Availability | Minecraft targets |
| :--- | :--- | :--- |
| [Infinite Progression](#infinite-progression) | [Beta builds](#beta-builds) · [GitHub Actions](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/actions/workflows/infinite-progression.yml) | Forge 1.20.1; Fabric and NeoForge 1.21.1 |
| [Infinite Prism](#infinite-prism) | [Beta builds](#beta-builds) | Forge 1.19.2 and 1.20.1; Fabric and NeoForge 1.21.1 |
| [ExcellentCrates native port](#excellentcrates-native-port) | Not yet released | Forge 1.19.2 and 1.20.1; Fabric and NeoForge 1.21.1 |
| [Network Votifier](#network-votifier) | [Beta builds](#beta-builds) | Forge 1.19.2 and 1.20.1; Fabric and NeoForge 1.21.1 |
| [Trailhome](#trailhome) | [Beta builds](#beta-builds) | Forge 1.19.2 and 1.20.1; Fabric and NeoForge 1.21.1 |
| [Skillwork](#skillwork) | [Beta builds](#beta-builds) | Forge 1.19.2 and 1.20.1; Fabric and NeoForge 1.21.1 |

> [!NOTE]
> The new native ports target dedicated modded servers with MariaDB for persistent network data. No proxy server is required. For unreleased ports, the descriptions and versions below outline the intended features and compatibility targets.

## Beta builds

**[Browse all beta builds, source packages, and checksums](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/tree/beta/server-mods/beta)**

Beta builds are server-side testing releases, separate from stable downloads. Match the Minecraft and loader versions listed below and test them on a separate server before deploying to your live network. The beta index lists the current JAR availability, requirements, and known limitations for each project.

| Project | Beta version | Minecraft / loader | Files |
| :--- | :--- | :--- | :--- |
| **Infinite Prism** | 1.0.0-beta | NeoForge 1.21.1 | [Browse](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/tree/beta/server-mods/beta/Prism) |
| **Infinite Progression** | 1.0.6-beta | NeoForge 1.21.1 | [Browse](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/tree/beta/server-mods/beta/Progression) |
| **Infinite Commerce** | 0.4.2-beta | NeoForge 1.21.1 | [Browse](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/tree/beta/server-mods/beta/Commerce) |
| **Infinite Holograms** | 0.2.0-beta / 0.1.0-beta (Forge) | NeoForge and Fabric 1.21.1; Forge 1.20.1 | [Browse](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/tree/beta/server-mods/beta/Holograms) |
| **Infinite Trailhome** | 0.1.0-beta | NeoForge and Fabric 1.21.1; Forge 1.20.1 | [Browse](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/tree/beta/server-mods/beta/Trailhome) |
| **Infinite Skillwork** | 0.1.0-beta | NeoForge and Fabric 1.21.1; Forge 1.20.1 | [Browse](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/tree/beta/server-mods/beta/Skillwork) |
| **Infinite Network Votifier** | 0.1.1-beta | NeoForge and Fabric 1.21.1; Forge 1.20.1 | [Browse](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/tree/beta/server-mods/beta/Network-Votifier) |

> [!IMPORTANT]
> Beta builds are not production-approved. Some features remain disabled or require further in-game verification. Read the project-specific beta notes before installing.

## Mod guides

### Infinite Bridge

**Server** · Connects Minecraft and Discord for network chat, account verification, reports, and staff moderation.

[Install Bridge](Infinite-Communications/docs/Install.md) · [Configure the server](Infinite-Communications/neoforge/bridge/README.md) · [Commands and permissions](docs/OPERATIONS.md#infinite-bridge)

### Infinite Chat

**Client** · Adds chat tabs, Rooms, themes, server selection, and staff tools. The server’s Bridge controls access to staff features.

[Player controls](Infinite-Communications/neoforge/chat/README.md) · [Rooms and ChatPlus](docs/OPERATIONS.md#infinite-chat)

### Infinite Progression

**Server** · Tracks qualifying playtime and promotes players along a LuckPerms track. An optional resource pack styles the rank book without a client mod.

[Install and roll back](InfiniteProgression/INSTALLATION.md) · [Commands and configuration](InfiniteProgression/README.md)

<p align="center">
  <a href="InfiniteProgression/reference/previews/overview.png"><img src="InfiniteProgression/reference/previews/overview.png" width="560" alt="Infinite Progression rank overview with the graphite frame and rank navigation"></a><br>
  <sub>Infinite Progression rank guide · <a href="InfiniteProgression/reference/previews/rank_details.png">Rank details</a> · <a href="InfiniteProgression/reference/previews/rank_journey.png">Rank roadmap</a></sub>
</p>

### Infinite Prism

**Server** · Native port of Prism 4.5 with integrated ClearLag, targeting full audit, inspection, rollback and restore functionality with claim protection and MariaDB-backed history.

[Mod guide and compatibility](Infinite-Prism/README.md) · [ClearLag and existing implementation reference](docs/Prism.md)

### ExcellentCrates native port

**Server** · A native mod port of ExcellentCrates for configurable reward crates, virtual and physical keys, opening animations, reward pools, milestones, and opening limits.

### Network Votifier

**Server** · Network-wide vote rewards for Minecraft server listings, with centralized vote intake, persistent delivery across individual modded servers, and crate-key reward integration.

### Trailhome

**Server** · A native mod port of HuskHomes for homes, warps, spawn locations, and player teleport requests.

### Skillwork

**Server** · A native mod port of mcMMO focused on non-combat skill progression, gathering, crafting-related skills, and their associated abilities. Combat experience and combat skill perks are excluded.

## Player guides

- **Chat:** Open the [client guide](Infinite-Communications/neoforge/chat/README.md) for Rooms, tabs, themes, and keyboard controls.
- **Ranks:** Use `/rank` for your progress and `/ranks` for the rank list. See [Progression commands](InfiniteProgression/README.md#player-commands) for the longer aliases and claim benefits.
- **Discord verification:** If enabled on your server, run `/ic_verify` in Minecraft and redeem the code with `/verify` in Discord.

## Verification

A passing build confirms packaging, not in-game behavior. The [separate-server release checklist](docs/RELEASE-VERIFICATION.md) covers the claim, rollback, and rank checks required before Prism or Progression is released.

| Project | Evidence to check before installing |
| :--- | :--- |
| **Communications** | [Bridge 1.6.8 / Chat 0.9.10 release](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/releases/tag/bridge-1.6.8-chat-0.9.10) · [SHA-256 manifest](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/releases/download/bridge-1.6.8-chat-0.9.10/SHA256SUMS.txt) · [Release test scope and known limitations](Infinite-Communications/CHANGELOG.md#verification-for-bridge-168-with-chat-0910) |
| **Progression** | [CI runs](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/actions/workflows/infinite-progression.yml) · [Dedicated-server and client test notes](InfiniteProgression/TESTING.md). Match the test notes to the build you’re installing. |
| **Prism** | [Test build results](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/actions/runs/50666018445) · [Port guide](Infinite-Prism/README.md) · [Existing implementation reference](docs/Prism.md). Test builds do not establish full Prism parity or production-safe rollback. |

[Forge 1.20.1 ChatPlus integration](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/releases/download/bridge-1.6.8-chat-0.9.10/infinite-communications-chatplus-forge-1.20.1-1.0.2.jar) and the [standalone Discord verifier](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/releases/download/bridge-1.6.8-chat-0.9.10/infinite-communications-verifier-1.6.2.jar) are optional separate downloads.

> [!IMPORTANT]
> Players without Chat have reported seeing raw announcement formatting codes. Use plain text for important announcements to mixed clients until you verify what players receive. [Known limitation](Infinite-Communications/CHANGELOG.md#known-limitation)

<a name="repository-map"></a>
<a name="luckperms-and-operator-access"></a>

## Maintainers

| Project | Source folder |
| :--- | :--- |
| **Communications** (Bridge and Chat) | [`Infinite-Communications/`](Infinite-Communications/) |
| **Progression** | [`InfiniteProgression/`](InfiniteProgression/) |
| **Prism** | [`Infinite-Prism/`](Infinite-Prism/) |

[Build entry points](docs/OPERATIONS.md#repository-map) · [LuckPerms and operator access](docs/OPERATIONS.md#luckperms-and-operator-access) · [Release checklist](docs/OPERATIONS.md#release-checklist)

Copyright © 2026 Infinite Gaming Servers for original work. Project-specific and third-party licenses still apply.
