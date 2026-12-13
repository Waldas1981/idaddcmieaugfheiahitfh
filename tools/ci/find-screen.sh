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
echo "### net.minecraft.client.MouseHandler"
javap -classpath "$jar" -p net.minecraft.client.MouseHandler 2>/dev/null | grep -iE "screen|setScreen|private.*Screen" | head -20
echo
echo "### every client class with a member whose type is Screen"
for c in $(unzip -Z1 "$jar" 'net/minecraft/client/*.class' 'net/minecraft/client/*/*.class' 2>/dev/null | sed 's/\.class$//' | sed 's|/|.|g' | grep -v '\$' | head -400); do
  out=$(javap -classpath "$jar" -p "$c" 2>/dev/null \
        | grep -E "^  (public|protected|private).*(screens\.Screen[ ;)]|screens\.Screen$)" \
        | grep -vE "ScreenEffect|DebugScreen|screenEffect" )
  if [[ -n "$out" ]]; then
    echo "--- $c"
    echo "$out" | head -6
  fi
done
