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
for c in net.minecraft.client.input.KeyEvent net.minecraft.client.input.MouseButtonEvent \
         net.minecraft.client.input.MouseButtonInfo net.minecraft.client.input.InputWithModifiers \
         net.minecraft.client.input.CharacterEvent net.minecraft.client.gui.components.events.ContainerEventHandler \
         net.minecraft.client.gui.screens.Screen net.minecraft.network.chat.Component \
         net.minecraft.client.gui.components.Button\$Builder; do
  echo
  echo "### $c"
  javap -classpath "$jar" -p "$c" 2>/dev/null | grep -vE "^(Compiled from|\}|  static \{)" || echo "(missing)"
done
