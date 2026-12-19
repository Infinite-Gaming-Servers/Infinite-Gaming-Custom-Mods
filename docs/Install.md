# Infinite Communications by LastNahaj

Download the individual Bridge and Chat JARs matching your Minecraft version and loader. Use Java 21 for Minecraft 1.21.1 and Java 17 for 1.20.1 or 1.19.2.

1. Stop the server and replace the old Bridge JAR in its mods folder with the matching Bridge JAR. Update all servers eligible to become primary.
2. Replace the old Chat JAR in the client or modpack mods folder with the matching Chat JAR. Keep your existing loader dependencies and configuration.
3. Restart and check the logs for the database connection. For a new server, use a unique serverId, the network database and table prefix, and enable crossServer. No schema migration is needed for this update.

## Bridge 1.6.6

Scheduled and manual announcements keep their colors in Minecraft. The Discord copy removes supported MiniMessage and legacy color codes. Existing announcements require no edits. This update does not change their frequency.

## Chat 0.9.8

If your servers already run Bridge 1.6.6, only replace the client Chat JAR. Classic chat sizes the empty input to the wider of the chat history and tab row. It expands for long messages and command suggestions, then shrinks when cleared. It can still use the full width when space is tight or tabs overflow. ChatPlus manages its own input when installed.

For a conversation between two servers, select the globe in classic chat or Servers in Rooms. Everyone on either participating server can receive the conversation. Use a direct message for player privacy.

## Scope

We tested the packaged clients against Bridge 1.6.6 on isolated dedicated servers. We checked all six directed chat routes among NeoForge 1.21.1, Fabric 1.21.1 and Forge 1.20.1. Forge 1.19.2 ran separately without the full Tech Revolution pack. It uses native signing and omits the newer unsigned chat toggle. These checks did not include ChatPlus or a live Discord guild.

The standalone Discord verifier and Forge 1.20.1 ChatPlus compatibility add-on are optional and separate from the core downloads. Run one verifier per network as described in [Standalone-verifier.md](Standalone-verifier.md). Install the ChatPlus add-on only on Forge 1.20.1 clients already using ChatPlus, such as CTE2.
