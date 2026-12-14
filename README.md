# Arena PvP AI — Fabric mod for Minecraft Java 26.3

A client-side PvP assistant for **Minecraft Java Edition 26.3 "Wilderness Bound"**.
It observes the fight the same way you do, decides what to do, and then *presses the same keys you
press*. It cannot read hidden inventory, opponent health, or anything the client is not already
told, and it does **not** bypass anti-cheat.

> **Rules first.** Use this in single player, in your own test world, or on a server that
> explicitly allows automation. The mod cannot verify that for you; you have to tick the
> acknowledgement yourself before it will start, and it will not start otherwise.

---

## The short version

```
[          open / close the dashboard
]          start / stop the AI
Backspace  emergency stop (releases every input immediately)
F9         toggle the on-screen status panel
```

All four are normal, rebindable Minecraft key mappings and appear in **Options → Controls**.

---

## What actually works, and what does not

This table is the honest summary. The full matrix with sources and reasoning is in
[`docs/VERIFICATION.md`](docs/VERIFICATION.md).

| Area | State |
| --- | --- |
| Compile the AI core (real compiler) | **Verified.** 41 files compile with zero errors under `ecj` at source/target 25. |
| Compile the whole mod (core + client) | **Verified against real Minecraft 26.3** in CI, and locally against the corrected stub set. |
| Self tests | **Verified: 93 / 93 pass**, including a 400-tick sparring match and the duel benchmark assertions. |
| `./gradlew build` producing a jar | **Verified in CI.** GitHub Actions builds it against real Minecraft 26.3 and publishes `pvpai-0.1.0.jar` to the [dev-build pre-release](https://github.com/Waldas1981/idaddcmieaugfheiahitfh/releases/tag/dev-build). 105 classes, `fabric.mod.json` version expanded, test harness excluded. |
| Dependency versions (MC 26.3, Loader 0.20.1, Fabric API 0.169.0+26.3, Loom 1.19-SNAPSHOT, Java 25) | **Verified** against `meta.fabricmc.net` and Fabric's official `26.3` example-mod branch. |
| AI decision core (observation → threat → goal → intent) | **Implemented and exercised** by dependency-free self tests (`./gradlew runSelfTest`). |
| Combat timing, cooldowns, crits, sprint knockback, shield break | **Implemented**; the rules are vanilla and documented, the *execution* is untested in a live game here. |
| Movement, strafing, hazard avoidance, A* routing | **Implemented and self-tested** against a synthetic world. |
| Placement (cover, bridges, cobwebs) | **Implemented**; self-trapping is rejected before it is attempted. Lava/explosives/crystals/trapdoors are refused by default. |
| Inventory, weapon switch, healing, looting | **Implemented**; hotbar-only, never opens the inventory mid-fight unless you allow it. |
| Opponent modelling | **Implemented** as online statistics with a decaying tally (no ML needed, no fake "learning"). |
| Dashboard, settings, HUD, activity log | **Implemented** as widget surfaces hosted on vanilla screens. |
| Imitation learning | **Optional and untrained.** The recorder and the trainer exist; no model ships, and the UI says so. |
| Run in Minecraft | **Not tested.** No game client was available in the authoring environment. |
| Real jar | **Produced.** `pvpai-0.1.0.jar`, built and published by CI on every push. |

### Does it actually win?

Against scripted opponents in a model of vanilla combat, yes — and the model is the limit of that
claim. `dev/Duel.java` runs the real `AiEngine` against five opponent archetypes (rusher, orbiter,
turtle, healer, jumper) at three gear tiers. Current result: **30/30 wins in all 15 rows**, 100%
swing accuracy, one hit taken per duel.

The number that matters is not the win rate, it is the ablation: with shield use disabled, 10 of
the 15 rows drop to **zero** wins and only three still win every duel. The shield-weave — guard up for exactly the 12 ticks the attack
meter is refilling — is what wins, and it is a behaviour a human uses too.

That benchmark found seven real defects that reading the code did not, including reach measured
centre-to-centre (the AI refused to swing in a 0.7-block band where it was being hit), a dead
distance band that made it hover at four blocks instead of closing, and crits that were physically
unreachable because the jump was requested on the tick the meter was already full. All seven are
fixed and pinned by tests. Full tables, the ablation and the defect list are in
[`docs/VERIFICATION.md` §7](docs/VERIFICATION.md).

**What this does not mean:** the opponents are scripts. They do not feint, do not manage their own
resources and cannot read the AI's pattern. No bot is unbeatable, and any project claiming otherwise
is selling something. Treat the benchmark as a smoke alarm — it tells you when a change makes things
worse — not as a promise about your server.

---

## Build status (read this before reporting a bug)

The sandbox this was written in can reach GitHub, npm and PyPI only — **not**
`maven.fabricmc.net`, `libraries.minecraft.net`, `services.gradle.org` or `repo1.maven.org`. It also
has no JDK, only a Java runtime. So Gradle and Loom cannot run there. That is a fact about the
sandbox, not about the project.

**What runs where:**

* **Locally (sandbox):** the AI core compiles with a real Java 25 compiler and its tests run
  (`tools/typecheck/scripts/*.sh`). The whole mod type-checks against `tools/typecheck/stubs`,
  which have been corrected against the real 26.3 jar via `javap` after they were caught lying.
* **In CI (GitHub Actions, `.github/workflows/build.yml`):** `./gradlew build` against real
  Minecraft 26.3 and Fabric API, `runSelfTest` through Gradle's classpath, and a download-back
  inspection of the published jar which checks each UI class by name. All green.

```bash
# verify like the author did, with only a JDK 25 + an ECJ jar
tools/typecheck/scripts/typecheck.sh core   # real compile of the AI core
tools/typecheck/scripts/typecheck.sh all    # whole mod against tools/typecheck/stubs
tools/typecheck/scripts/selftest.sh         # compile + run the core tests (93 assertions)
tools/typecheck/scripts/duel.sh             # the duel benchmark tables
```

### The honest limit that is left

**Nothing has been run inside Minecraft.** The mod compiles against the real game and the jar is
correctly packaged - its UI classes are verified present inside the published artefact - but no one
has loaded it, pressed `[`, watched the dashboard draw, or fought with it in a world. The panel's
input logic is covered by 25 tests that run without a client (`tools/typecheck/scripts/selftest.sh`),
which is as close as this can get to "the buttons work" without actually clicking them in game. Everything below about behaviour is from the dependency-free models, not from
the game. If something looks wrong on screen, that is the untested part, and it is untested on
purpose rather than quietly assumed to work.

To build the jar yourself, on any machine with JDK 25 and normal network access:

```bash
./gradlew runSelfTest         # dependency-free tests for the AI core
./gradlew runDuelBenchmark   # scripted-opponent benchmark (measurement, not a pass/fail)
./gradlew build             # produces build/libs/pvpai-0.1.0.jar
./gradlew runClient       # launch a dev client (needs Java 25)
```

If `./gradlew build` fails, the first places to look are listed in
[`docs/BUILD.md`](docs/BUILD.md#troubleshooting). If it fails inside `tools/typecheck/stubs`,
that is a harness problem, not a mod problem — those files never ship.

---

## Get the jar

**[Download `pvpai-0.1.0.jar`](https://github.com/Waldas1981/idaddcmieaugfheiahitfh/releases/download/dev-build/pvpai-0.1.0.jar)**
(226,970 bytes, built by CI against real Minecraft 26.3).

Drop it in `.minecraft/mods` next to Fabric Loader 0.20.1+ and Fabric API for 26.3. It is a
client-side mod; it does nothing on a server without the client half installed.

The `dev-build` tag is a rolling pre-release that every push overwrites. It is not a stable
release, and nothing here has been tested by playing the game yet — see
[Build status](#build-status-read-this-before-reporting-a-bug).

---

## Install

1. Install **Fabric Loader 0.20.1+** for **Minecraft 26.3**.
2. Drop **Fabric API `0.169.0+26.3`** and `pvpai-0.1.0.jar` into `.minecraft/mods`.
3. Launch the Fabric profile. The mod is client-side only; it will not load on a server.
4. Join a world, press `]` to arm it, or open the dashboard with `[`.

A config file is created at `config/pvpai.json` and a data folder at `<game>/pvpai/`.

---

## Using it

1. Press `[`. The **Dashboard** shows what the AI sees, what it wants to do, and why.
2. Open **Settings → Safety** and confirm the rules acknowledgement (required) plus whether your
   server allows automation and block placement.
3. Pick a kit in **Settings → Kit**. Only *verified* kits rely on mechanics this build was written
   against. Others are templates you must check yourself.
4. Press `]` or **Start**. While it runs, a compact HUD panel shows the state and the goal.
5. `Backspace` (or the red button) stops it instantly and releases every synthetic input.

### Dashboard sections

| Section | What is on it |
| --- | --- |
| Dashboard | live state, opponent read, resources, warnings, recent activity |
| Combat | reach, aim, aggression, crits, sprint reset, shield rules, weapon priority |
| Movement | sprinting, strafing, obstacle jumping, hazard and edge avoidance |
| Placement | blocks, cobwebs, self-web (experimental), water, lava, trapdoors, block budget |
| Healing | thresholds, safe distance, potion cover, heal priority |
| Inventory | every slot the client is allowed to read, with durability |
| Kits | the kit catalogue with support levels and notes |
| Log | in-memory activity feed |
| Learning | recording consent, sample count, model state |
| Diagnostics | session counters, goal distribution, keybinds, config path, config errors |
| About | scope, limits, and the rules statement |

---

## How it decides

Every tick the runtime builds a `WorldSnapshot` (self state, visible entities, own inventory,
terrain probe) and hands it to an `AiEngine` that knows nothing about Minecraft classes:

```
observe ──▶ ThreatAssessor ──▶ GoalSelector ──▶ Intent ──▶ InputSequencer ──▶ ActionExecutor
              (danger)          (priority)        (verbs)     (reaction delay)     (real keys)
                    ▲                                         │
                    └──────────── OpponentModel ───────────────┘
```

* **Observer** (`WorldObserver`): reads only what you can see. Opponent health is never invented;
  it stays "unknown" unless the game tells you.
* **Threat** (`ThreatAssessor`): immediate danger, next-second danger, sustained pressure, and
  whether the exchange is being lost.
* **Goals** (`GoalSelector`): a fixed priority — survive, heal, defend, retreat, attack, exploit,
  approach, poke, reposition, loot. A low-priority goal can never pre-empt a higher one.
* **Combat** (`CombatController`): never swings out of reach, never swings on cooldown, prefers an
  axe against a raised shield (vanilla disables it for five seconds), jumps for a crit only when
  the geometry is real.
* **Movement** (`MovementPlanner` + `PathFinder`): orbits at reach, breaks contact along a routed
  path, refuses hazards and ledges, detects being stuck and re-routes.
* **Aim** (`AimController`): bounded turn rate plus a persistent, decaying aim bias — it misses
  like a person, and it never snaps.
* **Reaction gate** (`InputSequencer`): a decision waits its reaction delay before it reaches the
  keyboard, and identical held inputs are not re-sent.
* **Safety** (`SafetyController`): death, disconnect, dimension change, screen open, server
  warning, and the emergency stop all funnel through one place that releases everything.

---

## Layout

```
src/main/java/dev/arena/pvpai/
  ai/          goal arbitration, combat, aim, movement, placement, healing, ranged, looting, opponent model
  config/      typed config bean, JSON writer/parser, binder, kit catalogue
  core/        snapshots and the block probe interface (no Minecraft types)
  math/        vectors and angles
  nav/         motion prediction and bounded A*
  learning/    demonstration recorder and a small imitation model (optional)
  log/         bounded activity log
  metrics/     session counters
  safety/      start/stop gates
  dev/         FakeWorld + SelfTest + Duel/RunDuel (dependency-free test and benchmark harness)
src/client/java/dev/arena/pvpai/client/
  Compat, TerrainProbe, WorldObserver, InventoryScanner, BlockClassifier, ItemCapabilities
  ActionExecutor, CooldownTracker, ConfigManager, KeyBinds, PvpAiClient, TickHistory
  ui/          AiSurface, SettingsSurface, HudOverlay, ScreenRegistry
  widgets/     Theme, Draw, AiButton, AiSlider, WidgetKit
```

The split is deliberate: everything under `src/main` except `client` compiles without Minecraft,
so the decision logic is testable and survives Minecraft API churn.

---

## Fair play

* It presses keys. It does not send crafted packets, fake rotations outside normal input, or read
  data the client was not given.
* Aim is rate-limited and biased; it is not a perfect aimbot by design.
* It refuses to act until you acknowledge the rules, and it shows a visible indicator whenever it
  is running.
* `Backspace` always stops it, in every state, and releases every input it may be holding.

---

## Licence

MIT. See [`LICENSE`](LICENSE).
