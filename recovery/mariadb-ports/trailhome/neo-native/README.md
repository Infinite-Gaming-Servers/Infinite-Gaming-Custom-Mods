# Trailhome NeoForge dedicated lifecycle, single-realm qualification

This is source and isolated native test proof, **not an installable JAR** or a
full port. Targets Minecraft 1.21.1, NeoForge 21.1.250 and Java 21. The common
baseline is Apache-2.0 HuskHomes commit
`e214eb17c6c45ea1388e62ce09eab447f876e328`, with the prior reviewed
`trailhome-mariadb-atomic.patch` (`3a1ad3ce6da05a2eca6a6160141d564c156d742b6e2c5e36eba4891fe3ade491`).

## Implemented

- The real dedicated mod constructs the original common services from native
  NeoForge lifecycle events; commands register through RegisterCommandsEvent.
- Existing HuskHomes command names, owner UUIDs, config location, database
  schema, positions and namespace are retained. Namespaced aliases do not
  disturb existing third-party or vanilla roots.
- Native player lifecycle supplies real online actors scoped to their exact
  login object. DB work is bounded to a worker; world access, relocation,
  audiences and native event dispatch are routed onto the server thread.
- Explicit MariaDB is required with full hostname verification, no fallback and
  no recursive symlink acceptance claim. The old configuration file is read
  with NOFOLLOW_LINKS on the file and is not rewritten. Unresolved command
  sources are not console. Cross-server and economy configuration deliberately
  refuse startup instead of silently degrading.
- Original database SQL/schema and existing atomic transfer source remain; the
  single-realm proof does not activate any Redis/Velocity or inbound transfer
  orchestration. Production permissions and compatibility hooks need wider
  acceptance tests; fallback is the original named regular/operator policy
  for known command nodes, with optional explicit LuckPerms decisions.

## Reproduce qualification

Use ModDevGradle 2.0.147, JDK 21 and the official NeoForge 21.1.250 server
toolchain. Obtain the pinned upstream source archive, patched common source
and verified original Fabric 1.21.1 release binary from the prior Fabric
qualification checkpoint. The latter is only the published source of the
loader-neutral common classes and vetted library input archives; **no Fabric
entrypoint is launched**. Use `INPUTS-SHA256SUMS` to identify and verify all
private compile/proof inputs. Keep third-party JARs out of this checkout when
publishing the source/proof. The original common archive goes in
`libraries/common.jar`; dependencies listed under `libraries/game/` are
nested entries of that upstream distribution or the original Adventure 4.17
classpath, kept private for qualification. Runtime Connector/J 3.5.11 is
resolved via normal exact Jar-in-Jar metadata. The fixture deliberately
aggregates selected libraries into its dev runtime to avoid split-package
conflicts. Production packaging must replace or review that bridge with
properly pinned, attributable modules and sources.

Generate the synthetic template with `python3 generate-test-structure.py`.
Seed `lab/config/huskhomes/config.yml` from a **fresh synthetic** upstream
config, never live data; set `lab/eula.txt` to `eula=false`. Use
`run-neo-maria-lab.sh` with the signed Debian MariaDB 11.8.9 lab tooling and
official ModDev Gradle launcher (environment variables named in the script).
It starts its own temporary loopback TLS database, checks its own process
before sending SQL, and restores the synthetic config on exit. It does not
accept an EULA or attach production services. The GameTest opens an embedded
native Survival player session; it is not a real player's account.

## Remaining release gates

Reviewed production dependency packaging and corresponding sources/notices;
fresh install and migrated operator rollout checks; permission integrations on
actual modpacks; Forge build/testing; authenticated cross-server movement,
exact inbound settlement and Redis/Velocity recovery; upstream optional
integrations. Do not distribute any proof classes, world, database or config
files, local input JARs, or raw runtime logs.
