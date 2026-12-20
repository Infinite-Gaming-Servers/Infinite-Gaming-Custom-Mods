# Infinite Communications changes

## Bridge

| Version | What changed | What to do |
| --- | --- | --- |
| 1.6.8 | Public chat removes matching rank text from a decorated nickname before applying the styled LuckPerms rank. This also covers cross-server and server-targeted messages. | Update every sending server. Keep existing nickname, database and client settings. |
| 1.6.7 | Discord webhook names and the fallback bot format handle repeated rank labels. The real account still supplies the avatar. | Update all relays, including servers eligible to become primary. |
| 1.6.6 | Starting snapshot in the imported history, covering Fabric, NeoForge and both Forge targets. | See the [server guide](neoforge/bridge/README.md) for network and verification setup. |

For example, if LuckPerms supplies `⚙ Developer |` and FTB Essentials returns `⚙ Developer | Zoë`, players see **⚙ Developer | Zoë** once. A message containing the word “Developer” stays intact. Use the real username for commands.

## Chat

| Version | What changed | What to do |
| --- | --- | --- |
| 0.9.10 | Applies the Global and Staff visibility defaults once to existing installs. | Restore either tab in Settings → Tabs. Future launches respect the selection. |
| 0.9.9 | Keeps classic chat clear of the hotbar and offhand slot. Hides Global and Staff by default. | On narrow windows the composer and tabs move above the hotbar. |
| 0.9.8 | Sizes the classic chat input to its contents. | Long input scrolls once the available width is used. |
| 0.9.7 | Starting client snapshot in the imported history. | See the [player guide](neoforge/chat/README.md) for Rooms, themes and staff controls. |

## Verification for Bridge 1.6.8 with Chat 0.9.10

- Built all four Bridge targets. Verified the running server and client JARs against the packaged files. All 22 focused NeoForge tests passed.
- Joined four dedicated servers on a local MariaDB network and inspected all four client screens. Three rounds of four senders and four recipients passed all 48 checks without a suffix. The rounds covered plain nicknames, FTB nicknames containing the full rank, and a repeated text prefix across all loaders.
- Verified gradient endpoints and sender identities, local message click targets, unchanged body text and four server-to-server conversations. FTB Essentials supplied nicknames on NeoForge 1.21.1 and Forge 1.20.1. Fabric 1.21.1 and Forge 1.19.2 used Bridge nicknames.
- Checked Discord formatting with a local webhook receiver and fallback formatter. Live Discord, full modpacks and optional add-ons were outside this test run.

## Known limitation

Players without Chat have reported visible formatting codes in announcements. The editor preview alone cannot verify what these players receive. Until this path is verified, use plain text for important announcements on mixed clients. When reporting an example, include the saved text, Bridge version, loader and a screenshot. Omit tokens and database credentials.
