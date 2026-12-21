# Trailhome Fabric 1.21.1 local qualification

**Not a GitHub Release. Forge and NeoForge were not recovered or built.**
This checkpoint externally verified the same upstream common-code integration
that a future Forge / NeoForge port would need; it does not make a Fabric
binary compatible with either loader.

- Upstream source: HuskHomes `e214eb17c6c45ea1388e62ce09eab447f876e328`,
  official archive SHA-256 `cca3bf6a82baf1ec8f12fc125dd47ff30608bdd6022f5da803885cad4c8f1d6b`.
- Recovery input: existing `trailhome-mariadb-atomic.patch` on the recovery
  branch, SHA-256 `3a1ad3ce6da05a2eca6a6160141d564c156d742b6e2c5e36eba4891fe3ade491`.
- Immutable platform input: [HuskHomes Fabric 4.11.2 for Minecraft 1.21.1](https://modrinth.com/plugin/huskhomes/version/pX9vil1K),
  Modrinth version `pX9vil1K`. Verified official SHA-512:
  `eddbb6d69723649f87dc260e90aa0b3972c5ada02fb674832cd9beab492bd223898398da6c334f29661d4cd6cf1d27a94cb3c017f088fe87b6dfe73351987a9a`.
- Compiled the four changed common sources (`Database`, `MySqlDatabase`,
  `MariaPendingTransfers`, `Teleport`) against the shipped common and
  dependency classes, using JDK 21 `--release 17` with Lombok 1.18.42.
- The internal artifact retained original resources and Fabric entrypoint,
  replaced only the compiled common patch classes, updated the MariaDB
  Connector/J from 3.5.3 to 3.5.11 (vendor archive SHA-256
  `42604178b9e57ec08ee0035079961516f086e455d0141f0b22c6eff29fb2fff4`),
  and labeled the resulting Fabric metadata as QA-only. Vendor driver
  entries remained unchanged; Fabric metadata was added for nesting.
- Tested Fabric Loader 0.19.5, Fabric API 0.116.18+1.21.1 and official
  Fabric GameTest API 2.0.5+6fc22b9919. No EULA file acceptance. The ordinary
  server launcher reached the genuine EULA guard; the official local
  headless test ran independently using synthetic users and loopback TLS
  MariaDB 11.8.9. The GameTest fixture is not embedded in the product jar.
- The tested artifact remains local, not a deliverable. It still carries
  upstream legacy dependencies/defaults outside the verified MariaDB path.
  Release gates include separate Forge/NeoForge adapters, versioned loader
  metadata and dependencies, revised secure production configuration,
  reviewed legacy migration, inbound fenced settlement, Velocity/Redis
  integration, package review and checks of each exact release artifact.

The exact input SHA-256 manifest lists the complete Java compile dependencies and
runtime artifacts with the paths expected by the scripts. Download Fabric API
0.116.18+1.21.1 and GameTest API 2.0.5+6fc22b9919 from Fabric Maven; compile
dependencies are Maven Central versions Lombok 1.18.42, JetBrains annotations
26.1.0, SLF4J API 2.0.16, Adventure API/key 4.17.0, Examination API/string
1.3.0, Guava 33.5.0-jre and MariaDB Connector/J 3.5.11. The Fabric profile describes
the exact official runtime libraries. The Mojang release metadata for 1.21.1
describes the original server binary. Do not redistribute those inputs as
part of this checkpoint.

After applying the named patch to the original archive, install the listed
inputs at the manifest paths and verify them with `sha256sum -c`. Run
`bash handoff/build-common.sh` from the clean source root. Four patched
source files and their nested output classes are the only new product
classes. The application fixture and its descriptor are separate; compile it
against the genuine Fabric intermediary server cache generated in a local
initial pre-EULA loader run. The helper expects the official loader profile
jars in `lab/libs`, original `lab/server.jar`, Fabric API/GameTest and the
separate fixture jar in `lab/mods`, and generated upstream config from the
pre-EULA loader run. Set `MARIADB_ROOT` to a signed, unpacked MariaDB 11.8.9
lab (fixture tooling and library locations follow the Debian package layout).
The proof executes a disposable existing-schema game restart too; 17
distinct application assertions passed across both invocations (14 initial
and three additional for existing schema, preserved data and renewed writes).
