#!/usr/bin/env bash
# Runs the duel benchmark: every scripted opponent archetype, at every gear tier.
#
#   ./duel.sh            # 30 duels per row, 600-tick limit
#   ./duel.sh 100 600    # more seeds, same limit
#
# The output is a measurement, not an assertion. Assertions live in SelfTest.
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
"$java_bin" -cp "$out/classes" dev.arena.pvpai.dev.RunDuel "${1:-30}" "${2:-600}"
