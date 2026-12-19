# Infinite Communications

Minecraft communication tools for Infinite Gaming Servers, maintained by LastNahaj.

[Download individual JARs](https://github.com/lastnahaj/Infinite-Communications/releases/latest) · [Installation](docs/Install.md) · [Standalone verifier](docs/Standalone-verifier.md)

**Bridge 1.6.6** runs on the server. It handles cross-server chat, Discord integration, shared moderation, verification and announcements. Scheduled and manual announcements retain in-game formatting and send plain text to Discord.

**Chat 0.9.10** runs on the client. It provides tabs, Rooms, a server selector, themes and staff tools. Choose a JAR for each side that matches the Minecraft version and loader.

| Loader | Minecraft | Java | Source |
| --- | --- | --- | --- |
| NeoForge | 1.21.1 | 21 | [Bridge](neoforge/bridge) and [Chat](neoforge/chat) |
| Fabric | 1.21.1 | 21 | [Fabric project](fabric) |
| Forge | 1.20.1 | 17 | [Forge project](forge) |
| Forge | 1.19.2 | 17 | [TechRevolution backport](forge/TECHREVOLUTION.md) |

## Building

Clone the complete repository. The Fabric and Forge clients share the branding files in neoforge/chat/branding. Run the commands below from the indicated directory. On Windows use .\gradlew.bat in place of ./gradlew.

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
