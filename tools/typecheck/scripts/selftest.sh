#!/usr/bin/env bash
# Compiles and runs the dependency-free AI core tests (dev.arena.pvpai.dev.SelfTest).
# Needs Java 25 and an Eclipse compiler jar; no Minecraft, no Gradle, no network.
set -euo pipefail
here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
root="$(cd "$here/../../.." && pwd)"
java_bin="${JAVA:-java}"
ecj="${ECJ_JAR:-}"
if [[ -z "$ecj" ]]; then
  for candidate in "$here"/ecj*.jar /usr/share/java/ecj*.jar /usr/share/eclipse/plugins/org.eclipse.jdt.core.compiler.batch*.jar; do
    [[ -e "$candidate" ]] && ecj="$candidate" && break
  done
fi
[[ -n "$ecj" && -e "$ecj" ]] || { echo "Set ECJ_JAR=/path/to/ecj.jar" >&2; exit 2; }
out="$(mktemp -d)"; list="$out/src.txt"
find "$root/src/main/java" -name '*.java' > "$list"
"$java_bin" -jar "$ecj" -source 25 -target 25 -nowarn -d "$out/classes" @"$list"
"$java_bin" -cp "$out/classes" dev.arena.pvpai.dev.SelfTest

# The panel's input path: hit-testing, press/release, slider drag and wheel. Plain Java, no client.
echo
echo "== panel input =="
"$java_bin" -cp "$out/classes" dev.arena.pvpai.dev.UiTest
