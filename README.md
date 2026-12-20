<div align="center">

<img src="InfiniteProgression/resourcepack/assets/infinite_progression/textures/gui/branding/igs_emblem.png" width="92" alt="Infinite Gaming Servers">

# Infinite Gaming Custom Mods

**Minecraft server and client tools for Infinite Gaming Servers**<br>
Maintained by **LastNahaj**

[Bridge](#infinite-bridge) &nbsp;·&nbsp; [Chat](#infinite-chat) &nbsp;·&nbsp; [Progression](#infinite-progression) &nbsp;·&nbsp; [Prism](#infinite-prism)

[**Downloads**](https://github.com/lastnahaj/Infinite-Gaming-Custom-Mods/releases) &nbsp; / &nbsp; [**Compatibility**](#compatibility) &nbsp; / &nbsp; [**LuckPerms**](#luckperms-and-operator-access) &nbsp; / &nbsp; [**Builds**](#repository-map)

</div>

## Choose a mod

| Mod | Install on | What it does | Guide |
| :--- | :---: | :--- | :--- |
| **[Infinite Bridge](#infinite-bridge)** | Server | Links Minecraft servers and Discord. Handles verification, network chat, reports and punishments. | [Server setup](Infinite-Communications/neoforge/bridge/README.md) |
| **[Infinite Chat](#infinite-chat)** | Client | Adds conversation tabs, Rooms, themes, server selection and staff tools. | [Player controls](Infinite-Communications/neoforge/chat/README.md) |
| **[Infinite Progression](#infinite-progression)** | Server | Tracks playtime and promotes players along a LuckPerms track. | [Rank setup](InfiniteProgression/INSTALLATION.md) |
| **[Infinite Prism](#infinite-prism)** | Server | Records block changes, previews rollbacks and cleans up eligible items and mobs. | [Operator guide](docs/Prism.md) |

> [!TIP]
> **Setting up network chat?** [Download Bridge 1.6.8 and Chat 0.9.10](https://github.com/lastnahaj/Infinite-Gaming-Custom-Mods/releases/tag/bridge-1.6.8-chat-0.9.10). The filenames use **Infinite Communications**. Put Bridge in each server’s `mods/` folder and Chat in each player’s client profile. Match the loader and Minecraft version on each side.

## Compatibility

| Loader | Minecraft | Java | Bridge | Chat | Progression | Prism |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| NeoForge | 1.21.1 | 21 | Yes | Yes | Yes | Yes |
| Fabric | 1.21.1 | 21 | Yes | Yes | Yes | Yes |
| Forge | 1.20.1 | 17 | Yes | Yes | Yes | Yes |
| Forge | 1.19.2 | 17 | Yes | Yes | — | Yes |

These are the targets in this repository. A dash means there is no build target. Fabric installations need Fabric API. Check each project’s guide for loader versions and dependencies.

## Infinite Bridge

**Server setup** · [Installation](Infinite-Communications/docs/Install.md) · [Discord verification](Infinite-Communications/docs/Standalone-verifier.md) · [Change history](Infinite-Communications/CHANGELOG.md)

1. Start once to generate `config/infinite-communications-bridge.toml`, then stop the server before editing. Back up existing configuration and data before upgrading.
2. Give each server a unique `serverId`. For network chat, use the same MySQL database and table prefix, then enable `crossServer`. Keep credentials outside Git.
3. Restart and check the database connection. Send a message in each direction with `/chat global`, then switch back with `/chat local`.
4. For one Discord verification command across the network, run the standalone verifier once and set `verifyCommandEnabled = false` on each Bridge bot.

<details>
<summary><strong>Player commands and Discord settings</strong></summary>

| Action | How to use it |
| --- | --- |
| Join Discord | Set `inviteUrl` on the server. Players run `/discord`. |
| Link an account | Request a code with `/ic_verify` in Minecraft and redeem it with `/verify` in Discord. |
| Show the local player count | Set `botPresenceScope` to `local` on the corresponding server. |
| Change a display name | Use `/nickname Zoë`. FTB Essentials supplies the nickname when installed. Use the real username in commands. |
| Message or report a player | Use `/msg Alex Hello` or `/report Alex <reason>`. Report availability depends on server settings. |

</details>

## Infinite Chat

**Client setup** · [Controls and settings](Infinite-Communications/neoforge/chat/README.md) · [ChatPlus integration](Infinite-Communications/forge/chatplus)

- Open Minecraft chat. Select a tab, or use **Ctrl+Tab** to cycle. Use the **…** menu to search conversations.
- Choose the **globe** in classic chat or **Servers** in Rooms to talk to another server. Both servers can read that conversation. Choose **Private** for one player or **Team** for your FTB team.
- Open **Settings → Themes** to customize the interface. **Settings → Tabs** restores Global and Staff, which start hidden. Bridge controls staff access.
- Open **Shield** to review reports, check punishment history or manage announcements, depending on your [permissions](#luckperms-and-operator-access).

<details>
<summary><strong>Rooms, ChatPlus and announcement formatting</strong></summary>

Rooms keeps separate drafts and shows unread counts. For Forge 1.20.1 packs using ChatPlus 2.8.1 through 2.x, install the optional ChatPlus integration alongside Chat. ChatPlus keeps its standard screen and **Alt+R** opens Rooms.

The announcement editor previews MiniMessage gradients. Discord receives plain text. Some players without Chat have reported raw formatting codes. [Check the known limitation](Infinite-Communications/CHANGELOG.md#known-limitation) before scheduling a formatted announcement.

</details>

## Infinite Progression

[**Progression builds**](https://github.com/lastnahaj/Infinite-Gaming-Custom-Mods/actions/workflows/infinite-progression.yml) · [Track and network configuration](InfiniteProgression/INSTALLATION.md) · [Commands and changes](InfiniteProgression/README.md) · [Testing](InfiniteProgression/TESTING.md)

Open a successful workflow run and download the artifact for your loader. Extract the archive and install the server JAR alongside LuckPerms. Set the rank order and thresholds under `config/infinite_progression/`. For shared playtime, configure `network.json` with a stable source ID for each backend. The optional resource pack styles the book guide.

| Who | First steps |
| --- | --- |
| Player | Use `/rank` for progress, `/ranks` for milestones and `/progression benefits` for supported claim limits. If an alias conflicts, use `/progression rank` or `/progression ranks`. |
| Operator | Keep `dryRun` enabled. Run `/infiniteprogression validate`, then `/infiniteprogression inspect Alex` with Alex online. Confirm the expected group before setting `dryRun` to `false` and running `/infiniteprogression reload`. |

## Infinite Prism

[**Build Prism**](docs/Prism.md#build) · [All commands, safety checks and cleanup filters](docs/Prism.md)

Install Prism on the dedicated server. If replacing ICL, remove its JAR to avoid overlapping cleanup jobs. Automatic cleanup and mob removal start disabled. Configure `config/infinite-prism-clearlag.properties`.

| Task | Start here | Effect |
| --- | --- | --- |
| Check claims | `/prism claims` | Checks protection at your current position. |
| Investigate damage | `/prism lookup 25 60 Alex` | Shows Alex’s recent block changes within 25 blocks along each axis over the last hour. |
| Plan a rollback | `/prism rollback preview 25 60 Alex` | Stages candidates for two minutes without editing blocks. |
| Check cleanup | `/clearlag preview` | Counts eligible loaded entities without removing them. |

> [!WARNING]
> Review the [rollback and cleanup guide](docs/Prism.md#example-investigation) before confirming changes. Ordinary rollback skips claims. Cancelling cleanup cannot recover removed entities.

## LuckPerms and operator access

| Mod | What to grant |
| --- | --- |
| **Bridge** | Assign the individual nodes below to existing LuckPerms groups. Ordinary chat and verification need no staff node. |
| **Chat** | Uses Bridge’s server checks. There are no separate client nodes. Revealing a tab grants no privileges. |
| **Progression** | LuckPerms supplies tracks and groups. Player commands need no extra node. `/infiniteprogression` administration requires Minecraft level **3**. |
| **Prism** | [Native LuckPerms nodes](docs/Prism.md#luckperms) for lookup, claims, rollback, restore, claimed-area edits and ClearLag. Minecraft levels 3 and 4 are the fallback. |

### Bridge permissions

When using Bridge’s built-in defaults, staff actions require Minecraft level **2**, administration requires **3**, and verification bypass defaults to **off**. A configured permission provider can override player defaults.

| Staff action | Full LuckPerms node |
| :--- | :--- |
| Staff channel and `/sc` | `infinite_communications_bridge.chat.staff` |
| Review and handle reports when enabled | `infinite_communications_bridge.chat.reports` |
| Punishment history and `/ic_history` | `infinite_communications_bridge.command.history` |
| Warn with `/ic_warn` | `infinite_communications_bridge.command.warn` |
| `/ic_mute`, `/ic_tempmute`, `/ic_unmute` | `infinite_communications_bridge.command.mute` |
| `/ic_ban`, `/ic_tempban`, `/ic_unban` | `infinite_communications_bridge.command.ban` |
| Slow mode, lock, unlock, pins and chat rule exemption | `infinite_communications_bridge.chat.moderate` |
| Manage announcements | `infinite_communications_bridge.chat.announcements` |
| Manage word filters | `infinite_communications_bridge.chat.filter` |
| Manage channels | `infinite_communications_bridge.chat.channels.manage` |
| Create and end polls | `infinite_communications_bridge.chat.polls` |
| Mention everyone | `infinite_communications_bridge.chat.mention.everyone` |
| Unlink accounts with `/ic_unlink` | `infinite_communications_bridge.command.unlink` |
| `/ic_bridge` administration and `/ic_trigger` settings | `infinite_communications_bridge.command.admin` |
| Exempt a player from Discord verification | `infinite_communications_bridge.verification.bypass` |

> [!IMPORTANT]
> Report access alone cannot mute or ban. Grant the corresponding action separately. Keep verification bypass restricted. Minecraft operator levels affect other commands across the server.

<details>
<summary><strong>Copyable LuckPerms examples for an existing moderator group</strong></summary>

Replace `moderator` and `Alex` with your group and test account. Run each line separately in game as an authorized LuckPerms administrator. Omit the leading slash in the server console.

**Review reports and history**

```text
/lp group moderator permission set infinite_communications_bridge.chat.staff true
/lp group moderator permission set infinite_communications_bridge.chat.reports true
/lp group moderator permission set infinite_communications_bridge.command.history true
```

**Allow muting and unmuting if the role requires it**

```text
/lp group moderator permission set infinite_communications_bridge.command.mute true
```

**Verify the effective permission, then remove the group grant if needed**

```text
/lp user Alex permission check infinite_communications_bridge.command.mute
/lp group moderator permission unset infinite_communications_bridge.command.mute
```

Check again after removing a grant. A parent group or direct assignment can still provide access. Test with a non-operator in the intended server context.

</details>

## Repository map

| Project | Source and build entry point |
| --- | --- |
| Bridge and Chat | [Infinite-Communications](Infinite-Communications/README.md#building) contains the NeoForge, Fabric and Forge wrappers, shared branding and optional integrations. |
| Progression | [InfiniteProgression](InfiniteProgression/README.md#build-and-verify) builds NeoForge from its project root and Forge and Fabric from subprojects. |
| Prism | [Root Gradle project](settings.gradle) with [Fabric](Fabric/Infinite-Prism/1.21.1/), [NeoForge](NeoForge/Infinite-Prism/1.21.1/), [Forge 1.19.2](Forge/Infinite-Prism/1.19.2/), [Forge 1.20.1](Forge/Infinite-Prism/1.20.1/) and [shared code](shared/Infinite-Prism/). See [build tasks](docs/Prism.md#build). |

<details>
<summary><strong>Adding a new target or updating a release</strong></summary>

Use the existing project wrapper for each mod. For new loader-first projects, place targets under `<Loader>/<Mod>/<Minecraft version>/`, cross-loader code under `shared/<Mod>/`, and loader-specific shared code under `<Loader>/<Mod>/shared/`.

Update the compatibility table, commands, defaults and permission reference with the code. Keep server and client downloads separate. Include the loader, Minecraft version and mod version in each filename. Preserve project licenses and credits.

</details>

<p align="center"><a href="#infinite-gaming-custom-mods">Back to top</a></p>
