#!/usr/bin/env bash
set -euo pipefail
vend=$(realpath "${F120_VENDOR:?exact verified Forge 1.20.1-47.4.23 SDK}")
j17=$(realpath "${F120_J17:?exact verified Java17}")
j21=$(realpath "${F120_J21:?exact compiler JDK21}")
driver=$(realpath "${F120_CONNECTOR:?exact Connector/J}")
libs="$vend/server/libraries"
m="$libs/net/minecraft/server/1.20.1-20230612.114412"
f="$libs/net/minecraftforge/forge/1.20.1-47.4.23"
patched="$f/forge-1.20.1-47.4.23-server.jar"
vanilla="$m/server-1.20.1-20230612.114412-srg.jar"
universal="$f/forge-1.20.1-47.4.23-universal.jar"
extra="$m/server-1.20.1-20230612.114412-extra.jar"
fart="$libs/net/minecraftforge/ForgeAutoRenamingTool/0.1.22/ForgeAutoRenamingTool-0.1.22-all.jar"
named1="$vend/build/forge-named.jar"; named2="$vend/build/vanilla-named.jar"
mapping="$vend/build/to-srg.tsrg"
printf '%s  %s\n' f048c6699603581f1d7b77769a83299118846cd3 "$patched" | sha1sum -c --status -
printf '%s  %s\n' 42604178b9e57ec08ee0035079961516f086e455d0141f0b22c6eff29fb2fff4 "$driver" |sha256sum -c --status -
legacy=$(sed -n 's/^-DlegacyClassPath=//p' "$f/unix_args.txt")
test -n "$legacy"
IFS=: read -ra deps <<<"$legacy"
cp=""
for n in "${deps[@]}";do
 [[ "$n" == libraries/* && "$n" != *..* && -f "$vend/server/$n" ]]
 cp+=":$vend/server/$n"
done
cp+=":$libs/net/minecraftforge/javafmllanguage/1.20.1-47.4.23/javafmllanguage-1.20.1-47.4.23.jar"
yaml=$(realpath "${F120_YAML:?exact unmodified SnakeYAML Engine 2.10}")
printf '%s  %s\n' c99d9fd66c7c251d881a9cd95089b7c8044c29a1b02983d7036981bd4354ec37 "$yaml" |sha256sum --check --status
