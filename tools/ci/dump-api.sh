#!/usr/bin/env bash
# Prints the public API of the Minecraft classes this mod touches, straight from the jar Loom
# resolved. Used by CI to report exact member names back to the pull request.
#
# Why: the authoring sandbox cannot download Minecraft, so the only source of truth for a 26.3
# signature it has is the compiler's own error output. `javap` turns "cannot find symbol" into a
# concrete list of what does exist, which is one CI round trip instead of many.
set -uo pipefail

jar=""
shopt -s nullglob
for base in "$HOME/.gradle/caches/fabric-loom" "$HOME/.gradle/caches/modules-2"; do
  for candidate in "$base"/**/*minecraft*.jar; do
    case "$candidate" in
      *-sources.jar|*javadoc*) continue ;;
    esac
    if unzip -l "$candidate" 2>/dev/null | grep -q "net/minecraft/client/Minecraft.class"; then
      jar="$candidate"
      break 2
    fi
  done
done
if [[ -z "$jar" ]]; then
  echo "could not locate a remapped Minecraft jar; looked in ~/.gradle/caches"
  exit 1
fi
echo "jar: $jar"
echo

classes=(
  net.minecraft.client.Minecraft
  net.minecraft.client.gui.screens.Screen
  net.minecraft.client.Options
  net.minecraft.client.gui.screens.ChatScreen
  net.minecraft.world.entity.LivingEntity
  net.minecraft.world.entity.player.Player
  net.minecraft.resources.ResourceKey
  net.minecraft.resources.Identifier
  com.mojang.blaze3d.platform.InputConstants
  com.mojang.blaze3d.platform.InputConstants\$Type
  net.minecraft.client.KeyMapping
)

for c in "${classes[@]}"; do
  echo "### $c"
  javap -classpath "$jar" -public "$c" 2>/dev/null \
    | grep -viE "^(Compiled from|}$)" \
    | sed 's/^ *//' \
    | grep -iE "screen|swing|location|hideGui|clearWidgets|clearAndInit|ChatScreen|KEY_|INPUT|animated|hand|mouse" \
    || echo "(no matching members, or class not found)"
  echo
done
