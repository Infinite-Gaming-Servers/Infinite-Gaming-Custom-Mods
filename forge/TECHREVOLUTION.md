# Forge 1.19.2

Use a JDK 17 toolchain and the existing wrapper. From the Forge project, run

    .\gradlew.bat -PtechRevolution :bridge:build :chat:build

The production JARs go to bridge/build119/libs and chat/build119/libs. Distribute the reobfuscated Bridge JAR without the slim classifier. Without the property, both builds still target 1.20.1.

The forge119.gradle task prepares a separate source tree for 43.5.2. It maps mechanical API differences from the 1.20.1 sources and overlays files from src/forge119/java for mixins and widgets. Check the generated sources when updating the shared GUI, event handlers, config spec or chat packet types. The two Forge branches share the wire protocol and database schema.

For smoke testing, use Java 17, a dedicated server with Bridge, a separate client with Chat and an isolated database. Verify a single global write per message, a formatted in-game scheduled announcement, successful font loading and no chat worker class-loading errors. Check the server logs for mixin failures on any other Forge 43 build, especially the submitted chat decorator. The 1.19.2 client keeps vanilla key negotiation.
