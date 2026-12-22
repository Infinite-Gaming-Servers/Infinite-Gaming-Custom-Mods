# Natural observations (Fabric 1.21.1)

Fabric can record the four narrow natural events below. The snow-melt lane also has [Forge and NeoForge adapters](../../../../verification/snowfade/README.md). Each listener leaves the vanilla result untouched and only queues a row after the corresponding native change has succeeded. None infers a player or provides a rollback inverse.

| Event | Qualifies | Does not qualify |
|---|---|---|
| [Snowfall](SNOW-FORM.md) | First stock snow layer on previously empty air in Snowy Plains, through the natural precipitation scheduler | Manual placement, thickening an existing layer |
| Ice formation | Stock exposed source water freezing to vanilla ice in Snowy Plains | Flowing water, a generic block update or a direct call to the precipitation helper |
| Snow melt | Stock snow layers melting to plain air on their own random tick at block light above 11 | Shoveling, replacing the snow, or invoking its random-tick method outside the scheduler |
| Crop growth | Wheat, carrots or potatoes advancing exactly one age on the natural scheduler | Planting, bonemeal, mature crops and other species |

Prism documents snowfall/freezing under **block-form** and melting under **block-fade** in its [action catalog](https://docs.prism-mc.org/actions/). These listeners do not cover either whole family. Natural crop growth is an Infinite Prism extension, not an upstream parity claim.

## Storage

Each lane is off by default. Choose the target MariaDB database, apply only its schema, and create a separate TLS-required, column-limited INSERT role for that lane. Do not grant schema administration, SELECT, UPDATE or DELETE to a writer.

| JVM property stem | Schema | Writable columns after the common columns |
|---|---|---|
| `infiniteprism.snowForm` | [First snow](snow-form-schema.sql) | `biome_key` |
| `infiniteprism.iceForm` | [Ice](ice-form-schema.sql) | `biome_key` |
| `infiniteprism.snowFade` | [Melt](snow-fade-schema.sql) | `layers_before` |
| `infiniteprism.growthAudit` | [Growth](natural-crops-schema.sql) | `crop_kind, old_age, new_age` |

The common writable columns are `observation_id, scope_id, event_ms, dimension, x, y, z`. The database assigns `event_id`. Give each enabled writer an owner-only POSIX properties file with exactly these keys: `host, port, database, user, password, caFile, scope`. Use absolute paths for the file and CA certificate, a hostname matching the database certificate, and a canonical UUID for the operator-defined scope. Set `<stem>.mode=verified-tls` and `<stem>.file=<absolute properties path>` as JVM system properties. No credentials belong in the JAR or on the command line.

Each writer has its own bounded queue. Storage rejection or a bad certificate creates a visible gap, not a local fallback or replay. A refused write is not proof that nothing happened. Changing one lane does not enable any other lane. Existing ClearLag configuration, protections and commands are unchanged.

The original IGS listener code records metadata, not Minecraft game source or upstream plugin code. The [source and dependency notices](SNOW-FORM-NOTICES.md) apply equally to the separately nested Connector/J used by these lanes.
