#!/usr/bin/env bash
set -euo pipefail
vend=$(realpath "${F120_VENDOR:?exact verified Forge 1.20.1-47.4.23 SDK}")
j17=$(realpath "${F120_J17:?exact verified Java17}")
j21=$(realpath "${F120_J21:?exact compiler JDK21}")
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
legacy=$(sed -n 's/^-DlegacyClassPath=//p' "$f/unix_args.txt")
test -n "$legacy"
IFS=: read -ra deps <<<"$legacy"
cp=""
for n in "${deps[@]}";do
 [[ "$n" == libraries/* && "$n" != *..* && -f "$vend/server/$n" ]]
 cp+=":$vend/server/$n"
done
cp+=":$libs/net/minecraftforge/javafmllanguage/1.20.1-47.4.23/javafmllanguage-1.20.1-47.4.23.jar"
cp+=":$libs/net/minecraftforge/fmlcore/1.20.1-47.4.23/fmlcore-1.20.1-47.4.23.jar"
