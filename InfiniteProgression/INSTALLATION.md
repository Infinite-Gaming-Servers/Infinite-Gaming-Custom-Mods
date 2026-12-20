# AMP installation and rollback

## Choose the server target

| Loader | Minecraft / Java | JAR in the current verified build archive | Matching optional resource pack |
| :--- | :--- | :--- | :--- |
| NeoForge | 1.21.1 / Java 21 | `infinite-progression-1.0.6-neoforge-1.21.1.jar` | `IGS-Resources-1.0.6-MC1.21.1.zip` |
| Forge | 1.20.1 / Java 17 | `infinite-progression-forge-1.20.1-1.0.7.jar` | `IGS-Resources-1.0.7-MC1.20.1.zip` |
| Fabric | 1.21.1 / Java 21 | `infinite-progression-fabric-1.21.1-1.0.7.jar` | `IGS-Resources-1.0.7-MC1.21.1.zip` |

These JAR and pack pairs are from the [CI archive](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/actions/runs/50655023767), not a tagged release. Verify the archive checksum manifest and choose the matching LuckPerms mod. Fabric also requires Fabric API. Do not install more than one loader variant in the same server.

## Stage the server

1. Clone or restore the matching pack into a separate AMP instance. Use separate storage credentials for staging so that testing cannot write to the live ranks database. Back up the live world (including its statistics), LuckPerms storage, and server and mod configuration.
2. Confirm the Java and Minecraft versions and exact loader build in the AMP startup log. The reference builds use NeoForge 21.1.250 and Forge 47.4.23. Record optional claims and FTB mods only if installed; record Fabric Loader and Fabric API versions for Fabric.
3. Stop the test instance before replacing its Infinite Progression JAR. Keep the corresponding LuckPerms mod. For the graphical guide, pair the JAR with the resource pack in the same archive.

4. Start staging with dry-run enabled. In the AMP console, run `infiniteprogression validate`, `infiniteprogression inspect <online-player>` and `infiniteprogression dryrun @a`. For a manual write test after staging review, disable dry-run in staging and run `infiniteprogression sync <online-player>`.
5. Compare vanilla playtime with historical FTB Ranks records before enabling writes. The mod reads `minecraft:play_time` at 72,000 ticks per hour, including AFK time and in-game tick-rate variation. Record verified missing historical time in `config/infinite_progression/migrations.json` as `{"schemaVersion":1,"additionalTicks":{"<player-uuid>":72000}}`. An offset is added to vanilla time and leaves the world statistic intact. Review offsets after any world migration.
6. On staging, check promotion persistence, simultaneous staff/donor memberships, GUI interactions, pack acceptance and decline, and actual FTB Chunks team limits before and after promotion. FTB XMod Compat is the bridge from LuckPerms metadata to FTB. If the staging instance also has FTB Ranks, verify which backend supplies limits using accounts with distinct test values.
7. When staging passes, disable overlapping legacy promotion rules, set `dryRun` to `false` in `config.json` and run `infiniteprogression reload`. Keep unrelated FTB Ranks features active. Administrative commands require operator level 3.

## Diagnose a stalled promotion

Run `infiniteprogression inspect <online-player>` in the AMP console. It reports active settings, vanilla and migration-adjusted playtime, the current and eligible ranks, and any promotion blocker it detects. With automatic checks enabled and dry-run disabled, the mod checks players at login and on the configured interval. Edit `config/infinite_progression/config.json` in the AMP instance and run `infiniteprogression reload` to apply changes. The server log shows the configuration path and active settings.

## Serve IGS Resources

### Client-installed packs

Place the release ZIP in the client's `resourcepacks` directory and enable IGS Resources in Minecraft's Resource Packs menu. Run `/progression gui` once per connection. The graphical preference also applies to subsequent `/rank`, `/ranks` and `/progression benefits` commands. Run `/progression chat` to select text output for the same connection.

The graphite reader uses glyphs added to the matching release ZIP. Replace both the server JAR and the client ZIP when upgrading from the parchment reader.

For an instance where every player uses the matching local pack, set `"assumeLocalPack": true` at the top level of `config/infinite_progression/gui.json`. Keep `"enabled": true` and run `infiniteprogression reload` in the AMP console. `/rank` then opens the guide directly. The default is `false` so players without the pack receive readable chat. Minecraft only acknowledges packs sent by the server. Use `infiniteprogression packstatus <online-player>` to see the active GUI mode and download response.

### Server-delivered packs

Upload the ZIP to a direct HTTPS file endpoint. The server administrator supplies the URL. Check that downloading the URL returns the same ZIP bytes and SHA-1 as the local artifact.

For AMP or vanilla pack hosting, set `resource-pack`, `resource-pack-sha1`, `resource-pack-id`, `resource-pack-prompt` and `require-resource-pack` in the AMP configuration for `server.properties`. Put the same SHA-1 in `gui.json` → `pack.sha1` and leave `gui.json` → `pack.url` empty. When `pack.sha1` is blank, the mod matches the configured `pack.id` to the vanilla pack UUID. Keep `assumeLocalPack` false for automatic GUI detection and optional chat fallback.

On Minecraft 1.20.1, omit `resource-pack-id` from `server.properties` and set the matching SHA-1 in both `server.properties` and `gui.json`. The 1.20.1 packet identifies the server pack by its single download and has no pack UUID. The `pack.id` field remains available in the mod configuration for compatibility.

