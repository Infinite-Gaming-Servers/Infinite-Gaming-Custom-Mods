<div align="center">

<a href="https://infinitegamingservers.com/"><img src="docs/assets/infinite-mark.png" width="120" alt="Infinite Gaming Servers"></a>

# Infinite Gaming Custom Mods

**Network chat, playtime ranks, and server moderation for Minecraft.**<br>
Maintained by **LastNahaj** for Infinite Gaming Servers.

[**Find your download**](#find-your-download) · [**Player guides**](#player-guides) · [**Operator docs**](docs/OPERATIONS.md) · [**Verification**](#verification)

</div>

<a name="compatibility"></a>

## Find your download

Match the **Minecraft version and mod loader** of the server or client you’re installing on. The server names below are shortcuts, not substitutes for checking the instance version.

| Minecraft target | Bridge · server | Chat · client | Progression · server | Prism · server |
| :--- | :--- | :--- | :--- | :--- |
| **Forge 1.20.1** · Java 17<br>Soulrend, Craft to Exile 2 | [Bridge JAR](https://github.com/lastnahaj/Infinite-Gaming-Custom-Mods/releases/download/bridge-1.6.8-chat-0.9.10/infinite-communications-bridge-forge-1.20.1-1.6.8.jar) | [Chat JAR](https://github.com/lastnahaj/Infinite-Gaming-Custom-Mods/releases/download/bridge-1.6.8-chat-0.9.10/infinite-communications-chat-forge-1.20.1-0.9.10.jar) | [CI build](#infinite-progression) | [Build from source](#infinite-prism) |
| **NeoForge 1.21.1** · Java 21<br>All the Mods 10, Tensura: Sovereign Rebirth | [Bridge JAR](https://github.com/lastnahaj/Infinite-Gaming-Custom-Mods/releases/download/bridge-1.6.8-chat-0.9.10/infinite-communications-bridge-neoforge-1.21.1-1.6.8.jar) | [Chat JAR](https://github.com/lastnahaj/Infinite-Gaming-Custom-Mods/releases/download/bridge-1.6.8-chat-0.9.10/infinite-communications-chat-neoforge-1.21.1-0.9.10.jar) | [CI build](#infinite-progression) | [Build from source](#infinite-prism) |
| **Fabric 1.21.1** · Java 21<br>Cobbleverse | [Bridge JAR](https://github.com/lastnahaj/Infinite-Gaming-Custom-Mods/releases/download/bridge-1.6.8-chat-0.9.10/infinite-communications-bridge-fabric-1.21.1-1.6.8.jar) | [Chat JAR](https://github.com/lastnahaj/Infinite-Gaming-Custom-Mods/releases/download/bridge-1.6.8-chat-0.9.10/infinite-communications-chat-fabric-1.21.1-0.9.10.jar) | [CI build](#infinite-progression) | [Build from source](#infinite-prism) |
| **Forge 1.19.2** · Java 17<br>Other Forge 1.19.2 instances | [Bridge JAR](https://github.com/lastnahaj/Infinite-Gaming-Custom-Mods/releases/download/bridge-1.6.8-chat-0.9.10/infinite-communications-bridge-forge-1.19.2-1.6.8.jar) | [Chat JAR](https://github.com/lastnahaj/Infinite-Gaming-Custom-Mods/releases/download/bridge-1.6.8-chat-0.9.10/infinite-communications-chat-forge-1.19.2-0.9.10.jar) | Not targeted | [Build from source](#infinite-prism) |

> [!NOTE]
> This repository is private. Sign in with a GitHub account that has access before downloading. Fabric targets also require Fabric API. Chat is the client interface; Bridge is installed on the server, not in the player’s mod folder.

**Released JAR** means a tagged GitHub Release has a downloadable JAR for this target. **CI build** means a temporary Actions artifact, not a tagged release. **Build from source** means there is a build target, but no tagged download here.

## Mod guides

### Infinite Bridge

Connects Minecraft servers and Discord for network chat, account verification, player reports, and moderation. Install Bridge on each participating server.

[Installation and network setup](Infinite-Communications/docs/Install.md) · [Server configuration](Infinite-Communications/neoforge/bridge/README.md) · [Commands and permissions](docs/OPERATIONS.md#infinite-bridge)

### Infinite Chat

Adds chat tabs, Rooms, themes, server selection, and staff tools to the Minecraft client. Bridge controls staff access on the server.

[Client controls and settings](Infinite-Communications/neoforge/chat/README.md) · [Rooms and ChatPlus notes](docs/OPERATIONS.md#infinite-chat)

### Infinite Progression

Tracks qualifying playtime and promotes players through a LuckPerms track. The optional resource pack styles the vanilla rank book without a client mod.

[CI builds](https://github.com/lastnahaj/Infinite-Gaming-Custom-Mods/actions/workflows/infinite-progression.yml) · [Install and roll back](InfiniteProgression/INSTALLATION.md) · [Commands and configuration](InfiniteProgression/README.md)

<details>
<summary><strong>Preview: the rank guide</strong></summary>

<img src="InfiniteProgression/reference/previews/overview.png" width="720" alt="Infinite Progression rank guide overview with the graphite frame and rank navigation">

</details>

### Infinite Prism

Records supported block changes, previews claim-aware rollbacks, and provides configurable item and mob cleanup. Automatic cleanup and mob removal are off by default.

[Build and install](docs/Prism.md#build) · [Claim checks, rollback, and cleanup filters](docs/Prism.md) · [Operator quick start](docs/OPERATIONS.md#infinite-prism)

## Player guides

- **Chat:** Open the [client guide](Infinite-Communications/neoforge/chat/README.md) for Rooms, tabs, themes, and keyboard controls.
- **Ranks:** Use `/rank` for your progress and `/ranks` for the rank list. See [Progression commands](InfiniteProgression/README.md#player-commands) for the longer aliases and claim benefits.
- **Discord verification:** If enabled on your server, run `/ic_verify` in Minecraft and redeem the code with `/verify` in Discord.

## Verification

| Project | Evidence to check before installing |
| :--- | :--- |
| **Communications** | [Bridge 1.6.8 / Chat 0.9.10 release](https://github.com/lastnahaj/Infinite-Gaming-Custom-Mods/releases/tag/bridge-1.6.8-chat-0.9.10) · [SHA-256 manifest](https://github.com/lastnahaj/Infinite-Gaming-Custom-Mods/releases/download/bridge-1.6.8-chat-0.9.10/SHA256SUMS.txt) · [Local test scope and known limitations](Infinite-Communications/CHANGELOG.md#verification-for-bridge-168-with-chat-0910) |
| **Progression** | [CI runs](https://github.com/lastnahaj/Infinite-Gaming-Custom-Mods/actions/workflows/infinite-progression.yml) · [Dedicated-server and client test notes](InfiniteProgression/TESTING.md). Match the test notes to the build you’re installing. |
| **Prism** | [Build and operator guide](docs/Prism.md). The loader targets do not by themselves establish claim-provider compatibility on a particular modpack. Preview before applying. |

[Forge 1.20.1 ChatPlus integration](https://github.com/lastnahaj/Infinite-Gaming-Custom-Mods/releases/download/bridge-1.6.8-chat-0.9.10/infinite-communications-chatplus-forge-1.20.1-1.0.2.jar) and the [standalone Discord verifier](https://github.com/lastnahaj/Infinite-Gaming-Custom-Mods/releases/download/bridge-1.6.8-chat-0.9.10/infinite-communications-verifier-1.6.2.jar) are optional separate downloads.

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
