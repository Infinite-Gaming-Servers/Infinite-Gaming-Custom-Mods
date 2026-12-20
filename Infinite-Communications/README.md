# Infinite Communications

Minecraft communication tools for Infinite Gaming Servers, maintained by LastNahaj.

[Download individual JARs](https://github.com/lastnahaj/Infinite-Gaming-Custom-Mods/releases/tag/bridge-1.6.8-chat-0.9.10) · [Installation](docs/Install.md) · [Standalone verifier](docs/Standalone-verifier.md)

**Bridge 1.6.8** runs on the server. It handles cross-server chat, Discord integration, shared moderation, verification and announcements. Discord receives plain-text announcements. See the [known limitation](CHANGELOG.md#known-limitation) for players without Chat.

**Chat 0.9.10** runs on the client. It provides tabs, Rooms, a server selector, themes and staff tools. Choose a JAR for each side that matches the Minecraft version and loader.

| Loader | Minecraft | Java | Source |
| --- | --- | --- | --- |
| NeoForge | 1.21.1 | 21 | [Bridge](neoforge/bridge) and [Chat](neoforge/chat) |
| Fabric | 1.21.1 | 21 | [Fabric project](fabric) |
| Forge | 1.20.1 | 17 | [Forge project](forge) |
| Forge | 1.19.2 | 17 | [TechRevolution backport](forge/TECHREVOLUTION.md) |

## First deployment

1. [Download the release](https://github.com/lastnahaj/Infinite-Gaming-Custom-Mods/releases/tag/bridge-1.6.8-chat-0.9.10) and compare the chosen JARs with `SHA256SUMS.txt`. On Windows use `Get-FileHash .\filename.jar -Algorithm SHA256`. On Linux run `sha256sum --ignore-missing -c SHA256SUMS.txt` in the downloads folder.
2. Install one Bridge per server using the [server guide](neoforge/bridge/README.md). Fabric requires Fabric API and Fabric Loader 0.19.5 or newer. Choose the loader that matches the server, even if the other servers run different loaders.
3. Install Chat on clients that use the [chat interface](neoforge/chat/README.md). Keep both sides on compatible releases. Players who already have Chat 0.9.10 can keep it for this Bridge upgrade.
4. Follow the [upgrade checklist](docs/Install.md) and [change history](CHANGELOG.md). Use the same table prefix across your network. Keep test networks on a different database.

## Optional downloads

| Tool | Where it runs | When to use it |
| --- | --- | --- |
| [Standalone verifier 1.6.2](docs/Standalone-verifier.md) | One Java 21 process per network | Give the guild one Discord `/verify` command for all linked servers. |
| [ChatPlus integration 1.0.2](forge/chatplus) | Forge 1.20.1 client | Keep ChatPlus 2.8.1 or newer within 2.x for regular chat and open Rooms with a separate key. Requires Infinite Communications Chat. |

## Building

Clone the complete repository and start in `Infinite-Communications/`. The Fabric and Forge clients share the branding files in neoforge/chat/branding. Run the commands below from the indicated directory. On Windows use .\gradlew.bat in place of ./gradlew.

| Directory | Command |
| --- | --- |
| neoforge/bridge | `./gradlew shadowJar` |
| neoforge/chat | `./gradlew build` |
| fabric | `./gradlew :bridge:remapJar :chat:remapJar` |
| forge | `./gradlew :bridge:build :chat:build` |
| forge, Minecraft 1.19.2 | `./gradlew -PtechRevolution :bridge:build :chat:build` |

Use the production artifacts in each module's build/libs, or build119/libs for Forge 1.19.2. The optional standalone verifier builds with `./gradlew verifierJar` in neoforge/bridge. Build the optional Forge 1.20.1 ChatPlus add-on with `./gradlew :chatplus:build` in forge.

## Testing and licensing

Follow the [Bridge testing guide](neoforge/bridge/TESTING.md) with isolated test data. Keep tokens and database credentials outside Git.

Bridge carries the [LGPL license](neoforge/bridge/COPYING.LESSER) and [GPL text](neoforge/bridge/COPYING). Chat is subject to its [own license](neoforge/chat/LICENSE). See [Chat credits](neoforge/chat/README.md) for third-party artwork and fonts.
