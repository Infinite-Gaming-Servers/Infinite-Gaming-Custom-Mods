#!/usr/bin/env bash
set -euo pipefail
vend=$(realpath "${F119_VENDOR:?exact verified Forge 1.19.2-43.5.2 SDK}")
j17=$(realpath "${F119_J17:?exact verified Java17}")
j21=$(realpath "${F119_J21:?exact compiler JDK21}")
driver=$(realpath "${F119_CONNECTOR:?exact Connector/J}")
libs="$vend/server/libraries"
m="$libs/net/minecraft/server/1.19.2-20220805.130853"
f="$libs/net/minecraftforge/forge/1.19.2-43.5.2"
patched="$f/forge-1.19.2-43.5.2-server.jar"
vanilla="$m/server-1.19.2-20220805.130853-srg.jar"
universal="$f/forge-1.19.2-43.5.2-universal.jar"
extra="$m/server-1.19.2-20220805.130853-extra.jar"
fart="$libs/net/minecraftforge/ForgeAutoRenamingTool/0.1.22/ForgeAutoRenamingTool-0.1.22-all.jar"
named1="$vend/build/forge-named.jar"; named2="$vend/build/vanilla-named.jar"
mapping="$vend/build/to-srg.tsrg"
printf '%s  %s\n' 611610e51d79e69dce52ef3816983f71e19fd345 "$patched" | sha1sum -c --status -
printf '%s  %s\n' 42604178b9e57ec08ee0035079961516f086e455d0141f0b22c6eff29fb2fff4 "$driver" |sha256sum -c --status -
legacy=$(sed -n 's/^-DlegacyClassPath=//p' "$f/unix_args.txt")
test -n "$legacy"
IFS=: read -ra deps <<<"$legacy"
cp=""
for n in "${deps[@]}";do
 [[ "$n" == libraries/* && "$n" != *..* && -f "$vend/server/$n" ]]
 cp+=":$vend/server/$n"
done
cp+=":$libs/net/minecraftforge/javafmllanguage/1.19.2-43.5.2/javafmllanguage-1.19.2-43.5.2.jar"
