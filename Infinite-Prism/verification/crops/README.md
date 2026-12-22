# Natural crop growth: native-loader verification

This observer covers an individual server-selected growth step of **wheat,
carrots or potatoes**. The exact stock crop must advance by one age and the
native crop setter must report success. Direct setters, manually invoked crop
ticks, bonemeal, beetroot, already-mature crops and vetoed growth do not qualify.
No player is inferred, and the observation does not enable rollback.

The four loaders share the same crop matcher and MariaDB writer. Fabric retains
its intermediary mixins. Forge and NeoForge share the existing snow-melt
scheduler wrapper (one original block tick) and use a separately required crop
commit mixin. It targets the official 1.21.1 name on NeoForge and the production
SRG name on Forge 1.19.2/1.20.1. The loader's own pre/post crop hooks are not
replaced. ClearLag and the existing snow result hook remain independent.

The growth lane stays off unless **both** a valid owner-private configuration
and the explicit `infiniteprism.growthAudit.mode=verified-tls` option are
supplied. See the [shared activity contract and schema](../../Fabric/Infinite-Prism/1.21.1/docs/NATURAL-AUDIT.md).
The writer uses a separate opt-in configuration and bounded queue; a refused
write is a gap, not a replayable event. Do not use a production database for
this test.

## Checks for maintainers

1. Run the applicable [ordinary build and archive check](../BUILD-VALIDATION.md).
2. Run `python3 verification/crops/verify-hooks.py TARGET MOD_JAR SERVER_PATCH_JAR SERVER_BASE_JAR`
   against the exact installed server's patched and base game JARs. The
   target is `forge119`, `forge120` or `neoforge`. Set `--javap` to a JDK
   disassembler if needed. This checks real method signatures, the unique
   scheduler and setter callsites, the upstream veto/post positions, and the
   packaged hook wiring. It does **not** launch a game.
3. [CropNative.java](CropNative.java) belongs in a **separate NeoForge GameTest
   fixture**, not in the mod JAR. Register its fixture mod ID `prism_qacheck`
   with a small empty structure at `data/prism_qacheck/structure/empty.nbt`.
   Use an empty disposable world with no connected players. Its positions are
   isolated test coordinates, not samples from game servers.
4. In the enabled test, inspect the database independently: wheat produces
   5→6→7, carrots 4→5→6→7, potatoes 6→7. Verify six distinct observations,
   the selected positions, and the absence of actor or inventory columns.
   Recheck after a MariaDB daemon restart. The separate native veto listener
   applies to one test position only: that cell stays unchanged and has no
   post event or SQL row.
5. Repeat in `prism.qa.crops=default` (no production opt-in) and
   `prism.qa.crops=wrongca` (verified TLS, intentionally unrelated fixture CA).
   Gameplay should continue normally; neither run adds SQL rows. Do not turn
   off certificate checks. Forge discovery before its EULA gate is not a
   gameplay test. These checks do not establish full Prism parity.
