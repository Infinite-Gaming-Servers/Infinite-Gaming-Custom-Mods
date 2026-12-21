# NeoForge command adapter source checkpoint

There is no standalone mod in this directory. NeoForge 1.21.1 must provide
an actual server lifecycle and a resolver for native player and console users.
This source checkpoint focuses on registering unmodified HuskHomes common
commands from NeoForge's RegisterCommandsEvent.

It keeps plain historical aliases and the existing huskhomes namespace, but
never overwrites an already-registered vanilla or third-party root. It delegates
permissions and actor identity to the future runtime, rechecks authorization when
executing or suggesting, and refuses unresolved command sources (instead of
treating them as console). Existing HuskHomes command execution and arguments
remain in the common code.

The fixture used exact official NeoForge 21.1.250 universal and event bus 8.0.5
classes with remapped official Mojang 1.21.1 APIs and the exact verified patched
HuskHomes common classes. It bootstrapped vanilla registries, constructed the
genuine NeoForge event, registered on real Brigadier and drove commands from
synthetic stacks. The test invoked the adapter directly: it did not boot a
NeoForge loader, install a mod, log in a player, or accept an EULA.
The future lifecycle must subscribe this adapter and provide the production
permission resolver, world/player support, database configuration/lifecycle,
and authenticated network broker before claiming deployability.

MC inputs: the original Mojang 1.21.1 server and matching official mappings.
Extract its nested server jar and use official AutoRenamingTool 2.0.4:
`java -jar art.jar --input server-obfuscated.jar --output server-named.jar --map
server-mappings.txt --reverse --threads 3`. Compile with JDK 21 against the
named server, official NeoForge universal jar, bus jar, and verified HuskHomes
common dependencies. The fixture classpath also uses upstream Adventure services
from the separate local Fabric qualification input, only for common class
resolution; the actual NeoForge deployment should package NeoForge-native
Adventure and permission providers. No game binaries belong in a source
checkpoint.
