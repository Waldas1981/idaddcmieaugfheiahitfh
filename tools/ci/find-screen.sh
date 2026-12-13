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
mkdir -p /tmp/mcx && rm -rf /tmp/mcx/* 
unzip -q -o "$jar" 'net/minecraft/client/*' -d /tmp/mcx 2>/dev/null
echo "--- classes whose constant pool mentions a Screen getter/field ---"
grep -rl --include=*.class "getScreen" /tmp/mcx | head -20
echo "--- javap of GameRenderer (screen mentions) ---"
javap -classpath "$jar" -p net.minecraft.client.renderer.GameRenderer 2>/dev/null | grep -i screen | head -20
