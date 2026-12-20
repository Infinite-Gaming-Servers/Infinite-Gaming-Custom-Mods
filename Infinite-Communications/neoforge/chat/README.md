# Infinite Communications Chat

Chat provides a client interface for global, server, private, team, staff, and system messages. Infinite Communications Bridge supplies network delivery, channel membership, and server-side moderation. Install the Chat JAR that matches your loader and Minecraft version.

| Loader | Minecraft | Java |
| --- | --- | --- |
| Fabric | 1.21.1 | 21 |
| NeoForge | 1.21.1 | 21 |
| Forge | 1.20.1 | 17 |
| Forge | 1.19.2 | 17 |

## Using Chat

- Choose a tab to change where the next message goes. Use Ctrl+Tab to cycle or select the ellipsis to search open tabs and conversations.
- Open Settings from the gear icon to choose a preset or edit the custom palette. The editor previews the colors and accepts RGB and hex values.
- Open Rooms from the chat view switch. The sidebar shows channels and unread messages, and the composer keeps a draft for each conversation.
- Open Shield to access the staff sections permitted by the server. The announcement editor accepts up to 4,096 characters and previews MiniMessage colors.
- Use actual Minecraft usernames for private conversation targeting and commands. A sender's nickname is display text.

Settings are stored in config/infinite-communications-chat-client.toml. The Forge ChatPlus compatibility addon is available separately for installations that also use ChatPlus.

## Development

Use the Gradle wrapper in the appropriate loader project. Build with ./gradlew build on Unix or .\gradlew.bat build on Windows. Coordinate protocol changes with the matching Bridge implementation. Use distinct local client profiles for multiplayer checks.

## License and credits

See LICENSE for the applicable license and original attribution. Lato is distributed under the SIL Open Font License 1.1.

Emoji artwork by Twemoji, copyright 2020 Twitter, Inc. and other contributors, under CC BY 4.0, arranged into font sheets. Emoji names come from emoji-data, under the MIT License.

[Twemoji](https://github.com/jdecked/twemoji) · [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) · [emoji-data](https://github.com/iamcal/emoji-data)
