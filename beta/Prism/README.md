# Infinite Prism 1.0.0 beta
**Ready for testing on an isolated server, not production.**

- Minecraft 1.21.1, NeoForge 21.1.248, Java 21.
- Requires LuckPerms 5.4.140. No new Prism client mod.
- 8,650 detached checks, two byte-identical builds, one real final native smoke. Earlier three candidates each passed 10 actual read-only startup/shutdown runs.
- Audit history, bounded lookup, claim observations, typed redacted observations and ClearLag preview. Automatic cleanup defaults off.
- Rollback and restore execution deliberately held until real authenticated world-effect acceptance. Actual claims, players, cleanup removals and MariaDB remain unverified. Forge/Fabric are not included here.

Test on a fresh or disposable world. Start the exact server/loader versions above and install the mod in the server mods directory with LuckPerms. Do not enable automatic cleanup. Use `/prism claims`, `/prism lookup 16 5`, `/clearlag status` and `/clearlag preview`. A surviving audit session marker indicates incomplete history and must be preserved for review, not deleted to force rollback.

File names are simplified for beta distribution; JAR bytes are unchanged from the verified build.
