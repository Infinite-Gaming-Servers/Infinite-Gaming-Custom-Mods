# Opt-in player activity metadata (Fabric 1.21.1)

Four independent observers record limited metadata after vanilla confirms a qualifying action. They do not change action results, restore game state, or read container slots. The database records the actor UUID, dimension and block position, time, scope, and the fields below. **Sign text is not stored.** Use separate restricted database roles, limit who can read these records, and choose a retention policy suitable for your server.

| Activity | Observed scope | Extra metadata | Schema |
|---|---|---|---|
| Edit sign | A current non-spectator player edits a supported unwaxed vanilla oak standing or wall sign; the submitted side's text actually changes | Front or back only | [Sign](sign-activity-schema.sql) |
| Open inventory | Main-hand interaction actually opens a new stock barrel or single ordinary chest menu | Barrel or single chest | [Inventory](open-activity-schema.sql) |
| Use door/trapdoor | Supported main-hand use changes an ordinary oak door or oak trapdoor to its opposite open state | Door/trapdoor, hit half, new open state | [Block use](block-activity-schema.sql) |
| Use bucket | A supported Survival player fills or empties a vanilla water/lava bucket and the expected stock source-block transition occurs | Water/lava, fill/empty | [Bucket](bucket-activity-schema.sql) |

A player standing nearby, a directly modified block, redstone, a change from another mod, a canceled or ambiguous action, or a natural event is not sufficient evidence. There is no fallback journal or replay of writes missed during an outage. The four [natural-event lanes](NATURAL-AUDIT.md) have separate configuration and do not infer a player.

## Enable a lane

Use the properties file format and verified-TLS setup in [Natural observations](NATURAL-AUDIT.md#storage). Set **both** `<stem>.mode=verified-tls` and `<stem>.file=<absolute owner-only properties file>` as JVM properties; neither a file path nor a mode alone enables the writer. Use the corresponding schema and grant only INSERT on named metadata columns, excluding the auto-generated `event_id`.

| Sign | Inventory open | Oak block use | Water/lava buckets |
|---|---|---|---|
| `infiniteprism.signAudit` | `infiniteprism.inventoryOpen` | `infiniteprism.blockUse` | `infiniteprism.bucketAudit` |

These are original IGS metadata observers. See the [source and dependency notices](SNOW-FORM-NOTICES.md) for the separately loaded MariaDB driver.
