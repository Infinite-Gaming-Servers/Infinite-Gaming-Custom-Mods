# Infinite Progression verification

## Mixed-loader playtime and inactivity

Version 1.0.4 passed 15 automated tests on each of Forge, NeoForge and Fabric. Inactivity tests cover cutoff, resumed credit and persistence after restart. Separate dedicated servers on Forge 47.4.23, NeoForge 21.1.250 and Fabric Loader 0.19.5 imported 25, 100 and 50 hours for the same player UUID into one MariaDB database. The three source rows summed to exactly 175 hours.

## Network playtime on NeoForge

Two NeoForge 21.1.250 backends ran Infinite Progression 1.0.3 and LuckPerms 5.4.150 against the same MariaDB 11.4.9 instance. Each backend saved a Squire promotion for a different test player using the shared total. The rank command reflected both worlds' playtime. The database retained the second player's Noble membership.

The first player's two source rows summed to 2,448,242 ticks, exactly matching the imported 34 hours plus new playtime. The second player's rows summed to 4,176,906 ticks, retaining the previous high-water value on one source after its local fixture was lowered. Each player had two source rows after repeated synchronization and logout. A competing connection could not acquire an existing promotion lock and acquired it after the owner disconnected.

## Automatic promotion and primary groups

Infinite Progression 1.0.1 built on NeoForge 1.21.1 and Forge 1.20.1. All 13 automated tests passed on each loader.

On NeoForge 21.1.250 with LuckPerms 5.4.150 and the weighted progression groups, a fixture with a direct Serf membership and 2,448,000 vanilla playtime ticks was blocked by the previous release's primary-group guard. Version 1.0.1 reported Squire as the eligible rank with dry-run enabled. After reloading with dry-run disabled, an automatic check saved Squire during the same connection. Chat and the administrative inspection showed the new rank, and the membership remained after a server restart.

A separate fixture with Serf stored as its primary group also promoted automatically to Squire at login. LuckPerms reported Squire as its primary group and retained the Noble donor membership and prefix.

## FTB Essentials nickname compatibility

All 13 automated tests passed on NeoForge 1.21.1 and Forge 1.20.1. The nickname tests cover existing display-name formatting, legacy color codes, MiniMessage gradients, and prefix spacing.

A NeoForge 21.1.250 staging server with FTB Essentials 2101.1.10 and LuckPerms 5.4.150 sent chat showing the LuckPerms prefix alongside the FTB nickname. Clearing the nickname restored the account name. A second session with FTB Ranks already applying a prefix showed that prefix only once, including after the nickname reset.

## Forge 1.20.1

The reobfuscated server JAR and the format-15 resource pack built on Java 17 against Forge 47.4.23. All ten automated tests passed on Forge and all ten passed on NeoForge. The Forge staging server loaded the release JAR with LuckPerms 5.4.102 and validated the progression track.

The 1440 × 810 Forge development client used the server-delivered pack and the vanilla book reader. The client did not install Infinite Progression. The guide displayed the graphite frame, recognized clicks on the native page arrow and guide controls, and reopened Benefits with a staged claim limit of 203 in place of 200. It also reopened the selected roadmap and rank details sections. The test verified that the book opened without a container and preserved the player's inventory, hotbar, and offhand items.

With FTB Chunks 2001.3.6 and FTB XMod Compat 2.1.3 installed, Team Usage reported the effective 0 / 180 claim limit and 0 / 30 force-load limit. The test restored the staged claim limit to 200.

The Forge suite covered all configured rank thresholds and the maximum-rank calculation. A staging account qualified for Eternal while holding Emperor, Noble, and Owner. With `dryRun` enabled, the login check previewed the promotion. After disabling `dryRun` and reloading the configuration, the next automatic check saved Eternal and retained the Default, Noble, and Owner memberships.

## Graphite guide

Java 21 built the JAR and ZIP against NeoForge 21.1.250. All ten automated tests passed, and the staging server validated the LuckPerms track.

