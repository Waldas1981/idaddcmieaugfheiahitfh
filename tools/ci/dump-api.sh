#!/usr/bin/env bash
# Prints the real API of the Minecraft classes this mod touches, straight from the jar Loom
# resolved. Used by CI to report exact member names back to the pull request.
#
# Why: the authoring sandbox cannot download Minecraft, so the only ground truth for a 26.3
# signature it has is the compiler's own output. `javap` turns "cannot find symbol" into a concrete
# list of what does exist, which is one CI round trip instead of many.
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

# The UI-facing classes. These are the ones the panel has to drive, and guessing any of their
# signatures is what produced a dashboard that could never open.
classes=(
  net.minecraft.client.Minecraft
  net.minecraft.client.gui.screens.Screen
  net.minecraft.client.gui.screens.ChatScreen
  net.minecraft.client.gui.GuiGraphicsExtractor
  net.minecraft.client.gui.Font
  net.minecraft.client.gui.components.Renderable
  net.minecraft.client.gui.components.events.GuiEventListener
  net.minecraft.client.gui.components.AbstractWidget
  net.minecraft.client.gui.components.AbstractButton
  net.minecraft.client.gui.components.Button
  net.minecraft.client.gui.components.EditBox
  net.minecraft.client.gui.components.Tooltip
  net.minecraft.client.input.KeyEvent
  net.minecraft.client.input.MouseButtonEvent
  net.minecraft.client.MouseHandler
  net.minecraft.client.KeyMapping
  net.minecraft.network.chat.Component
  com.mojang.blaze3d.platform.Window
  net.minecraft.client.multiplayer.ClientLevel
  net.minecraft.client.multiplayer.ClientChunkCache
  net.minecraft.world.level.Level


# Minecraft and Screen are printed in full, private members included: whether a private `screen`
# field still exists decides how the mod tracks an open menu, and filtering it out is what hid that
# question the first time.
for c in "${classes[@]}"; do
  echo "### $c"
  case "$c" in
    net.minecraft.client.Minecraft|net.minecraft.client.gui.screens.Screen)
      javap -classpath "$jar" -p "$c" 2>/dev/null \
        | grep -vE "^(Compiled from|\}|  static \{)" \
        || echo "(class not found)"
      ;;
    *)
      javap -classpath "$jar" -p "$c" 2>/dev/null \
        | grep -vE "^(Compiled from|\})" \
        | grep -vE "^ +(private|static \{)" \
        || echo "(class not found)"
      ;;
  esac
  echo
done
