# Third-party materials

- Skillwork's noncombat progression design refers to mcMMO, copyright its upstream authors. The pinned source and GPL text are described in README.md. This preview implements only a bounded ordinary-gathering subset.
- The binary build declares the unmodified MariaDB Connector/J 3.5.11 as a separate Jar-in-Jar dependency. The vendor binary does not carry the license text, so the upstream LGPL-2.1 license is supplied in licenses/MariaDB-Connector-J-LGPL-2.1.txt alongside the intact vendor archive. [Exact upstream source release](https://github.com/mariadb-corporation/mariadb-connector-j/releases/tag/3.5.11). Do not remove or replace that archive silently.
- Minecraft and the NeoForge loader are external runtime prerequisites and are not copied into the preview binary.
