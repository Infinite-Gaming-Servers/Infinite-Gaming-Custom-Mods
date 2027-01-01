<a name="top"></a>
<div align="center">

<a href="https://infinitegamingservers.com/"><img src="docs/assets/infinite-mark.png" width="256" alt="Infinite Gaming Servers"></a>

# Infinite Gaming Custom Mods

**Our network. Our tools. Our community.**

Native Minecraft utilities built for Infinite Gaming Servers.

<p>
<a href="#stable-release"><img src="docs/assets/badges/stable-downloads.png" alt="Stable downloads" width="150" height="28"></a> &nbsp;
<a href="#beta-builds"><img src="docs/assets/badges/explore-beta.png" alt="Explore beta" width="111" height="28"></a> &nbsp;
<a href="#documentation"><img src="docs/assets/badges/documentation.png" alt="Documentation" width="130" height="28"></a>
</p>

<strong>11 project repositories</strong> &nbsp;·&nbsp; <strong>3 mod loaders</strong> &nbsp;·&nbsp; <strong>Verified beta checkpoints</strong>

<sub>[Website](https://infinitegamingservers.com/) &nbsp; / &nbsp; [Installation &amp; verification](#installation-and-verification) &nbsp; / &nbsp; [GitHub organization](https://github.com/Infinite-Gaming-Servers)</sub>

</div>

---

> [!NOTE]
> **Repository access:** the Communications release and this directory are public. The project repositories, source, guides and beta files are restricted to authorized organization members. Infinite Essentials includes the former standalone travel module; its source is currently checkpointed in the historical repository.

<a name="find-your-download"></a>

## Stable release

<table>
<tr>
<td colspan="2" valign="top">
<sub><strong>NETWORK COMMUNICATION</strong></sub>
<h3><a href="https://github.com/Infinite-Gaming-Servers/Infinite-Communications">Infinite Communications</a> &nbsp; <img src="docs/assets/badges/stable.png" alt="STABLE" width="56" height="20"></h3>
<p>Connect Minecraft servers and Discord into one community. Cross-server chat, account verification, moderation, announcements and an optional dedicated client chat experience.</p>
<p><a href="https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/releases/tag/bridge-1.6.8-chat-0.9.10"><strong>Public release</strong></a> &nbsp;·&nbsp; <a href="https://github.com/Infinite-Gaming-Servers/Infinite-Communications/blob/main/GUIDE.md"><strong>Setup &amp; usage guide</strong></a> &nbsp;·&nbsp; <a href="https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/releases/download/bridge-1.6.8-chat-0.9.10/SHA256SUMS.txt">SHA-256 checksums</a></p>
</td>
</tr>
<tr>
<td width="50%" valign="top">
<a name="infinite-bridge"></a>
<h4>Infinite Bridge</h4>
<img src="docs/assets/badges/server-1.6.8.png" alt="SERVER 1.6.8" width="96" height="20">
<br>
Discord relay, network chat, account verification and moderation.
</td>
<td width="50%" valign="top">
<a name="infinite-chat"></a>
<h4>Infinite Chat</h4>
<img src="docs/assets/badges/client-0.9.10.png" alt="CLIENT 0.9.10" width="100" height="20">
<br>
Conversation tabs, Rooms, themes and server selection.
</td>
</tr>
</table>

<a name="compatibility"></a>
<a name="download-by-minecraft-version"></a>

<details open>
<summary><strong>Download by Minecraft version</strong></summary>

Choose Bridge for the server and Chat for the optional client interface.


| Minecraft | Loader | Java | Server | Client |
| :---: | :--- | :---: | :---: | :---: |
| `1.21.1` | **NeoForge** | 21 | [Bridge](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/releases/download/bridge-1.6.8-chat-0.9.10/infinite-communications-bridge-neoforge-1.21.1-1.6.8.jar) | [Chat](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/releases/download/bridge-1.6.8-chat-0.9.10/infinite-communications-chat-neoforge-1.21.1-0.9.10.jar) |
| `1.21.1` | **Fabric** | 21 | [Bridge](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/releases/download/bridge-1.6.8-chat-0.9.10/infinite-communications-bridge-fabric-1.21.1-1.6.8.jar) | [Chat](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/releases/download/bridge-1.6.8-chat-0.9.10/infinite-communications-chat-fabric-1.21.1-0.9.10.jar) |
| `1.20.1` | **Forge** | 17 | [Bridge](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/releases/download/bridge-1.6.8-chat-0.9.10/infinite-communications-bridge-forge-1.20.1-1.6.8.jar) | [Chat](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/releases/download/bridge-1.6.8-chat-0.9.10/infinite-communications-chat-forge-1.20.1-0.9.10.jar) |
| `1.19.2` | **Forge** | 17 | [Bridge](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/releases/download/bridge-1.6.8-chat-0.9.10/infinite-communications-bridge-forge-1.19.2-1.6.8.jar) | [Chat](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/releases/download/bridge-1.6.8-chat-0.9.10/infinite-communications-chat-forge-1.19.2-0.9.10.jar) |

</details>

<details>
<summary><strong>Optional integrations and requirements</strong></summary>

- **Fabric:** requires Fabric API and a compatible Fabric Loader.
- **ChatPlus:** [Forge 1.20.1 compatibility add-on](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/releases/download/bridge-1.6.8-chat-0.9.10/infinite-communications-chatplus-forge-1.20.1-1.0.2.jar) for existing ChatPlus users.
- **Discord verification:** [Standalone verifier 1.6.2](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/releases/download/bridge-1.6.8-chat-0.9.10/infinite-communications-verifier-1.6.2.jar) provides a shared Discord verification process.

Use the matching JAR for each side of the connection. See the [installation guide](https://github.com/Infinite-Gaming-Servers/Infinite-Communications/blob/main/docs/Install.md) for configuration and version requirements.

</details>

<details>
<summary><strong>How Infinite Communications connects a network</strong></summary>

```mermaid
flowchart TB
    P["Minecraft player<br/>Optional Infinite Chat"]
    A["Minecraft server A<br/>Infinite Bridge"]
    B["Minecraft server B<br/>Infinite Bridge"]
    DB[("Shared network database")]
    D["Discord"]
    P --> A
    A <--> DB
    B <--> DB
    D <-->|Configured relay| A
    classDef infinite fill:#981b2e,stroke:#d94b5f,color:#ffffff
    class A,B infinite
```

*Conceptual deployment:* each participating server runs its own matching Bridge build with a shared database and table prefix. The configured Discord relay's primary selection depends on network configuration. Chat is optional for players. See the [complete Communications guide](https://github.com/Infinite-Gaming-Servers/Infinite-Communications/blob/main/GUIDE.md) for setup and known limitations.

</details>

---

<a name="mod-guides"></a>

[**Engineering architecture & development conventions**](docs/ARCHITECTURE.md)

## Beta builds

<p><img src="docs/assets/badges/beta-catalog.png" alt="BETA CATALOG" width="97" height="20"> &nbsp; <img src="docs/assets/badges/server-side.png" alt="SERVER-SIDE" width="87" height="20"> &nbsp; <img src="docs/assets/badges/org-access.png" alt="ORG ACCESS" width="86" height="20"></p>

Seven projects, each built for a different part of the network. Select the current beta for exact downloads, or the usage guide to learn how to install and configure each mod.[^client]

> [!IMPORTANT]
> **Server testing only.** Each usage guide documents the supported features and outstanding acceptance tests. Keep unverified gameplay effects disabled.

### Current beta candidates

**December 31, 2026** · Select the loader-specific beta or private engineering checkpoint. New work uses Minecraft-independent common modules and narrow loader bridges; status distinguishes actual artifacts from source-only work. Larger existing artifacts include verified split-download instructions.

| Project | Version | Loader | Downloads |
| :--- | :---: | :--- | :--- |
| [**Infinite Prism**](https://github.com/Infinite-Gaming-Servers/Infinite-Prism) | `1.0.0` | NeoForge | [Current beta](https://github.com/Infinite-Gaming-Servers/Infinite-Prism/tree/main/beta/current) |
| [**Infinite Progression**](https://github.com/Infinite-Gaming-Servers/Infinite-Progression) | `1.0.8` | NeoForge 21.1.248+ · Forge · Fabric | [Current beta](https://github.com/Infinite-Gaming-Servers/Infinite-Progression/tree/main/beta/current) |
| [**Infinite Commerce**](https://github.com/Infinite-Gaming-Servers/Infinite-Commerce) | `0.4.7` | NeoForge | [Current beta](https://github.com/Infinite-Gaming-Servers/Infinite-Commerce/tree/main/beta/current) |
| [**Infinite Holograms**](https://github.com/Infinite-Gaming-Servers/Infinite-Holograms) | `0.2.2` candidate | NeoForge · Forge · Fabric | [Forge/Fabric qualification](https://github.com/Infinite-Gaming-Servers/Infinite-Holograms/tree/cd3b402c2c7fffba2c221238153ef29e7164338e/candidates/permissions-0.2.2/crossloader) |
| **Infinite Essentials** | `0.1.7` unified development checkpoint | NeoForge · Forge · Fabric | [Unified source checkpoint](https://github.com/Infinite-Gaming-Servers/Infinite-Trailhome/tree/76453540582dafb9a9a58f85a84415e2132d1130/historical/infinite-essentials-unified-0.1.7) |
| [**Infinite Skillwork**](https://github.com/Infinite-Gaming-Servers/Infinite-Skillwork) | `0.1.3` | NeoForge · Forge · Fabric | [Current beta](https://github.com/Infinite-Gaming-Servers/Infinite-Skillwork/tree/main/beta/current) |
| [**Infinite Network Votifier**](https://github.com/Infinite-Gaming-Servers/Infinite-Network-Votifier) | `0.1.3` | NeoForge · Forge · Fabric | [Current beta](https://github.com/Infinite-Gaming-Servers/Infinite-Network-Votifier/tree/main/beta/current) |

> [!IMPORTANT]
> Earlier exact NeoForge candidate set passed ten joint startup/persistence/shutdown cycles. Newer candidates have individual receipts: universal Progression 1.0.8 compiled on .248/.250/.264/.268 with 5,640 detached checks; Forge/Fabric Progression and Skillwork exact candidate sums are in their repos. Full new dedicated-server and authenticated-player acceptance remains outstanding. No unverified effect should be enabled in production.

<details>
<summary><strong>Historical beta downloads</strong></summary>

The following badges retain the original published beta files for reference. They are not the current candidate set.

<table>
<tr>
<td width="50%" valign="top">
<sub><strong>ADMINISTRATION</strong></sub>
<a name="infinite-prism"></a>
<h3><a href="https://github.com/Infinite-Gaming-Servers/Infinite-Prism">Infinite Prism</a></h3>
<p>Audit activity, inspect claims and review rollback candidates, with integrated ClearLag.</p>
<p><a href="https://github.com/Infinite-Gaming-Servers/Infinite-Prism/blob/main/beta/Infinite-Prism-NeoForge-1.21.1-1.0.0-beta.jar"><img src="docs/assets/badges/neoforge-1.0.0.png" alt="NeoForge 1.0.0" width="106" height="20"></a></p>
<p><a href="https://github.com/Infinite-Gaming-Servers/Infinite-Prism/blob/main/GUIDE.md"><strong>Setup &amp; usage</strong></a> <sub>&nbsp; / &nbsp; <a href="https://github.com/Infinite-Gaming-Servers/Infinite-Prism/tree/main/beta">Files</a> &nbsp; / &nbsp; <a href="https://github.com/Infinite-Gaming-Servers/Infinite-Prism/blob/main/beta/SHA256SUMS">Checksums</a></sub></p>
</td>
<td width="50%" valign="top">
<sub><strong>RANKS &amp; PROGRESSION</strong></sub>
<a name="infinite-progression"></a>
<h3><a href="https://github.com/Infinite-Gaming-Servers/Infinite-Progression">Infinite Progression</a></h3>
<p>Connect playtime milestones to LuckPerms ranks and player benefits.</p>
<p><a href="https://github.com/Infinite-Gaming-Servers/Infinite-Progression/blob/main/beta/Infinite-Progression-NeoForge-1.21.1-1.0.6-beta.jar"><img src="docs/assets/badges/neoforge-1.0.6.png" alt="NeoForge 1.0.6" width="106" height="20"></a></p>
<p><a href="https://github.com/Infinite-Gaming-Servers/Infinite-Progression/blob/main/GUIDE.md"><strong>Setup &amp; usage</strong></a> <sub>&nbsp; / &nbsp; <a href="https://github.com/Infinite-Gaming-Servers/Infinite-Progression/tree/main/beta">Files</a> &nbsp; / &nbsp; <a href="https://github.com/Infinite-Gaming-Servers/Infinite-Progression/blob/main/beta/SHA256SUMS">Checksums</a></sub></p>
</td>
</tr>
<tr>
<td width="50%" valign="top">
<sub><strong>ECONOMY</strong></sub>
<a name="excellentcrates-native-port"></a>
<a name="infinite-commerce"></a>
<h3><a href="https://github.com/Infinite-Gaming-Servers/Infinite-Commerce">Infinite Commerce</a></h3>
<p>Native currency ledger, shop and auction catalogs, crate previews and receipts.</p>
<p><a href="https://github.com/Infinite-Gaming-Servers/Infinite-Commerce/blob/main/beta/Infinite-Commerce-NeoForge-1.21.1-0.4.2-beta.jar"><img src="docs/assets/badges/neoforge-0.4.2.png" alt="NeoForge 0.4.2" width="109" height="20"></a></p>
<p><a href="https://github.com/Infinite-Gaming-Servers/Infinite-Commerce/blob/main/GUIDE.md"><strong>Setup &amp; usage</strong></a> <sub>&nbsp; / &nbsp; <a href="https://github.com/Infinite-Gaming-Servers/Infinite-Commerce/tree/main/beta">Files</a> &nbsp; / &nbsp; <a href="https://github.com/Infinite-Gaming-Servers/Infinite-Commerce/blob/main/beta/SHA256SUMS">Checksums</a></sub></p>
</td>
<td width="50%" valign="top">
<sub><strong>WORLD PRESENTATION</strong></sub>
<a name="infinite-holograms"></a>
<h3><a href="https://github.com/Infinite-Gaming-Servers/Infinite-Holograms">Infinite Holograms</a></h3>
<p>Create native text, item and block displays, with animation on supported loaders.</p>
<p><a href="https://github.com/Infinite-Gaming-Servers/Infinite-Holograms/blob/main/beta/Infinite-Holograms-NeoForge-1.21.1-0.2.0-beta.jar"><img src="docs/assets/badges/neoforge-0.2.0.png" alt="NeoForge 0.2.0" width="109" height="20"></a> <a href="https://github.com/Infinite-Gaming-Servers/Infinite-Holograms/blob/main/beta/Infinite-Holograms-Forge-1.20.1-0.1.0-beta.jar"><img src="docs/assets/badges/forge-0.1.0.png" alt="Forge 0.1.0" width="84" height="20"></a> <a href="https://github.com/Infinite-Gaming-Servers/Infinite-Holograms/blob/main/beta/Infinite-Holograms-Fabric-1.21.1-0.2.0-beta.jar"><img src="docs/assets/badges/fabric-0.2.0.png" alt="Fabric 0.2.0" width="90" height="20"></a></p>
<p><a href="https://github.com/Infinite-Gaming-Servers/Infinite-Holograms/blob/main/GUIDE.md"><strong>Setup &amp; usage</strong></a> <sub>&nbsp; / &nbsp; <a href="https://github.com/Infinite-Gaming-Servers/Infinite-Holograms/tree/main/beta">Files</a> &nbsp; / &nbsp; <a href="https://github.com/Infinite-Gaming-Servers/Infinite-Holograms/blob/main/beta/SHA256SUMS">Checksums</a></sub></p>
</td>
</tr>
<tr>
<td width="50%" valign="top">
<sub><strong>SERVER UTILITIES</strong></sub>
<a name="trailhome"></a>
<a name="essentials"></a>
<h3>Infinite Essentials</h3>
<p>Unified server commands, homes, warps, spawn, RTP, teleport requests and utility features. The former standalone travel module is integrated into Essentials, not a separate install.</p>
<p><a href="https://github.com/Infinite-Gaming-Servers/Infinite-Trailhome/tree/76453540582dafb9a9a58f85a84415e2132d1130/historical/infinite-essentials-unified-0.1.7"><strong>Unified source checkpoint (historical repository)</strong></a></p>
</td>
<td width="50%" valign="top">
<sub><strong>PLAYER SKILLS</strong></sub>
<a name="skillwork"></a>
<h3><a href="https://github.com/Infinite-Gaming-Servers/Infinite-Skillwork">Infinite Skillwork</a></h3>
<p>Track eligible gameplay actions and build non-combat skill progression.</p>
<p><a href="https://github.com/Infinite-Gaming-Servers/Infinite-Skillwork/blob/main/beta/Infinite-Skillwork-NeoForge-1.21.1-0.1.0-beta.jar"><img src="docs/assets/badges/neoforge-0.1.0.png" alt="NeoForge 0.1.0" width="106" height="20"></a> <a href="https://github.com/Infinite-Gaming-Servers/Infinite-Skillwork/blob/main/beta/Infinite-Skillwork-Forge-1.20.1-0.1.0-beta.jar"><img src="docs/assets/badges/forge-0.1.0.png" alt="Forge 0.1.0" width="84" height="20"></a> <a href="https://github.com/Infinite-Gaming-Servers/Infinite-Skillwork/blob/main/beta/Infinite-Skillwork-Fabric-1.21.1-0.1.0-beta.jar"><img src="docs/assets/badges/fabric-0.1.0.png" alt="Fabric 0.1.0" width="87" height="20"></a></p>
<p><a href="https://github.com/Infinite-Gaming-Servers/Infinite-Skillwork/blob/main/GUIDE.md"><strong>Setup &amp; usage</strong></a> <sub>&nbsp; / &nbsp; <a href="https://github.com/Infinite-Gaming-Servers/Infinite-Skillwork/tree/main/beta">Files</a> &nbsp; / &nbsp; <a href="https://github.com/Infinite-Gaming-Servers/Infinite-Skillwork/blob/main/beta/SHA256SUMS">Checksums</a></sub></p>
</td>
</tr>
<tr>
<td colspan="2" valign="top">
<sub><strong>VOTING</strong></sub>
<a name="network-votifier"></a>
<h3><a href="https://github.com/Infinite-Gaming-Servers/Infinite-Network-Votifier">Infinite Network Votifier</a></h3>
<p>Authenticate vote intake, keep durable vote receipts and prevent duplicate processing.</p>
<p><a href="https://github.com/Infinite-Gaming-Servers/Infinite-Network-Votifier/blob/main/beta/Infinite-Network-Votifier-NeoForge-1.21.1-0.1.1-beta.jar"><img src="docs/assets/badges/neoforge-0.1.1.png" alt="NeoForge 0.1.1" width="102" height="20"></a> <a href="https://github.com/Infinite-Gaming-Servers/Infinite-Network-Votifier/blob/main/beta/Infinite-Network-Votifier-Forge-1.20.1-0.1.1-beta.jar"><img src="docs/assets/badges/forge-0.1.1.png" alt="Forge 0.1.1" width="81" height="20"></a> <a href="https://github.com/Infinite-Gaming-Servers/Infinite-Network-Votifier/blob/main/beta/Infinite-Network-Votifier-Fabric-1.21.1-0.1.1-beta.jar"><img src="docs/assets/badges/fabric-0.1.1.png" alt="Fabric 0.1.1" width="84" height="20"></a></p>
<p><a href="https://github.com/Infinite-Gaming-Servers/Infinite-Network-Votifier/blob/main/GUIDE.md"><strong>Setup &amp; usage</strong></a> <sub>&nbsp; / &nbsp; <a href="https://github.com/Infinite-Gaming-Servers/Infinite-Network-Votifier/tree/main/beta">Files</a> &nbsp; / &nbsp; <a href="https://github.com/Infinite-Gaming-Servers/Infinite-Network-Votifier/blob/main/beta/SHA256SUMS">Checksums</a></sub></p>
</td>
</tr>
</table>

<div align="center">

<sub><strong>Loader targets:</strong> NeoForge 1.21.1 · Forge 1.20.1 · Fabric 1.21.1</sub><br>
<sub>Loader badges in this archive link to the original published beta JARs.</sub>

</div>

</details>

---

## Development roadmap

<kbd>PROJECT STATUS</kbd> &nbsp; <kbd>ORGANIZATION ACCESS</kbd>

The factory-based shared architecture is the standard for current and future IGS projects. Common logic is Minecraft-independent, loader-specific bridges remain thin, and the exact supported versions are qualified separately. The development notes below are private to authorized organization members. They do not replace the published downloads.

**December 30 engineering update:** Independently verified development checkpoints include Progression observational catalog factory, Skillwork actual lifecycle QA packaging, Commerce full mapped semantic witness compilation and isolated JDBC, Prism actual disposable starts with final acceptance held, Holograms native owner-session preview compilation, Enchanting durable one-use admission validation, BlueMap complete CC publisher source-entry parity and held dynamic rendering, and Communications reproducible actual Bridge Gradle/Shadow packaging and native logging ABI. These are scoped source, mapped-compile and isolated test results, not full gameplay acceptance. Published downloads remain unchanged.

**January 1 engineering handoff:** Current technical handoffs and verified source/artifact receipts are consolidated in each individual repository's status or handoff documentation. Only separately qualified published downloads are releases; isolated native tests do not imply complete authenticated gameplay or production deployment.

**December 31 engineering update:** Normal-version installable candidates are now being qualified against actual isolated dedicated servers, not just detached tests. Infinite Holograms passed native text, item and block display commands, animation, restart persistence and clean shutdown across all five reviewed targets and four private normal JARs. Essentials normal artifacts passed startup and shutdown on all five reviewed loader versions, including one separate ATM11 competing-command-owner test. Bridge and Prism paired actual native startup passed on all five reviewed loader targets; Prism also completed its four private physical binaries. Votifier actual native startup passed on all five targets; Commerce legacy definitions and Enchanting legacy registry integration passed scoped native tests. Other loader and feature-specific verification continues. Authenticated multiplayer and full modpack acceptance remain separate; no public downloads were replaced.

| Project | Current priority | Development |
| :--- | :--- | :--- |
| **Infinite Communications** | Normal Bridge 1.6.13 all five exact Prism 1.0.4 paired native stages and three controls passed; four reproducible normal artifacts, exact 1.0.3 compatibility retained. Authenticated gameplay, restricted Chat source and physical repo upload remain held. | [Status](https://github.com/Infinite-Gaming-Servers/Infinite-Communications/blob/main/docs/DEVELOPMENT-STATUS.md) |
| **Infinite Commerce** | Legacy native shop/reward definitions, Forge/Fabric host/serialization, and ATM11 normal native virtual ledger host and command checks passed. Closed native inventory and durable-journal checks passed; normal ATM11 r4 read-only auction browse/filter/detail fresh native startup passed; explicit isolated r2→r3 migration/rollback and r3→r4 offline+native tests passed. Production migration, authenticated economic effects and binary transfer remain held. | [Status](https://github.com/Infinite-Gaming-Servers/Infinite-Commerce/blob/main/docs/DEVELOPMENT-STATUS.md) |
| **Infinite Prism** | Normal 1.0.4 four private artifacts verified; all five exact loader versions passed two-boot isolated rollback and persistence fixtures. Read-only claim-provider observations passed mapped tests; authenticated player actions and installed claim-provider authority remain held. | [Status](https://github.com/Infinite-Gaming-Servers/Infinite-Prism/blob/main/docs/DEVELOPMENT-STATUS.md) |
| **Infinite Progression** | Real configured operational write lifecycle and isolated persisted scoped LuckPerms promotion tested. 1.0.9 superseded for durable fence restoration; corrected 1.0.10 builds and isolated provider fixture passed; four private normal artifacts verified, final runtime matrix pending. | [Status](https://github.com/Infinite-Gaming-Servers/Infinite-Progression/blob/main/docs/DEVELOPMENT-STATUS.md) |
| **Infinite Essentials** | Four normal 0.1.13 physical private JARs, native startup and /hat compatibility verified across all five reviewed loader versions. All four ordinary 0.1.14 packages reproducible, 114 detached package groups passed; five ATM11 registry-dependent checks and native qualification held. Authenticated gameplay/full pack integration pending. | [Status (historical repository)](https://github.com/Infinite-Gaming-Servers/Infinite-Trailhome/blob/main/docs/DEVELOPMENT-STATUS.md) |
| **Infinite Holograms** | Four normal 0.2.2 private artifacts consolidated and byte-verified; all five exact loader targets have prior actual two-boot display, animation, persistence and cleanup receipts. Scoped Monarch 0.2.3 normal builds reproduced across four loader variants with 41,307 detached tests; native isolation held before Java. Authenticated permission, client render, migration and full pack remain pending. | [Status](https://github.com/Infinite-Gaming-Servers/Infinite-Holograms/blob/main/docs/DEVELOPMENT-STATUS.md) |
| **Infinite Skillwork** | Four normal 0.1.33 private JARs; actual normal Forge/Fabric native start with claim providers, six-profession registration and persisted state. All five review targets passed normal native starts. Normal 0.1.35 four private JARs verified; all five reviewed native provider starts and persistence checks passed. Existing noncombat skill rules preserved; authenticated gameplay and actual rewards pending. | [Status](https://github.com/Infinite-Gaming-Servers/Infinite-Skillwork/blob/main/docs/DEVELOPMENT-STATUS.md) |
| **Infinite Network Votifier** | Normal 0.1.5 all five actual native starts verified with configured local listener, absence-safe receipt check and clean shutdown. Genuine isolated signed votes/receipt tests passed; defensive receipt ownership fixes passed 189 checks. Physical repository transfer and actual authorized reward dispatch pending. | [Status](https://github.com/Infinite-Gaming-Servers/Infinite-Network-Votifier/blob/main/docs/DEVELOPMENT-STATUS.md) |
| [**Infinite Enchanting**](https://github.com/Infinite-Gaming-Servers/InfiniteEnchanting) | Three normal private Forge/NeoForge physical JARs; actual legacy, ATM11 and Forge full/absent provider native starts, registry and genuine transformed HNN hooks passed. Fabric provider closure unavailable; ATM11 upstream loot-index and matching-client/gameplay/public licensing remain held. | [Status](https://github.com/Infinite-Gaming-Servers/InfiniteEnchanting/blob/main/docs/DEVELOPMENT-STATUS.md) |
| [**Infinite BlueMap Compatibility**](https://github.com/Infinite-Gaming-Servers/Infinite-BlueMap-Compatibility) | Genuine 5.7 static CC:Tweaked and Advanced Peripherals housing mesh validation, 420 covered states and zero missing triangles; optional ATM11 static CC compatibility confirmed. Genuine animation metadata/cache and timeline corrections passed source/package checks; derivative retained as native-held recovery only. Dynamic rendering, installed pack and client/browser pixels remain pending. | [Research](https://github.com/Infinite-Gaming-Servers/Infinite-BlueMap-Compatibility/blob/main/README.md) |
| [**Infinite Axiom compatibility**](https://github.com/Infinite-Gaming-Servers/Infinite-Axiom) | Private cross-loader helper and compatibility research; not a complete editor release | [Status](https://github.com/Infinite-Gaming-Servers/Infinite-Axiom/blob/main/docs/DEVELOPMENT-STATUS.md) |

<details>
<summary><strong>Research and future projects</strong></summary>

- **Server-side custom content:** research into shared resource-pack, native inventory and display presentation techniques for existing IGS projects.

These are research/design directions, not downloadable builds.

</details>

---

## Release and testing status

The public Communications release remains available. Seven private beta projects are maintained separately for controlled server testing, with three additional specialist development projects. Current downloads, candidate checkpoints and research remain distinct.

<details open>
<summary><strong>Current release readiness</strong></summary>

- [x] Eight core project repositories and usage guides; three specialist development repositories.
- [x] Seventeen current beta artifacts with SHA-256 manifests; fifteen previous builds retained.
- [x] Ten joint isolated NeoForge startup/persistence/shutdown cycles for the earlier exact seven-mod candidate set.
- [x] Updated Forge and Fabric utility candidates passed detached builds and regression checks.
- [x] Actual native startup/shutdown of selected normal Forge, Fabric and NeoForge candidates.
- [ ] Complete native integration acceptance of all exact new builds.
- [ ] Authenticated player, modpack and feature-specific acceptance for the current beta candidates.
- [ ] Production release qualification for the beta projects.

See each project's **Setup &amp; usage** guide for the exact tested behavior, required dependencies and features still held. Production acceptance is not inferred from a successful server startup.

<sub>In-game screenshots will be added after genuine client captures are verified. No simulated gameplay or placeholder images are used.</sub>

</details>

---

## Installation and verification

For a fresh installation or upgrade, choose your exact Minecraft and loader version before downloading anything.

| Minecraft | Loader used for beta testing | Java |
| :---: | :--- | :---: |
| `1.21.1` | NeoForge 21.1.248 (historical), .250/.268 (current selected tests) | 21 |
| `1.20.1` | Forge 47.4.26 | 17 |
| `1.21.1` | Fabric Loader 0.19.5 + Fabric API | 21 |
| `26.1.2` | NeoForge 26.1.2.130 (ATM11 target) | 25 |

Prism and Progression require LuckPerms on their current NeoForge beta targets. The [individual usage guides](#beta-builds) describe the tested dependencies for each mod.

<details>
<summary><strong>Installation walkthrough</strong></summary>

1. **Prepare:** stop the isolated server and back up its world, configuration and any mod databases.
2. **Choose:** use the correct JAR from the associated download link, not the source archive.
3. **Verify:** check its checksum and the server's Java version.
4. **Install:** place the JAR in the server's `mods/` folder. Infinite Chat is the separate optional Communications client component.
5. **Test:** start the isolated instance and follow the project's guide before enabling real gameplay effects.

</details>

<details>
<summary><strong>Verify a downloaded file (Linux / Windows)</strong></summary>

Replace `downloaded-file.jar` with the actual file name. Compare the complete resulting hash to that project's published SHA-256 list.

**Linux**

```bash
java -version
sha256sum ./downloaded-file.jar
```

**Windows PowerShell**

```powershell
java -version
Get-FileHash .\downloaded-file.jar -Algorithm SHA256
```

<sub>Checksums confirm artifact identity, not production gameplay acceptance.</sub>

</details>

<details>
<summary><strong>Server acceptance checklist</strong></summary>

Use this checklist for a disposable test instance, not the live network.

- [ ] Match Minecraft, loader, Java and all required dependencies.
- [ ] Verify the exact artifact against the published checksum.
- [ ] Confirm server startup and clean restart without errors.
- [ ] Check permissions, configuration reload and actual authorized gameplay as applicable.
- [ ] Verify persistence, backup and rollback procedures.
- [ ] Verify disabled/held features remain off until independently accepted.

</details>

---

<a name="player-guides"></a>
<a name="repository-map"></a>
<a name="luckperms-and-operator-access"></a>

## Documentation

<table>
<tr>
<td width="50%" valign="top">
<h3>Player resources</h3>
<ul>
<li><a href="https://github.com/Infinite-Gaming-Servers/Infinite-Communications/blob/main/GUIDE.md">Communications setup, usage and verification</a></li>
<li><a href="https://github.com/Infinite-Gaming-Servers/Infinite-Communications/blob/main/neoforge/chat/README.md">Chat controls and Rooms</a></li>
<li><a href="https://github.com/Infinite-Gaming-Servers/Infinite-Progression/blob/main/GUIDE.md">Ranks, playtime and benefits</a></li>
</ul>
</td>
<td width="50%" valign="top">
<h3>Server administration</h3>
<ul>
<li><a href="https://github.com/Infinite-Gaming-Servers/Infinite-Communications/blob/main/docs/hub-reference/OPERATIONS.md">Network operations</a></li>
<li><a href="https://github.com/Infinite-Gaming-Servers/Infinite-Communications/blob/main/docs/hub-reference/RELEASE-VERIFICATION.md">Release verification checklist</a></li>
<li><a href="https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/releases">Public release archive</a></li>
</ul>
</td>
</tr>
</table>

<details>
<summary><strong>Repository organization and legacy links</strong></summary>

Each guide is maintained alongside its corresponding mod. Project source, build instructions and beta artifacts are maintained independently under the [Infinite-Gaming-Servers organization](https://github.com/Infinite-Gaming-Servers). This public directory preserves existing stable download links and historical commits.

- [Legacy beta directory redirect](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/tree/beta/server-mods/beta)
- [Public release archive](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/releases)

</details>

---

<div align="center">

<a href="#top"><img src="docs/assets/infinite-mark.png" width="96" alt="Infinite Gaming Servers"></a>

**INFINITE GAMING SERVERS**

Maintained by **LastNahaj** &nbsp; · &nbsp; [Infinite Gaming](https://infinitegamingservers.com/)

<sub>Copyright © 2026 Infinite Gaming Servers for original work. Project-specific and third-party licenses apply.</sub>

[Back to top](#top)

</div>

[^client]: No additional Infinite client mod is required for these betas. Clients must still match their server's normal Minecraft, loader and modpack requirements; real-client acceptance remains separate.