For mod-managed distribution, leave the vanilla pack URL empty and set `gui.json` → `pack.url`, `pack.sha1`, `pack.id`, `pack.prompt` and `pack.required`. The mod sends the standard vanilla pack packet on login. Reconnect players after changing the pack settings. Change both UUID and SHA-1 when publishing changed bytes. Any configured vanilla pack takes precedence over mod-managed delivery.

In a combined pack, include `assets/infinite_progression/font/rank_home.json` and its bitmap textures. Preserve any required IGS model predicates and atlas entries used by the other pack features. Set the configured digest to the merged ZIP's SHA-1.

## Roll back

Set `enabled` to `false` and reload to stop promotion writes. To remove the mod and pack, stop the AMP instance, remove the JAR, restore the previous pack settings, then restart. Existing LuckPerms assignments, playtime and offset files remain available. Use the pre-deployment LuckPerms backup or reviewed per-player corrections if you need to reverse particular promotions.


## Configuration files

`config/infinite_progression/` is generated on first start. A reload with an invalid file retains the active configuration.

| File | Controls |
|---|---|
| `config.json` | Enable promotion writes or dry-run, automatic checks, interval, and silent login promotions |
| `ranks.json` | Ordered group IDs, display names, qualifying hours, and protected LuckPerms tracks |
| `migrations.json` | Explicit positive historical playtime offsets keyed by player UUID |
| `integrations.json` | Enable effective FTB Chunks team display and supported refresh hook |
| `gui.json` | GUI enablement and resource pack settings |
| `messages.json` | Promotion message, `{player}` and `{rank}` replacements, and optional broadcast |




## Cobbleverse on Fabric 1.21.1

Fabric 1.0.7 supports a zero-hour `default` entry for servers where LuckPerms uses its default group as the starting title. In that mode only the remaining entries must match the playtime track, in order. Progression never removes or grants `default`. Servers with an explicit baseline such as Serf keep their existing track and inheritance requirements.

With Cobbleverse stopped, back up the old mod and `config/infinite_progression/ranks.json`. Replace the old Fabric JAR and copy `profiles/cobbleverse/ranks.json` to that configuration path. Keep the existing database settings, driver and LuckPerms data. The profile uses the trainer names and track order from the Cobbleverse export, and the bundled 0 to 4,320 hour schedule and insignias by position. The LuckPerms export does not specify hour requirements. Check the schedule before enabling writes.

Start with `dryRun` enabled. In AMP run `infiniteprogression validate` and then `infiniteprogression inspect PlayerName` for an online player. Once the track and expected rank are confirmed, set `dryRun` to `false` in `config/infinite_progression/config.json` and run `infiniteprogression reload`. Automatic promotions run on the configured interval.

## Network playtime on NeoForge, Forge and Fabric

Install the matching Infinite Progression build on each backend. Use Java 17 for Forge 1.20.1 and Java 21 for NeoForge and Fabric 1.21.1. Install Fabric API and LuckPerms for Fabric on the Fabric backend. Keep the same authenticated player UUIDs across the network.

Point all participating backends at one Infinite Progression database. Give each independent rank system its own LuckPerms database or table prefix. Keep its existing memberships and configure its own `ranks.json`, matching LuckPerms track, rank metadata and resource pack artwork. Backends that intentionally share a rank system should share LuckPerms storage, update messaging and the same `rankScope`. Independent rank systems use different `rankScope` values. This separates rank assignments while every backend reads the same hours.

With each backend stopped, place MySQL Connector/J at `config/infinite_progression/mysql-connector.jar` and create `config/infinite_progression/network.json` with these fields.

~~~json
{
  "sourceId": "atm10",
  "rankScope": "atm10",
  "afkSeconds": 300,
  "jdbcUrl": "jdbc:mysql://db.example.net:3306/igs_progression?sslMode=VERIFY_IDENTITY",
  "username": "igs_progression",
  "password": "REPLACE_WITH_DATABASE_PASSWORD"
}
~~~

Use the same database on each backend and a distinct, stable source ID for each independent world history. Keep the database password private. The configured account must be able to create the progression table on first start and read, insert, and update its records. Restart after changing network settings.

Network mode stops crediting new playtime after the configured inactivity timeout. The default is 300 seconds. Qualifying time resumes when Minecraft detects player activity. The initial import preserves existing statistics and historical credits because vanilla statistics do not distinguish historical AFK time. Back up `world/stats/infinite-progression-afk.dat` with the world statistics. Upgrade all participating backends to the same release before resuming writes.

Start every source with promotional writes in dry-run until its initial statistics import has run. The import includes offline player statistics. Existing migration offsets are treated as a single historical credit per player using the largest configured offset, so identical copies are counted once. Review different offsets and copied world histories before enabling writes. The same source ID can deduplicate copies of one history during import. Independent servers that will continue accruing time need distinct histories to avoid counting the copied baseline twice.

Enable automatic promotions on each participating backend once the import is verified. The old promotionWriter field is no longer needed. Each backend reads the shared total and coordinates promotion writes per player in MySQL. Configure LuckPerms with shared storage and messaging. Run infiniteprogression inspect <online-player> to verify the network total before setting dryRun to false. Use authenticated forwarding and enforce one active session per player across the network. Simultaneous independent sessions are counted by their respective worlds.

## Craft to Exile 2

Forge 1.0.7 accepts the existing Craft to Exile 2 inheritance from Serf to Default. Use the profile at profiles/cte2/ranks.json with the existing cte2_playtime track. Install the Forge JAR in mods and the profile in config/infinite_progression/ranks.json. Keep network.json and LuckPerms unchanged. Start in dry run and use infiniteprogression validate and infiniteprogression inspect <online-player> before enabling writes. The rank guide uses the existing shared network total.
