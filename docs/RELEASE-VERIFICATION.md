# Prism and Progression release verification

[Operator guide](OPERATIONS.md) · [Prism commands](Prism.md) · [Progression testing notes](../InfiniteProgression/TESTING.md)

A successful Gradle build is not a runtime verification. Do not tag a release until the exact files selected for upload pass the checks below. Run the acceptance suite ten times on clean fixtures for each candidate and keep a record of every run. If the JAR or resource pack changes, earlier results do not count for the replacement.

## Freeze the candidates

- **Prism:** Download the per-target `Prism-test-…` Actions artifacts from one build run. Keep the exact JAR, `BUILD-INFO.txt`, and `SHA256SUMS.txt`. On Linux, run `sha256sum --check --strict SHA256SUMS.txt` after extracting each archive; on Windows use `Get-FileHash` and compare each file with the manifest.
- **Progression:** Use the per-loader artifacts from one successful [Progression workflow run](https://github.com/Infinite-Gaming-Servers/Infinite-Gaming-Custom-Mods/actions/workflows/infinite-progression.yml). Keep each selected JAR and its matching resource pack, and verify the included `SHA256SUMS`. Record the mod versions independently per loader; they need not match. Verify the source revision or identical project tree if the run precedes a documentation-only change.
- Record loader, Java, modpack or test-stack version, optional integrations, and SHA-256 before copying files to test instances. Never use production worlds, bots or writable databases. A copied world must point to an isolated database before starting.

## Prism: separate disposable worlds

Test Forge 1.19.2 and 1.20.1, plus Fabric and NeoForge 1.21.1. Document exactly which claim providers and versions were tested on each. On supported combinations, include the providers Infinite uses: Flan, Open Parties and Claims, FTB Chunks, and MineColonies where installed.

1. Start with a clean fixture. Confirm the JAR starts and automatic cleanup and mob removal are disabled by default.
2. Create test changes inside and outside claims using a real test account. Inspect the claim state and check that lookup attributes changes to that player in the correct dimension.
3. Preview rollback and verify it changes nothing. Confirm a normal rollback and verify claimed blocks are skipped. Separately test the explicit claimed permission using an authorized account. Verify unchanged audit targets still apply, and changed, unloaded, or unavailable targets are not edited.
4. Restore the supported rollback in the same server session and compare the fixture against its before-state. Verify a non-operator with lookup access cannot confirm or restore.
5. Verify cleanup preview is read-only. With disposable eligible drops and protected named items or mobs, confirm a cleanup removes only eligible entities. Test cancellation before the countdown expires.
6. Restart and verify the audit journal remains readable and the configured safety defaults remain in effect.

## Progression: isolated LuckPerms and playtime fixtures

Test Forge 1.20.1, Fabric 1.21.1, and NeoForge 1.21.1. Use a separate LuckPerms store with disposable records and a separate database when testing shared playtime.

1. Seed one regular player, one donor, and one staff member with known ranks and qualifying playtime. Include the appropriate track profile when testing CTE2 or Cobbleverse.
2. Use `infiniteprogression validate`, `infiniteprogression inspect <online-player>`, and a dry run. Confirm the expected rank for each account and verify the dry run writes no group changes.
3. Enable writes only in the isolated fixture. Verify a promotion adds or replaces only the configured progression group and preserves unrelated staff and donor memberships, effective prefix, and expected claim benefit.
4. Restart, reconnect, and repeat the check. Confirm promotion persists and duplicate login or repeated synchronization does not add duplicate credit or reapply side effects.
5. For shared playtime, compare known per-source totals across the test backends with the shared total. Test restart and repeated samples against the same isolated database. Do not share test credentials or configuration with production.
6. Verify the optional matching pack opens the rank book and that declining it leaves usable chat output. Confirm supported per-target claim integrations from actual server behavior, not just command output.

## Record and publish

For each run record candidate name and checksum, test stack, scenario, observed result, and log/screenshot reference. Record any skip as a skip, not a pass. If a supported target fails, stop promotion and correct it before testing another candidate. Release only the tested files, with a checksum manifest, install and rollback links, and known limitations.
