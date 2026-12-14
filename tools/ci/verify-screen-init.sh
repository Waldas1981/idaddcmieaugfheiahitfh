#!/usr/bin/env bash
# Prints the bytecode of the two Screen methods that decide whether registered widgets are drawn
# and clicked, so the mod's assumptions about them are checked against the real class rather than
# remembered from an older Minecraft version.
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
echo "### Screen.init(int,int) - does it call init()?"
javap -classpath "$jar" -p -c net.minecraft.client.gui.screens.Screen 2>/dev/null \
  | awk '/public final void init\(int, int\)/,/^$/ {print}'
echo
echo "### Screen.extractRenderState(int,int,float) - does it draw children?"
javap -classpath "$jar" -p -c net.minecraft.client.gui.screens.Screen 2>/dev/null \
  | awk '/public void extractRenderState\(net.minecraft.client.gui.GuiGraphicsExtractor, int, int, float\)/,/^$/ {print}'
echo
echo "### does Screen implement Renderable itself?"
javap -classpath "$jar" -p net.minecraft.client.gui.screens.Screen 2>/dev/null | head -2
