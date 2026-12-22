# Crates qualification package checks

These checks distinguish a detached custody library from its QA JAR and its development-mapped input. Passing is **not** permission to open a crate, accept a physical key, grant a reward, or deploy the archive.

The five native witness build scripts and the isolated planner check the packaged output, not just a classes directory or a listing. Each companion has a small explicit inventory. Missing members, duplicate names, extra resources/classes, and an incorrect Java target fail. The 1.20.1 physical diagnostic also pins its nested SnakeYAML archive and JarJar declaration. Removing or adding an intentional class requires updating the profile. Forge and NeoForge do not use the same runtime names: the designated saved-item witness must actually invoke the expected item-reader, count, identity, and size signatures in its loader's namespace. Inspecting active call instructions avoids accepting a mixed namespace just because one valid symbol exists, or rejecting a correctly remapped JAR because the compiler's unused constant-pool entries survived.

The three native browser stock runners now explicitly fail if their captured output contains a startup/ready marker. This replaces shell statements of the form `! grep ...`; negation is exempt from Bash's `errexit`, so those old statements did not enforce an absence check. Keep the separate checks for positive mod discovery, the unchanged EULA refusal, and the NeoForge double-owner loading refusal. A clean-looking log alone is not a successful loader test.

## Reproduce

After running the existing module build procedures and stock checks with **eula=false**, from `ExcellentCrates/` run:

```sh
python3 verification/test_crates_boundaries.py \
  --custody native-custody --browser native-browser \
  --planner native-custody/offer-planner/build/held-offer-planner.jar \
  --javap "$JAVA_HOME/bin/javap"
```

Use JDK 21's `javap` for this cross-version check. No server is started and no database, player data or network is used by the regression suite. It reads the previously built qualification artifacts and their logs, then creates deliberately incorrect **temporary archive copies** to verify rejection. For a single guard, see `python3 verification/crates_boundaries.py --help`.

**Evidence:** 33 labeled assertions passed on the retained cloud fixtures: six real qualification packages (five native witnesses and the held planner), four archived loader logs, four real detached test archives rejected, two real Forge named inputs rejected, plus package/ABI/log negative controls. This is not 33 new gameplay tests, a full ABI proof, or a newly booted server. The scopes and active commands were not changed.

Verification code: Infinite Gaming Servers, GPL-3.0-only; see [COPYING](../native-custody/offer-planner/COPYING). No third-party binaries or generated artifacts are distributed here.
