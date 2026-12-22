# ExcellentCrates: native custody development sources

These five independent source modules preserve separate native read-only witnesses and the MariaDB qualification code that exercises them. **Do not install them together, install any of them on a live server, or run the fixture SQL against an existing database.** None registers a public crate opening, spends a key, or delivers a reward to a live player. The native browser is a separate module.

| Module | Scope |
| --- | --- |
| forge119-mixed | Forge 43.5.2. Detached vanilla save and scoped MariaDB observations for virtual/item-cost scenarios; the original mixed protocol refuses modern physical keys. |
| forge119-paid-issued | Forge 43.5.2. Independent diagnostic for item costs and an explicitly isolated legacy serial/carrier. Not a physical-key migration or substitute for the mixed protocol. |
| forge120-free-physical-diagnostics | Forge 47.4.23. Virtual observations; read-only diagnostics for upstream physical-key config. A template or carrier alone is not accepted as proof of issuance. |
| forge120-item | Forge 47.4.23. Separate single item-cost fixture and native stock-format reader. Do not merge its schema by file name with another module. |
| neo121-mixed | NeoForge 21.1.250. Detached stock item/virtual/issued record readers and read-only receipt checks. Not an authenticated save hook. |

The SQL is for empty, isolated **synthetic MariaDB** fixtures only. Table names and initial catalogue IDs are fixture definitions, not real game records. The code in test directories that constructs inventory images or writes test transactions is not a runtime opening implementation. Test identities use generated IDs; credentials and certificates must be supplied at runtime, not from this repository. No server configurations, private keys, databases, player files, vendor libraries, or built JARs are included.

Each target directory is standalone. Its SHA-256 input list identifies the exact staged sources, dependency selectors and synthetic SQL. With the required independently obtained loader SDK, compiler and dependencies configured as indicated in its classpath shell script, use `bash build.sh` from that directory. Legacy Java targets use Java 17 and official named/SRG remapping; modern NeoForge uses Java 21. These checkpoint scripts compile fixture/diagnostic code; they are not installation instructions. This source checkpoint makes no new live world, MariaDB or crash-recovery test claim.

## Build verification

All five candidate JARs compiled from these published source snapshots and matched their corresponding retained test candidates byte-for-byte. Four companion test JARs matched as well. The earlier Forge 1.19.2 mixed test archive did not contain `NativeMixedProof` or its three nested classes: its old results must not be cited as a passing run of that class. The narrowly scoped compiler annotation in that detached test retains the explicitly version-pinned, deprecated stock identifier constructor, and the tests now compile under the unchanged warnings-as-errors policy. All entries present in the older test JAR are unchanged in the new one. This comparison is about compilation and archive contents, **not** new database or gameplay coverage.

## License

Native compatibility work: Infinite Gaming Servers, GPL-3.0-only; see [COPYING](COPYING). ExcellentCrates is by NightExpress ([upstream](https://github.com/nulli0n/ExcellentCrates-spigot)), version 6.6.1. No upstream plugin, NightCore or game implementation is shipped here. Source references MariaDB Connector/J 3.5.11 (LGPL-2.1-or-later), SnakeYAML Engine 2.10 (Apache-2.0) and the applicable Minecraft, Forge/NeoForge and Java SDKs; those dependencies are not redistributed by this source checkpoint and remain under their own licenses.
