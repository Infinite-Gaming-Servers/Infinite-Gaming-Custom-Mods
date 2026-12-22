# Trailhome native source overlay

This is the recovery source for Trailhome's MariaDB-backed server mod. The patches target [HuskHomes 4.11.2](https://github.com/WiIIiam278/HuskHomes/tree/e214eb17c6c45ea1388e62ce09eab447f876e328). They preserve the common code and independent loader adapters, rather than four copies of the same database and teleport logic.

| Patch | Source |
| --- | --- |
| 01-common | MariaDB database provider and DDL, home/warp creation, caller-only home directory and scoped deletion, self-owned home renaming, descriptions and relocation, direct saved positions, teleport requests and warmups, scoped warp directory, operator warp renaming, description editing and relocation, confirmed bulk deletion |
| 02-forge119 | Forge 1.19.2 native commands, events, players, tasks and mod descriptor |
| 03-forge120 | Forge 1.20.1 native commands, events, players, tasks and mod descriptor |
| 04-neoforge121 | NeoForge 1.21.1 adapters, including custom-dimension spawn isolation |
| 05-fabric121 | Fabric 1.21.1 intermediary-namespace saved-location and spawn helpers, with tools for wiring the pinned upstream adapter |

Operator `/editwarp <name-or-uuid> description <text>` changes only that local warp's description. It preserves the upstream edit event and name/UUID addressing. A cancelled event, a concurrent description change or shared metadata cannot overwrite the stored text. A failed database write does not produce a success message.

Operator `/editwarp <name-or-uuid> rename <new-name>` keeps the same warp ID, dimension, coordinates and description. The local server can rename only its own warp. Names stay unique across the global warp directory; an existing warp name that differs only by case still counts as taken. Renames serialize with other direct saved-position writes and cannot overwrite an edit made while an event listener was running.

Operator `/editwarp <name-or-uuid> relocate` moves a locally hosted warp to the acting player's witnessed position, including dimension and facing. Console callers cannot supply a location. The warp keeps its ID, name and description. If a saved back location or another record still uses the old coordinates, those coordinates stay intact; an unreferenced old coordinate is reclaimed only when the entire update commits. A cancelled event or position changed while an event listener was running cannot complete the move.

A player can rename their own local home with `/edithome <name-or-uuid> rename <new-name>`. A self-qualified name is also accepted. This direct rename works within the acting player's UUID and server: it does not resolve another person's home through a staff permission. It keeps the home's saved location, ID and visibility unchanged, and checks name conflicts only in that owner's home namespace. An unavailable database returns an error rather than a false confirmation.

To move a home without deleting and recreating it, stand at the new spot and use `/edithome <name-or-uuid> relocate`. This changes only your own local home, preserving its ID, label, visibility, and previous travel history. The saved destination includes the dimension and direction you are facing. A cancelled or redirected edit does not move your home. If the coordinates change while the edit event is running, reopen the editor rather than overwriting the newer location.

Use `/edithome <name-or-uuid> description <text>` to describe your own home on this server. Multiword descriptions are supported. The database holds up to 255 characters; the server's existing description rules still apply. A note cannot overwrite a different description saved during the edit, or change another record that shares its metadata. Explicitly cancelled home edits leave the old note, name, and location in place.

Use `/homes [page]` or `/homelist [page]` to browse your own homes on the current server. An optional self-name before the page is accepted. Labels are sorted by name, with a stable tie-breaker; use the page links to browse. Each request rereads the local directory so a rename appears on the next page you open. A working empty list and a database outage have different messages. This direct directory deliberately does not look up other players, even for staff or the console.

Use `/delhome <name-or-uuid>` to remove one of your homes on this server. To remove all your local homes, type `/delhome all confirm` exactly; `/delhome all` only shows the warning. A self-qualified name or a UUID can select a home literally named `all` without selecting the whole directory. A cancelled event, changed target set, or failed database write will not produce a success count. Shared warp metadata and coordinates still used for travel history are retained. The direct operation requires the expected MariaDB schema, enforced foreign keys, durable InnoDB and TLS. A bulk request above 4,096 local homes is refused; use individual deletions instead.

## Reconstruct the source

From a clean upstream checkout at the pinned commit, run:

```sh
python3 /path/to/Trailhome/port/recovery/apply.py
```

The helper checks the source revision, working tree and patch hashes before making changes. All paths stay in the upstream checkout. Do not apply the separate warp-directory increment on top: it is already included here. Original upstream code not changed by these patches stays in the upstream repository; native additions are under `trailhome/`.

The common and native sources were compiled against the four target loader APIs: Forge 43.5.2 and 47.4.23 with Java 17 output; NeoForge 21.1.250 and Fabric 1.21.1 with Java 21. This is source recovery, not a standalone distribution build. It does not ship vendor inputs or replace upstream's packaging with a finished four-loader release pipeline. Compile checks are not a substitute for gameplay testing.

See [NOTICE](NOTICE) and [LICENSE](LICENSE).
