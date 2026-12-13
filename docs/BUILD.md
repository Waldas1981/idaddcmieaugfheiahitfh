# Building and troubleshooting

## Requirements

* **JDK 25** (Minecraft 26.3 requires Java 25; compiling with an older JDK will fail).
* Network access to `maven.fabricmc.net`, `libraries.minecraft.net`, `repo1.maven.org` and
  `services.gradle.org` — Loom downloads Mojang's libraries during the first configuration.
* No IDE is required; the Gradle wrapper handles everything else.

## Verify without Gradle

If Gradle cannot reach the network, `tools/typecheck` reproduces the checks the author ran: it
compiles the AI core for real, runs the core tests, and type-checks the whole mod against
`tools/typecheck/stubs` (a hand-written stand-in for the 26.3 API, never shipped).

```bash
tools/typecheck/scripts/typecheck.sh core
tools/typecheck/scripts/selftest.sh
tools/typecheck/scripts/typecheck.sh all
```

## Commands

```bash
./gradlew runSelfTest    # runs the dependency-free AI core tests (no Minecraft needed)
./gradlew build          # compiles both source sets and remaps the jar
./gradlew runClient      # launches a development client
```

Outputs:

* `build/libs/pvpai-0.1.0.jar` — the mod
* `build/libs/pvpai-0.1.0-sources.jar` — sources

## Project structure notes

* `src/main` holds the Minecraft-independent AI plus the common half of the mod.
* `src/client` holds everything that touches Minecraft classes; `loom.splitEnvironmentSourceSets()`
  is enabled, so client code cannot leak into the server jar.
* The mod is declared `"environment": "client"` in `fabric.mod.json` and has no server entrypoint.

## Troubleshooting

**`Unsupported class file major version` / `invalid release 25`**
Your Gradle JVM is too old. Set `JAVA_HOME` to a JDK 25 before running the wrapper, or set
`org.gradle.java.home` in `gradle.properties`.

**`Could not resolve com.mojang:minecraft:26.3`**
Loom could not reach Mojang's or Fabric's repositories. Check the network, then run
`./gradlew --refresh-dependencies build`.

**`No matching variant of net.fabricmc.fabric-api:fabric-api:0.169.0+26.3`**
The Fabric API build for 26.3 has moved on. Replace `fabric_api_version` in `gradle.properties`
with the newest `…+26.3` entry from
`https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/maven-metadata.xml`.

**`KeyMapping.Category` or `KeyMappingHelper` not found**
`fabric-key-mapping-api-v1` changed in the 26.x series. The code uses
`KeyMappingHelper.registerKeyMapping(new KeyMapping(id, type, code, category))` and
`KeyMapping.Category.register(Identifier)`; if a future drop changes it again, `KeyBinds.java` is
the only file to update.

**`GuiGraphicsExtractor` / `GuiGraphics` errors**
26.3 renders through `GuiGraphicsExtractor`. All rendering lives behind `Draw`, `AiButton`,
`AiSlider` and `HudOverlay`, so the change is contained if a future version reverts or renames it.

**The menu key does nothing**
Another mod may have bound `[`. Rebind in **Options → Controls → Arena PvP AI**, and check
**Diagnostics → Keybinds** for a conflict warning.

**The AI does not start**
It refuses to start until **Settings → Safety → "I acknowledge my server's rules"** is ticked, and
unless the server profile says automation is allowed. The reason is shown on the dashboard footer
and in the activity log.

## Design constraints worth keeping

* Never add a `Screen` subclass — 26.3 asks mods not to, and the surfaces are built on screen
  events for that reason.
* Never read opponent health, cooldown or inventory; if a future version exposes it, adding it is a
  policy decision, not just a code change.
* Never bypass `InputSequencer` for an action — the reaction delay and the emergency release both
  depend on it being the only path to the keyboard.
