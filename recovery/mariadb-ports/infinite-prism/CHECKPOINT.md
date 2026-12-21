# Infinite Prism named lookup recovery

Source checkpoint only. Target: IGS repository commit
`e2f2919803109f683d5735f0a4e14254ebf3e519`. Fetch a clean checkout of that
commit and run `git apply --check /path/to/prism-lookup.patch`, then
`git apply /path/to/prism-lookup.patch`.

The patch adds a strict read-only command such as
`/prism lookup where p:Alice a:break r:16 since:1h`, retaining the original
positional lookup and rollback grammar. Radius is capped at 128 blocks, time at 7 days,
and results at the original 15 rows. The named player value accepts a username or UUID.
A returning lookup checks current authorization and the original player object and world.
It does not add pagination, audit IDs, SQL storage, or mutation commands.

Verified: clean apply against the pinned baseline; 22 checks on OpenJDK 21 against the
actual JSONL journal and Mojang-listed Gson 2.8.9 (official SHA-1
`8a432c1d6825781e21a02db2e2c33c5fde2833b9`). No loader compilation, live
command tests, gameplay, or distribution clearance. The fixture logger is not part of
the patch.

Run `bash checks/run-lookup-proof.sh /path/to/patched-checkout /path/to/gson-2.8.9.jar`.
The proof harness needs Java with the jdk.compiler module.
