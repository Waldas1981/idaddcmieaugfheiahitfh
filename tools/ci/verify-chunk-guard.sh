#!/usr/bin/env bash
# Prints the Level methods that answer "is this chunk loaded on the client", so the freeze fix is
# built on the real 26.3 API instead of a remembered one.
set -uo pipefail
jar=""
shopt -s nullglob globstar
for base in "$HOME/.gradle/caches/fabric-loom" "$HOME/.gradle/caches/modules-2"; do
  for candidate in "$base"/**/*minecraft*.jar; do
    case "$candidate" in *-sources.jar|*javadoc*) continue ;; esac
    if unzip -l "$candidate" 2>/dev/null | grep -q "net/minecraft/client/Minecraft.class"; then jar="$candidate"; break 2; fi
  done
done
echo "jar=$jar"
echo
for c in net.minecraft.world.level.Level net.minecraft.client.multiplayer.ClientLevel; do
  echo "### $c — methods mentioning loaded/chunk"
  javap -classpath "$jar" -p "$c" 2>/dev/null | grep -iE "loaded|chunk" | head -20 || echo "(none)"
  echo
done
