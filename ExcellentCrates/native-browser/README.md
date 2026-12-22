# ExcellentCrates native browser: custom reward previews

This source checkpoint adds configurable display icons to the native read-only reward and milestone menus. It is a development module, not a production release, a crate-opening engine, or a server installation package.

ExcellentCrates 6.6.1 selects the first reward item by default. With `Custom_Preview: true`, the reward and milestone views use `PreviewData` instead. The actual reward content, count, configured odds and opening thresholds remain unchanged. Both descriptors must fit the existing plain vanilla item subset; missing or unsupported data is rejected instead of being replaced silently. No opening, credit, or claim is enabled here, and the read-only browse code does not contact a database.

| Module | Target | Runtime |
| --- | --- | --- |
| forge119 | Forge 43.5.2, Minecraft 1.19.2 | Java 17 |
| forge120 | Forge 47.4.23, Minecraft 1.20.1 | Java 17 |
| neo | NeoForge 21.1.250, Minecraft 1.21.1 | Java 21 |

## Checks

Fifteen distinct cases (CP01 to CP15) ran on all three exact loader packages. They cover separate reward/display identity and quantity, both inventory menus, milestone contents, unchanged economics, disabled and omitted switches, unsupported descriptors, and independent native stacks. The target-specific evidence directories record native detached checks and normalized package identities. The detached harness uses the official vanilla item registry and container classes. It does not claim authenticated gameplay, a live world, client rendering, MariaDB transaction behavior, or readiness for a production deployment. The official dedicated loaders discovered the exact candidates and stopped with the EULA unchanged.

## Contributor reproduction

From each loader folder, run `bash build.sh` with the SDK identified below. The source inputs are the exact loader-specific Java/resource snapshots; build.sh checks their hashes, compiles them, packages the YAML dependency and checks candidate reproducibility. Tests and vendor binaries are not packaged in this source repository. Java 21 is used for compilation; legacy loader runtime and remapping use Java 17. Build products are local and must not be installed as production releases.

- **Forge:** set `F119_VENDOR` / `F120_VENDOR` to the appropriate prepared Forge SDK root (official dedicated libraries under `server/libraries`, named compile artifacts and the official-to-SRG mapping under `build/` as listed in `vendor-cp.sh`). Set the matching `F119_J17`, `F119_J21`, `F119_YAML` or `F120_J17`, `F120_J21`, `F120_YAML`. Each build validates exact vendor, mapping and YAML input hashes; these inputs are not redistributed here.
- **NeoForge:** set `IGS_PREVIEW_NEO` to the official server SDK root, `IGS_PREVIEW_JDK` to JDK 21, and `IGS_PREVIEW_YAML_NEO` to SnakeYAML Engine 2.10. Exact resolved inputs are checked by the scripts.
- **Tests:** use disposable Linux fixtures only. With `OUTSIDE_NET_NS` set to the original network namespace link, run the loader's `bash run-detached.sh` and `bash run-stock.sh` under a separate loopback-only user/network namespace. The NeoForge double-registration check also requires the hash-pinned earlier preview artifact in `LEGACY_PREVIEW`. It is not bundled.
- **Parity reference:** set `JDK21` to the JDK directory and `EXCELLENTCRATES_661` to the official upstream 6.6.1 JAR, then run `python3 verify-upstream.py`. It checks the pinned JAR and the item selection calls in both upstream menus.

## License and attribution

The native adapter source is provided under GPL-3.0-only; the complete license text is included in each loader directory. This is an independent Infinite Gaming Servers native implementation for compatibility with **ExcellentCrates** by **NightExpress** ([upstream](https://github.com/nulli0n/ExcellentCrates-spigot)). ExcellentCrates and NightCore are not bundled. Minecraft, Mojang mappings, Forge, NeoForge, Java runtimes and vendor binaries remain under their respective licenses and are not redistributed here. The build references the unmodified SnakeYAML Engine 2.10 library (Apache-2.0); this checkpoint includes no library binaries.