Minecraft 1.21.1 development clients opened the guide with the locally installed ZIP at 640 × 480 with GUI scale 2 and 1440 × 810 with GUI scale 3. Captures show the graphite frame covering the stock parchment, with the configured rank insignias in the Overview. An archive check confirmed the pack has no vanilla GUI texture overrides.

Mouse clicks on the restyled page arrow, tabs, and Refresh matched the displayed controls. Refresh reopened Benefits with a staged claim limit of 203 in place of 200, and reopened the second roadmap page and Knight details at their respective locations. The test opened Rank Progress and closed the guide with Esc. No container opened, and the test items stayed in the player's inventory, hotbar, and offhand.

## Written-book reader

The server JAR and resource pack built against NeoForge 21.1.250 for Minecraft 1.21.1. All ten automated tests passed. The resource pack SHA-256 matched the previous release.

The local test client opened `/rank` at 640 × 480 with GUI scale 2 and 1440 × 810 with GUI scale 3. Both runs used the existing ZIP with pack delivery disabled. The standard written-book screen showed Done as its only bottom button. No container opened. A stack of 17 diamonds, a diamond pickaxe, and a shield stayed in their original inventory, hotbar, and offhand slots through navigation, Refresh, and Esc.

On the Benefits page, the original snapshot showed 200 upcoming claims. A staged LuckPerms change to 203 claims appeared after clicking Refresh on the same Benefits section. Refresh also reopened the second roadmap page and the Knight details page. The test restored the staged claim limit to 200.

## Previous lectern reader

The server JAR and matching ZIP built against NeoForge 21.1.250 for Minecraft 1.21.1. All ten automated tests passed, and `/infiniteprogression validate` confirmed the staging LuckPerms progression track.

Local NeoForge clients opened `/rank` at 640 × 480 with GUI scale 2 and 1440 × 810 with GUI scale 3. At both sizes, mouse clicks opened Benefits, Ranks, Rank Details, and Rank Progress. Refresh kept the current page and the same menu ID. Take Book and a shift-click left the virtual book in place, and Esc closed the guide. A stack of 17 diamonds and a diamond pickaxe stayed in their original player slots. The guide had one private book slot and no player inventory slots. The vanilla world hotbar remained visible below the reader.

With pack delivery disabled and `assumeLocalPack` enabled, a fresh connection using the local ZIP opened the guide directly with `/rank`. Benefits reported 180 to 200 claims and 30 to 32 force-loaded chunks. Team Usage matched the staging FTB values of 0 / 180 claims and 0 / 30 force loads. The client confirmed that the rendered text fit the available book lines on every page.

## Previous dashboard and backend regression results

### Build and data validation

Java 21.0.10 and Gradle 9.2.1 built the JAR and IGS Resources ZIP against NeoForge 21.1.250 for Minecraft 1.21.1. All ten automated tests passed. The rank suite covers the 16 default group IDs and thresholds, interval boundaries, maximum rank, malformed tables, historical offsets, and pack settings. The dashboard suite checks slot and canvas geometry, the player inventory boundary, page counts, fill bounds, and glyph registration.

The supplied rank configuration and LuckPerms export agreed on track order, rank weights, allowance metadata, and inheritance. Runtime verification used a local world, LuckPerms 5.4.150, FTB Chunks 2101.1.25, and FTB XMod Compat 21.1.14 with synthetic memberships and statistics. The server alone had the Infinite Progression JAR. The client had a test driver that used vanilla screen interactions and menu packets.

### Rendering and interactions

| Client session | Result |
|---|---|
| 960 × 540 window, GUI scale 2 | All views, pagination, refresh, Esc and read-only click checks passed |
| 1440 × 810 window, GUI scale 3 | All views and the same interaction checks passed |
| 1440 × 620 ultrawide window, GUI scale 2 | A new profile opened as Serf at 0.0%, then used all views and controls |
| 2560 × 1440 fullscreen, GUI scale 6 | All views and the same interaction checks passed |
| Optional pack declined | The player stayed connected and received rank, progress, remaining time, and limits in chat |

