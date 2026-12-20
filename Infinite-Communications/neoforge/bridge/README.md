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

## First start and upgrades

1. Back up the configuration and database. Stop the server, replace the previous Bridge JAR and start once to generate the configuration. Keep a single Bridge JAR in `mods/`.
2. Stop before editing. Set `serverId` to a distinct stable value such as `atm10` or `soulrend`. Use the same database and table prefix for participating servers. Keep the credentials in the server configuration and restrict access to it.
3. Enable `crossServer` for public network chat. Start each server and check the MySQL connection and table initialization in its log. Confirm that one server becomes primary. Check that both servers can send and receive a test message.
4. Assign LuckPerms nodes per role. Test staff controls with a permitted player and an ordinary account. Use the [verification guide](../../docs/Standalone-verifier.md) if one Discord application should handle linking for the network.

## Daily operation

- **Names and ranks.** Use `/nickname Zoë` with the active provider. Bridge honors FTB Essentials where installed. The chat template supplies the rank. Avoid adding a fixed copy of that rank to the nickname or running a second chat formatter.
- **Channel scope.** Global reaches the network. A server conversation reaches both participating servers. Private messages use real usernames. Test FTB team chat with both a teammate and an outsider before opening a new network.
- **Staff.** Check `/ic_history` before changing a punishment. Use `/ic_unmute` or `/ic_unban` with the account name. Ordinary player suggestions stay local. Authorized Bridge staff commands can resolve remote players.
- **Announcements.** In Chat, open Shield and the announcement editor. Choose the target servers, interval and Discord option. Preview and send a test to one server before scheduling network delivery. Discord receives plain text. See the [client limitation](../../CHANGELOG.md#known-limitation).

## Troubleshooting

| Symptom | First checks |
| --- | --- |
| Messages travel only one way | Compare server IDs, database name, prefix and cross-server settings. Check both server logs and the selected conversation. |
| Two copies of a rank | Confirm the sending server runs 1.6.8, inspect the nickname and LuckPerms prefix, and check for a second formatter. |
| Several Discord verification commands | Disable command registration on each Bridge bot when using the standalone verifier. Check that the verifier is running in the intended guild. |
| Incorrect player count | Check `botPresenceScope` on that bot's server and use `local` for a per-server count. |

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

Use the [loader build commands](../../README.md#building). Use the isolated MariaDB workflow in TESTING.md for integration tests.

## License

See COPYING.LESSER and COPYING for the LGPL and GPL license texts. Bundled libraries retain their own licenses. These include JDA, HikariCP, Jackson, OkHttp, Kotlin, Trove4j, and MySQL Connector/J.
