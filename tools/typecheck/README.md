# Offline type-check harness (`tools/typecheck`)

**The files in `stubs/` are not Minecraft.** They are minimal stand-in declarations of the small
part of the 26.3 client + Fabric API surface this mod touches, written so the project can be
type-checked in an environment with no Minecraft jars, no Maven access and no Gradle.

They exist for one reason: the environment this mod was authored in could not download
`minecraft-26.3.jar` or `fabric-api`, and shipping unverified code is worse than shipping nothing.
Compiling against these declarations catches the class of mistakes a compiler would catch — a typo'd
method, a wrong import, a changed signature, a missing branch — **it does not** prove the real
Minecraft API matches. Every stub was written from Fabric's own `26.3` branch sources or from
Yarn's 1.21.11 mappings, and where those disagree with a guess, the code follows them.

## What is actually verified

| Check | Command | Result |
| --- | --- | --- |
| AI core compiles (real Java, `javac`-equivalent `ecj`, source/target 25) | `scripts/typecheck.sh core` | **passes**, 0 errors |
| AI core self-tests run | `./gradlew runSelfTest` or `scripts/selftest.sh` | **76 / 76 pass** |
| Whole mod (core + client) compiles against the stubs | `scripts/typecheck.sh all` | **passes**, 0 errors |
| Whole mod compiles against real 26.3 jars | `./gradlew build` | **not run** — needs the real jars |

## Using it

```bash
tools/typecheck/scripts/typecheck.sh core   # src/main only, needs nothing but Java 25
tools/typecheck/scripts/typecheck.sh all    # src/main + src/client against stubs/
```

The script downloads nothing; point `ECJ_JAR` at any Eclipse compiler jar (`ecj`, or
`org.eclipse.jdt.core.compiler.batch` shipped inside jdt.ls) and it will use it.

## Keeping the stubs honest

If a stub and the real game disagree, the game wins: the stub is wrong and should be fixed. Each
stub file lists only what the mod calls, so a signature error shows up here as a *stub* change to
review rather than silently compiling against a fiction.
