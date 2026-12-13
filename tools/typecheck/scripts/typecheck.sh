#!/usr/bin/env bash
# Offline type check for the PvP AI mod.
#
#   ./typecheck.sh core   # src/main only: pure Java, no stubs, no Minecraft
#   ./typecheck.sh all    # src/main + src/client, compiled against tools/typecheck/stubs
#
# Requires: Java 25 and an Eclipse compiler jar (ECJ_JAR, or found next to this script).
set -euo pipefail

here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
root="$(cd "$here/../../.." && pwd)"
mode="${1:-all}"

java_bin="${JAVA:-java}"
ecj="${ECJ_JAR:-}"

if [[ -z "$ecj" ]]; then
  for candidate in "$here"/ecj*.jar /usr/share/java/ecj*.jar /usr/share/eclipse/plugins/org.eclipse.jdt.core.compiler.batch*.jar; do
    [[ -e "$candidate" ]] && ecj="$candidate" && break
  done
fi

if [[ -z "$ecj" || ! -e "$ecj" ]]; then
  echo "No Eclipse compiler jar found. Set ECJ_JAR=/path/to/ecj.jar (any version that supports Java 25)." >&2
  exit 2
fi

out="$(mktemp -d)"
list="$out/sources.txt"
: > "$list"

if [[ "$mode" == "core" ]]; then
  find "$root/src/main/java" -name '*.java' >> "$list"
else
  find "$root/tools/typecheck/stubs/src" -name '*.java' >> "$list"
  find "$root/src/main/java" -name '*.java' >> "$list"
  find "$root/src/client/java" -name '*.java' >> "$list"
fi

echo "type-checking $(wc -l < "$list") files (mode: $mode)"
"$java_bin" -jar "$ecj" -source 25 -target 25 -nowarn -d "$out/classes" @"$list"
echo "OK: no compilation errors"
