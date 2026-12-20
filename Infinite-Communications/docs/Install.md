# Infinite Communications by LastNahaj

[Download the individual Bridge and Chat JARs](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/releases/tag/bridge-1.6.8-chat-0.9.10) matching your Minecraft version and loader. Use Java 21 for Minecraft 1.21.1 and Java 17 for 1.20.1 or 1.19.2.

1. Stop the server and replace the old Bridge JAR in its mods folder with the matching Bridge JAR. Update all servers eligible to become primary.
2. Replace the old Chat JAR in the client or modpack mods folder with the matching Chat JAR. Keep your existing loader dependencies and configuration.
3. Restart and check the logs for the database connection. For a new server, use a unique serverId, the network database and table prefix, and enable crossServer. No schema migration is needed for this update.

## Bridge 1.6.8

Bridge applies the LuckPerms rank once when a nickname already contains it. For example, a nickname displayed as **⚙ Developer | Zoë** keeps one colored rank in local, cross-server and server-targeted chat. Commands still target the account name. The nickname and message body are left intact.

Replace Bridge on every participating server. Chat 0.9.10 and the standalone verifier are unchanged. No configuration edits or database changes are required.

For clients without Chat, see the [announcement limitation](../CHANGELOG.md#known-limitation). The Discord copy removes supported MiniMessage and legacy color codes. Existing announcements require no edits. This update does not change their frequency.

## Chat 0.9.10

Classic chat now fits to the left of the hotbar and offhand slot on wide screens. When space is tight, the input, tabs and history move above the hotbar. Long messages scroll inside the input once it reaches the available width. ChatPlus manages its own input when installed.

Chat 0.9.10 hides Global and Staff once on the first launch after upgrading, including on existing installs. This applies to both classic chat and Rooms. It preserves other hidden tabs and preferences. No config edits are needed.

To show either tab again, open **Chat settings → Tabs** and click **Hidden** beside the tab. Your choices persist across restarts. Staff still requires permission and Global still requires cross-server chat. This change only affects tab visibility. It leaves routing and the staff panel unchanged.

For a conversation between two servers, select the globe in classic chat or Servers in Rooms. Everyone on either participating server can receive the conversation. Use a direct message for player privacy.

## Scope

Four local clients running Chat 0.9.10 joined dedicated servers with Bridge 1.6.8 and LuckPerms on Fabric and NeoForge 1.21.1 and Forge 1.20.1 and 1.19.2. Checks covered plain and rank-prefixed nicknames with no suffix, gradient colors, real sender names, and chat between specific servers. NeoForge and Forge 1.20.1 used FTB Essentials. Fabric and Forge 1.19.2 used the Bridge nickname command. Discord checks used a local webhook receiver and the fallback bot formatter. No live Discord guild or full modpack was used. Forge 1.19.2 uses native signing and omits the newer unsigned chat toggle.

The standalone Discord verifier and Forge 1.20.1 ChatPlus compatibility add-on are optional and separate from the core downloads. Run one verifier per network as described in [Standalone-verifier.md](Standalone-verifier.md). Install the ChatPlus add-on only on Forge 1.20.1 clients already using ChatPlus, such as CTE2.
