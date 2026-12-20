# Progression guide assets and rendering

Minecraft 1.21.1 renders the progression guide in its regular written-book reader. The server supplies the book and restores the displayed offhand item in one vanilla packet bundle. The guide opens without a container screen or a server inventory change. Minecraft positions it at the top center and can still display the world HUD. Done, the page arrows, and Esc are native reader controls.

The guide's bitmap frame covers the parchment and page indicator at their vanilla coordinates. Its arrow artwork uses the native page buttons' positions. The pack uses the guide's namespaced font for the frame, so ordinary books keep their own textures. The Overview uses the same normalized rank artwork as the roadmap and details pages.

The Forge 1.20.1 reader uses the same graphite frame and native parchment-colored page arrows. Its resource pack uses format 15 and is distributed separately.

| Component | Responsibility |
|---|---|
| `RankHomePages.java` | Overview, progress, roadmap, details, and allowances, including text fitting and links |
| `RankHomeLayout.java` | Shared geometry and glyph addresses for the frame, tabs, rank cards, and page arrows |
| `RankHomeReader.java` | Creates and opens a virtual written book using the vanilla client |
| `GenerateDashboardPack.java` | Namespaced reader font, panel and progress textures, Inter glyphs, and insignia normalization |
| `ProgressionServer.java` | Existing dashboard data, pack detection, and commands for reopening the reader |

Build with `gradlew build distributionChecksums` on Java 21. The ZIP contains the generated `infinite_progression:rank_home` font and artwork. The JAR contains the corresponding font metrics and insignia registry. Distribute the two artifacts together.

The header uses `resourcepack/assets/infinite_progression/textures/gui/branding/igs_emblem.png`. Match custom insignias in a pack namespace's `textures/gui/ranks/` directory to each rank's texture identifier, then rebuild. The generator trims transparent margins and preserves the original aspect ratio. A rank with missing art keeps its display name, color, and details. Inter 4.1 is distributed under the SIL Open Font License 1.1.

Tabs and roadmap paging use vanilla book links. Rank details and Refresh fetch a new server snapshot. Minecraft opens each new book at page one, so the server puts the selected section first and retargets its navigation links. The guide displays a snapshot between refreshes. Compatibility with existing `gui.json` files includes accepting the legacy `refreshSeconds` field.