All four roadmap pages were reachable and the pager disabled the unavailable direction at each end. Physical mouse clicks selected tabs and ranks. In the 640 × 480 scale-2 window and the 1440 × 810 scale-3 window, clicks at the center and right edge of Refresh worked. The card beneath Refresh shares its right margin. The dashboard was centered at 640 × 480, with the FTB sidebar and its hovered My Team tooltip clear of the frame. Clicking each Overview card opened the corresponding rank details, and the slot straddling the two cards was inactive. Shift-click, hotbar swap, and throw attempts left the display item and cursor state intact. The output includes raw Minecraft frames and unscaled crops in `build/distributions/screenshots/`.

### Client-installed resource pack

With server pack delivery disabled, a client that enabled the release ZIP locally first received the chat fallback. Running `/progression gui` opened the dashboard and supported all views and click checks. On a fresh connection with `assumeLocalPack` enabled in the staging configuration, `/progression rank` opened the same dashboard directly.

With the client ZIP deselected and local-pack mode disabled, vanilla server delivery matched the configured SHA-1 using a different pack UUID. The client acknowledged and loaded the pack, and `/progression rank` opened the dashboard automatically.

### Player inventory separation

Minecraft clients at 640 × 480 and 1440 × 810 opened Overview, Ranks, Details, Benefits, Rank Progress, and Team Usage with items in the main inventory and hotbar. The Inventory label and item slots appeared beneath the dashboard. The main inventory stack and hotbar item remained present through navigation, Refresh, a shift-click attempt, and Esc.

### Promotion and data display

In the normal staging scenario, the account had about 3,670 hours of qualifying playtime. Overview showed Emperor at 3,600 hours, Eternal at 4,320 hours, 9.7% progress, and configured allowances of 180 to 200 claims and 30 to 32 force loads. Benefits showed the effective FTB team figures of 0 / 180 claims and 0 / 30 force loads.

A near-promotion fixture showed 99.9% progress with minutes remaining. A temporary upcoming rank name and missing texture exercised measured text fitting and the details art fallback. A temporary claim-limit decrease rendered in the comparison column. Reloading the original rank definition with eligible playtime triggered automatic promotion while the GUI was open. The client switched to its completed state and received updated slots under the same container ID. LuckPerms retained the protected Noble and Owner memberships, Owner prefix, and default primary group. The final rank view showed its insignia, a full bar, a final milestone, and the unlocked allowances. After reconnecting, the final build showed effective team figures of 0 / 200 claims and 0 / 32 force loads.

## Known limits

- Vanilla containers provide pagination and native slot highlighting. Custom scrolling, hover and press transitions, and frame-by-frame interpolation require a client-side screen.
- Very long rank names use measured ellipses on compact cards and tooltips expose exact text. Bitmap captions support the shipped Latin glyph set and normalize accented letters. Minecraft item tooltips use the client font for configured text.
- Missing LuckPerms allowance metadata displays as unavailable. The FTB refresh hook in the tested version can keep cached effective team limits until recalculation or reconnect. Rank allowances and live team figures are displayed separately.
- Live refresh follows the configured refresh interval and can reset the client's hover or tooltip as the screen snapshot changes. Recorded playtime and promotion state are available to the dashboard. AFK and pause signals require a corresponding data source.
- Deployment validation covers the local NeoForge stack above. The full live ATM10 pack, AMP installation, and delayed LuckPerms loading remain deployment checks. The AMP steps and rollback procedure are in [INSTALLATION.md](INSTALLATION.md).

## Fabric 1.0.7 Cobbleverse

All 16 automated tests passed. An isolated Fabric 1.21.1 server using MariaDB and the Cobbleverse LuckPerms track promoted a test player to Bug Catcher at 1d 4h 13m of network playtime. The rank command showed the same total. LuckPerms retained the default group and the earned membership persisted after restart.
