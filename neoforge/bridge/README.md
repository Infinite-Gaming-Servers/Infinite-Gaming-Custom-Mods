# Infinite Communications Bridge

Bridge links Minecraft servers through a shared MySQL database. It relays public and private chat, protects staff and private team channels, and supplies network moderation, reports, announcements, and account verification.

## Install

| Loader | Minecraft | Java |
| --- | --- | --- |
| Fabric | 1.21.1 | 21 |
| NeoForge | 1.21.1 | 21 |
| Forge | 1.20.1 | 17 |
| Forge | 1.19.2 | 17 |

Install the matching Bridge JAR in the server's mods directory. Install the matching Infinite Communications Chat JAR on clients that want tabs, Rooms, and the staff interface.

Set a unique server ID for each server in config/infinite-communications-bridge.toml. For network features, point all servers at the same MySQL database and table prefix. Enable crossServer in the chat section. Set botPresenceScope to local for Discord bots that should count only players on their own server. Set inviteUrl in the Discord section to expose your invite through /discord.

Bridge applies schema migrations at startup. Back up the database and allow ALTER when upgrading. Keep the current table prefix so existing links, messages, and moderation records remain available.

## Commands and permissions

| Command | Purpose | LuckPerms permission where required |
| --- | --- | --- |
| /ic_verify | Request a verification code | |
| /discord | Open the configured Discord invite | |
| /nickname | Set a display nickname | Existing nickname provider rules apply where installed |
| /msg <username> <message> | Send a private message | |
| /sc <message> | Send staff chat | infinite_communications_bridge.chat.staff |
| /ic_ban, /ic_tempban, /ic_unban | Manage network bans | infinite_communications_bridge.command.ban |
| /ic_mute, /ic_tempmute, /ic_unmute | Manage network mutes | infinite_communications_bridge.command.mute |
| /ic_warn | Warn a player | infinite_communications_bridge.command.warn |
| /ic_history | Read punishment history | infinite_communications_bridge.command.history |
| /ic_unlink | Remove an account link | infinite_communications_bridge.command.unlink |
| /ic_bridge status, /ic_bridge reloadlang | Diagnose Bridge or reload language overrides | infinite_communications_bridge.command.admin |
| /channel | List, join, or manage chat channels | infinite_communications_bridge.chat.channels.manage for network management |
| /report | Report a player | Report availability depends on server configuration |

Staff menus enforce server-side permissions. Grant only the necessary nodes. Nicknames are display labels. Use real Minecraft usernames for command arguments and private conversation targeting.

Bridge can use LuckPerms prefixes and suffixes, including MiniMessage styling. Keep one chat formatter in charge of a given chat path to avoid duplicate decoration.

## Discord verification

Run one dedicated verifier against the same database to let players redeem valid codes independently of the Minecraft servers. Set verifyCommandEnabled to false on each Bridge bot and leave the standalone verifier's command enabled in its configured guild. See the [standalone verifier setup](../../docs/Standalone-verifier.md).

Public chat can relay to Discord. Staff and private team chat use their separate delivery rules. A user's Discord account link and their Minecraft nickname are independent.

## Development

Use the Gradle wrapper for the matching loader project. Build with ./gradlew build on Unix or .\gradlew.bat build on Windows. Use the isolated MariaDB workflow in TESTING.md for integration tests.

## License

See COPYING.LESSER and COPYING for the LGPL and GPL license texts. Bundled libraries retain their own licenses. These include JDA, HikariCP, Jackson, OkHttp, Kotlin, Trove4j, and MySQL Connector/J.
