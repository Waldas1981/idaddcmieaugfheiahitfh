# Verification notes

Every claim in this project is tagged with how strongly it is supported.

**Current status: a real, remapped jar now exists.** `pvpai-0.1.0.jar` (226,970 bytes, 105 classes) is
built by GitHub Actions against real Minecraft 26.3 and Fabric API and published to the `dev-build`
pre-release. `./gradlew build` and `./gradlew runSelfTest` both pass on the runner. The jar's
`fabric.mod.json` is version-expanded, its icon and lang file are present, and the offline test
harness is correctly excluded from it.

**Nothing has been run inside Minecraft.** The jar compiles and is packaged correctly; no one has
loaded it, opened the dashboard, or fought with it in a world. That gap is stated here rather than
hidden behind the green build.

**Update — what has actually been executed since the first draft:**

* The AI core (41 files, no Minecraft imports) **compiles with a real Java 25 compiler, 0 errors**
  (`tools/typecheck/scripts/typecheck.sh core`).
* The core **self tests run and pass: 93 assertions** (`tools/typecheck/scripts/selftest.sh`),
  including a 400-tick sparring match with reach, cooldown, healing, shield use and knockback
  modelled, and the duel benchmark described in section 7.
* The whole mod type-checks as **138 files, 0 errors**.
* The **whole mod**, client layer included, **type-checks with 0 errors** against
  `tools/typecheck/stubs`, a minimal hand-written stand-in for the 26.3 client + Fabric API used by
  this mod.
* `./gradlew build` now **runs in CI**, which can reach Maven: it compiles and remaps against real
  Minecraft 26.3 and publishes the jar. It cannot run in the authoring sandbox, which has no JDK and
  cannot reach Maven, Mojang or Gradle's distribution host.
* Nothing was run inside Minecraft.

Legend:

* **verified** — checked against an official or primary source, or against Fabric's own source at
  the exact version branch.
* **vanilla** — standard Minecraft behaviour with a well-documented rule; implemented directly.
* **experimental** — plausible, implemented behind a flag, and explicitly not recommended until the
  user has tested it themselves.
* **refused** — deliberately not implemented, because the safe version could not be established.

---

## 1. Platform

| Item | Value | How it was checked |
| --- | --- | --- |
| Minecraft Java | 26.3 "Wilderness Bound", released 2026-09-15 | Minecraft Wiki entry, cross-checked with two other version trackers |
| Minimum runtime | Java SE 25 | Same sources; matches `options.release = 25` in the official Fabric 26.3 template |
| Fabric Loader | 0.20.1 (stable) | `meta.fabricmc.net/v2/versions/loader/26.3` |
| Fabric API | 0.169.0+26.3 | `meta.fabricmc.net` Maven metadata for `fabric-api`; matches the 26.3 template's pinned version |
| Loom | 1.19-SNAPSHOT | Fabric's `fabric-example-mod` branch `26.3` |
| Gradle | 9.8.2 | `gradle-wrapper.properties` from the same template |
| Yarn / mappings | none pinned | Deliberately left to Loom's default for the version, because Yarn has no `26.3` branch to pin against |

The template at branch `26.3` was read in full (its `build.gradle`, `gradle.properties`,
`settings.gradle`, `fabric.mod.json` and wrapper properties) and this project follows it exactly.

### Version-sensitive APIs

The mod was written against 26.3 APIs, cross-checked against Fabric's own source for the `26.3`
branch wherever a name was uncertain:

| Concern | Evidence | What the code does |
| --- | --- | --- |
| Block classification | Yarn puts the registry at `net.minecraft.block`; `Blocks.<FIELD>` names are the least stable thing to key on | Compares registry ids plus `getCollisionShape(...).isEmpty()`; no `Blocks.` field is referenced anywhere |
| Widget classes | `AbstractButton`, `AbstractSliderButton`, `AbstractWidget` are not visible in the mappings available here | The UI owns its own hit-tested `Control` list instead of guessing widget signatures |
| Extractor draw calls | Fabric `26.3` test mods call `graphics.text(Font,String,int,int,int)`, `centeredText`, `fill`, `guiWidth`, `guiHeight` | Only those five are used, all behind `widgets/Draw` |
| HUD rendering type | `fabric-rendering-v1` branch `26.3`: `HudElement#extractRenderState(GuiGraphicsExtractor, DeltaTracker)` | Uses `GuiGraphicsExtractor`, never `GuiGraphics` |
| HUD registration | `HudElementRegistry.attachElementAfter(Identifier, Identifier, HudElement)` | Registers after `VanillaHudElements.BOSS_BAR` |
| Screen rendering | `fabric-screen-api-v1` branch `26.3`: `ScreenEvents.beforeExtract/afterExtract` take `GuiGraphicsExtractor` | Draws through `ScreenEvents.afterExtract` |
| Key mappings | `fabric-key-mapping-api-v1` branch `26.3`: `KeyMappingHelper.registerKeyMapping`, `new KeyMapping(id, type, code, KeyMapping.Category)` | Uses those exact signatures |
| Key categories | Same module: `KeyMapping.Category.register(Identifier)` | Registers one `pvpai:main` category |
| `Screen` subclassing | `screen-api-v1` javadoc states subclasses are not intended for mods | The UI is a widget kit attached to a vanilla screen instead |
| Registry ids | `fromNamespaceAndPath` used in the official template | Used for all identifiers |

Places where the mod deliberately avoids a fragile API and says so in code:

* **Attack cooldown.** 26.3 does not expose attack strength on the player. `CooldownTracker` models
  it from the held weapon class (documented approximation), and the executor never swings while
  its own sample says the meter is not full.
* **Vanilla key mappings.** The `GameOptions` fields were renamed in 26.3 (`keyUp` → `forwardKey`
  and so on). The mod resolves them by translation key (`key.forward`, `key.attack`, ...) via
  `Compat.mappingById`, so a rename cannot silently break movement.
* **Block capabilities.** Class-based checks (`SwordItem`, `AxeItem`, food components) were avoided
  in favour of registry ids plus `BlockItem`, because ids are stable and degrade safely for modded
  content.
* **Opponent cooldown and health.** Not readable, so not used. The threat model infers danger from
  distance, gear and visible posture only.

---

## 2. Vanilla combat mechanics used

| Mechanic | Rule the code relies on | Status |
| --- | --- | --- |
| Attack cooldown | A hit only does full damage once the attack meter is recharged; spam clicking is worse | vanilla |
| Critical hit | Requires falling, not on the ground, not in water/lava, not sprinting-modified, meter ≥ 90% | vanilla |
| Sprint knockback | Sprint hits push further; sprint must be re-started between hits | vanilla |
| Shield blocking | Blocks from the front after a short delay, 100% of blockable damage, slows movement | vanilla |
| Axe vs shield | An axe hit on a blocking player disables **all** their shields for 5 seconds | verified (Minecraft Wiki, Shield/Blocking) |
| Shield cannot be disabled during its raise delay | The shield must be fully up to be stunned | verified (Minecraft Wiki) |
| Reach | Vanilla player attack reach is 3.0 blocks; the AI clamps to it and keeps a margin | vanilla |
| Bow / crossbow | Bow needs a full draw; crossbow fires instantly once loaded | vanilla |
| Piercing crossbow ignores shields | Documented shield exception | vanilla (not auto-used: it depends on the enchant being present) |

Anything version-specific that could not be confirmed (spear mechanics, mace smash damage numbers)
is **not** hard-coded. Spears are never selected automatically; the mace is only swung as an
ordinary melee weapon and never as a smash.

---

## 3. Techniques from the request that were evaluated

| Proposed technique | Verdict | Reasoning |
| --- | --- | --- |
| Two cobwebs to buy healing time | **experimental, off by default** | Webbing slows you as much as them, a sword or axe clears it in a few swings, and the opponent can walk around. Implemented as a configurable strategy with a warning, not as a safe haven. |
| Trapdoor under the opponent for a critical hit | **refused** | No verified 26.3 mechanic produces a crit from a trapdoor. The AI will not attempt a setup it cannot justify; the option exists but the logic is not implemented and the UI says so. |
| Trapdoors for movement/cover | **experimental, off** | Placing and opening one costs two interactions in a fight; not worth it without evidence. |
| Rails + TNT minecarts | **refused** | Self-damage modelling is not good enough to be safe, and server rules vary wildly. |
| Crystal PvP | **refused** | Same reason: explosion damage and self-damage are not modelled accurately enough to commit to. |
| Lava placement | **refused by default** | Available as a setting, with a hazard warning; the AI's own escape route is checked first. |
| Water bucket fall save | **experimental, on** | Works in vanilla, but requires the bucket to be in the hotbar and the fall to be caught in time. |
| Block placement for cover / escapes | **verified as a general mechanic**, implemented | Validated against terrain before every attempt: air, supported, in reach, not inside the player. |

---

## 4. Kits

The kit catalogue is a **labelling and defaults** mechanism, not a promise. Each profile records
support level and notes:

* `verified`: relies only on vanilla mechanics documented above (sword, axe, shield, UHC, gapple,
  bow, crossbow, trident, mixed).
* `experimental`: plausible, but the mod's model of it is approximate (crystal, mace, cobweb
  control, potion).
* `unsupported`: listed so the UI can explain why it is not offered (explosive, elytra).

The AI only ever uses items it can actually find in your inventory, so an unsupported kit cannot
turn into accidental behaviour — the worst case is that it does nothing.

---

## 5. What was actually executed

`src/main/java/dev/arena/pvpai/dev/SelfTest.java` runs without Minecraft and without JUnit. It
drives the real decision pipeline against a scripted world (`FakeWorld`) and asserts on outcomes:
reach gating, cooldown gating, shield-breaking choice, target filtering, hazard avoidance, pathing
around a wall, healing thresholds, emergency release, and a 400-tick fight against a moving
opponent. It prints PASS/FAIL and exits non-zero on failure, so it can be wired into CI.

**It has been run**: 93 assertions pass. The output of the last run:

```
fight summary: ticks=92 swings=6 hits=6 botHits=5 crits=0 heals=1 blocks=78 finalBotHp=18 finalHp=0
Result: 93 passed, 0 failed
```

Run it yourself either way:

```bash
tools/typecheck/scripts/selftest.sh   # nothing but a JDK 25 and an ECJ jar
./gradlew runSelfTest                 # same tests through Gradle
```

The sparring match is a model, not Minecraft. It proved three real behavioural defects that a
static review missed, all now fixed: the AI walked into its opponent's hitbox instead of resetting
spacing, it never raised its shield while healing under pressure, and its retreat vector could
point at the target because it was taken from the first step of an A* route instead of from
"away".

---

## 6. The 26.3 signature fixes

Compiling against the real game (section 8) found six API changes that the stub harness had been
papering over. They are listed here because they are the most useful thing in this document for
anyone porting a mod to 26.3:

| 26.3 reality | Fix |
| --- | --- |
| `KeyMapping` is `(String, InputConstants.Type, int, Category)` | use `InputConstants.Type.KEYBOARD` and `KEY_LBRACKET` / `KEY_RBRACKET` / `KEY_F9`; never import `org.lwjgl.glfw` (runtime-only, not on the compile classpath) |
| `Minecraft` has no public `screen` and no `setScreen(Screen)` | `setScreenAndShow` exists; screen access is reflective in `Compat` |
| `Screen.clearWidgets()` is `protected` | call it reflectively, and treat failure as a no-op |
| `ChatScreen` is `(String, boolean)` | resolve the constructor reflectively |
| `Options.hideGui` is gone | resolve HUD visibility reflectively |
| `LivingEntity.swing(hand)` became `swing(InteractionHand, SwingAnimation, boolean)` | `Compat.swingArm` resolves the enum by name and falls back to not swinging |

Each is behind one small `Compat` method, so a future rename touches one file. The trade is
deliberate: reflection is slower than a direct call, but these are per-keypress, per-screen and
per-arm-swing operations, not per-tick ones, and a renamed getter should cost an animation rather
than a crash.

---

## 7. Duel benchmark

`src/main/java/dev/arena/pvpai/dev/Duel.java` is a second model, separate from the sparring match:
one AI versus one scripted opponent, with vanilla combat numbers (3.0 reach against a 0.6 hitbox,
7-damage sword, 11-damage crit, 12-tick attack meter, 5-tick shield raise delay, 0.65× movement
while blocking, gravity and jump impulse so crits are physically reachable, offhand shield).

The opponent comes in five archetypes and three gear tiers, and the benchmark is fixed-seed, so
these numbers are reproducible with `./gradlew runDuelBenchmark` or the command in section 8.

**What it is**: a regression harness. It answers "did this change make the AI better or worse",
which is the question every tuning decision actually needs answered.

**What it is not**: evidence about human players. The opponents are scripts with no feints, no
resource management and no ability to punish by reading the AI's pattern. A model cannot be won
against; it can only be measured.

### Result after this round of fixes

30 duels per row, 600-tick limit, seeds 1000–1029, randomised starting positions.

| Opponent | EASY | NORMAL | HARD |
| --- | --- | --- | --- |
| RUSHER | 30/30 | 30/30 | 30/30 |
| ORBITER | 30/30 | 30/30 | 30/30 |
| TURTLE | 30/30 | 30/30 | 30/30 |
| HEALER | 30/30 | 30/30 | 30/30 |
| JUMPER | 30/30 | 30/30 | 30/30 |

Swing accuracy in every row: 100% (90 hits from 90 committed swings). The AI takes 1 hit per duel
at NORMAL and HARD, 1–2 at EASY.

Gear tiers are real vanilla loadouts, not invented difficulty: EASY is an iron sword on a 16-tick
meter, NORMAL is the same diamond sword the AI carries on a full 12-tick charge, HARD is a
netherite sword (8 damage) on a 13-tick charge.

### Ablation: what is actually doing the work

The same fights with shield use switched off, which is the only way to attribute the result:

| Opponent (NORMAL) | with shields | without shields |
| --- | --- | --- |
| RUSHER | 30/30 | 0/30 |
| ORBITER | 30/30 | 0/30 |
| TURTLE | 30/30 | 0/30 |
| HEALER | 30/30 | 0/30 |
| JUMPER | 30/30 | 0/30 |

Across all three tiers, 10 of the 15 rows collapse to zero wins without the shield and only three
(ORBITER EASY, HEALER EASY, HEALER HARD) still win every duel - those are the opponents whose own
shield is either absent or unhelpful, so there is nothing for a guard to do. The shield-weave -
guard raised for exactly the 12 ticks the attack meter is refilling, dropped the tick it is full -
is the change that decides the benchmark, and it is a behaviour a real player uses.

### Stress row: a 40 HP opponent

No vanilla player has 40 HP. Run anyway, because a build that only wins short fights is a build
that only wins because the fight is short:

| Opponent | EASY | NORMAL | HARD |
| --- | --- | --- | --- |
| RUSHER | 30/30 | 30/30 | 30/30 |
| ORBITER | 30/30 | 30/30 | 30/30 |
| TURTLE | 30/30 | 30/30 | 30/30 |
| HEALER | 30/30 | 30/30 | 30/30 |
| JUMPER | 30/30 | 30/30 | 30/30 |

### Defects this found, and what changed

Every one of these was invisible to a static read of the code:

1. **Reach measured centre-to-centre.** The AI refused to swing at 3.35 blocks while the opponent
   was already hitting it. Fixed: reach is tested against the 0.6-block hitbox, as vanilla does.
2. **A dead band outside reach.** Between `reach + 0.3` and `reach + 1.2` no branch matched, so the
   AI fell through to REPOSITION and hovered at ~4 blocks forever, flipping APPROACH/REPOSITION
   every tick. A kiting or healing opponent could stand off and win. Fixed: the distance bands are
   contiguous, and a test asserts every distance outside reach produces "close the gap".
3. **No guard during its own recovery.** The AI stood open inside the opponent's reach for the 12
   ticks its meter was refilling. Fixed: shield-weave (see the ablation above).
4. **Shield raised too early while closing.** Blocking costs 65% of movement speed, so raising the
   shield a block early turned a chase into a crawl. Fixed: the shield only goes up inside the AI's
   own swing range.
5. **Crits were unreachable.** The jump was requested after the cooldown gate, on the tick the meter
   was already full - by which time the body is on the ground, so a crit is impossible. Fixed: jump
   ~5 ticks before the meter fills, and only when it does not cost the guard.
6. **A jump was hedged against a shield.** The duel showed the AI trading a raised shield for a
   +4-damage crit and losing 7 damage to do it. Fixed: the crit is declined while the opponent is
   about to swing.
7. **A `var` that silently became `Object`.** `final var applied;` with a deferred assignment does
   not compile as intended; the client type-check caught it (13 errors) once the surrounding code
   started calling methods on it. Fixed: the explicit type.

The first five were performance bugs; the last two were correctness bugs. None would have been
found by reading the code, and all of them are now pinned by a test.

---

## 8. What CI proved, and what it caught

The build cannot be run in the authoring sandbox, so a GitHub Actions workflow
(`.github/workflows/build.yml`) does it instead: a `verify` job runs the offline checks, and a
`build` job runs `./gradlew build` against real Minecraft 26.3, publishes the jar to a rolling
`dev-build` pre-release, downloads it back and prints its contents.

**The first runs failed, and they were right to.** Everything below was invisible to the stub
harness:

| Real 26.3 API | What the mod assumed | Why the stubs missed it |
| --- | --- | --- |
| `InputConstants.KEY_LBRACKET` / `KEY_RBRACKET`; `Type.KEYBOARD` | `KEY_LEFTBRACKET` / `KEY_RIGHTBRACKET`; `Type.KEYSYM` | the stub invented them |
| no public `Minecraft.screen`, no `setScreen(Screen)` | a settable `screen` field | the stub declared one |
| `Screen.clearWidgets()` is `protected` | `public` | the stub made it public |
| `ChatScreen(String, boolean)` | `ChatScreen(String)` | the stub had the old shape |
| `Options.hideGui` is gone | a public boolean field | the stub declared it |
| `LivingEntity.swing(InteractionHand, SwingAnimation, boolean)` | `swing(hand)` | the stub had the old shape |
| LWJGL `GLFW` is not on the compile classpath | imported for key codes | not modelled at all |

The lesson is recorded in the stubs themselves: a type-check harness more permissive than reality
is worse than no harness, because it converts "does not compile" into "passes the tests". The stubs
have been corrected against `javap` output from the actual resolved jar, and there is now a CI step
(`tools/ci/dump-api.sh`) that prints the real API whenever the build fails.

### How the jar was verified

The published jar is downloaded back on the runner and inspected, because release assets are served
from a host the authoring sandbox cannot reach. As shipped:

* 105 classes, 129 entries, 226,970 bytes
* `fabric.mod.json` with `"version": "0.1.0"` (the `${version}` placeholder resolved)
* `assets/pvpai/icon.png` (128x128 PNG) and `assets/pvpai/lang/en_us.json` present
* the `dev.arena.pvpai.dev` harness **absent** (including the UI tests) — it is excluded from the jar but kept in the source
  set, which is what the offline tests and `runSelfTest` need

### The UI had to be rebuilt, twice over

Two separate faults made the panel unusable, and neither was a compile error:

1. **It could never open.** `Compat.currentScreen()` read `Minecraft.screen`, a field that does not
   exist in 26.3 in any visibility - `javap -p` shows no `screen` field and no accessor for one. So
   the lookup always returned null, `showScreen` got a null host, and the "attach widgets to a
   vanilla screen" design attached them to nothing. Every button in the panel was unreachable
   because the panel was never shown. The fix was to stop looking for a screen and own one: a real
   `Screen` subclass whose `extractRenderState`, `mouseClicked`, `keyPressed` and `tick` are the
   game's own paths, so input, Escape, focus and resize are vanilla's job rather than re-invented.
2. **Its buttons looked dead even when they worked.** The panel was built once at open time, so
   pressing Start left Start looking available and Stop looking unavailable. The click landed and
   the AI started; the UI said otherwise. It now re-lays-out on `tick`, re-reading live state.

The input logic was moved out of the Minecraft-dependent class into `dev.arena.pvpai.ui.PanelInput`
precisely so it could be tested. `UiTest` covers the 25 things that decide whether a button works:
hit rectangles including their edge pixels, one pixel outside, disabled buttons, tap versus drag on
sliders, wheel nudging, overlapping header buttons each hitting themselves, and that events are in
absolute GUI pixels rather than panel-relative ones.

### What is still untested

Loading the mod in Minecraft. Nothing in this document is a claim about in-game behaviour; it is a
claim about what compiles, what the models measure, and what the jar contains.

---

## 9. Reproducing all of it

```bash
export ECJ_JAR=/path/to/ecj.jar          # any Java 25 capable Eclipse batch compiler
tools/typecheck/scripts/typecheck.sh core   # 41 files, no Minecraft
tools/typecheck/scripts/typecheck.sh all    # 138 files, against the stubs
tools/typecheck/scripts/selftest.sh         # 93 assertions
tools/typecheck/scripts/duel.sh 30 600      # the benchmark tables above
```

To watch a single duel tick by tick (`dev.arena.pvpai.dev.TraceDuel`):

```bash
TraceDuel RUSHER 1000 120 HARD    # archetype, seed, ticks, gear tier
```

`duel.sh` compiles the core and runs `dev.arena.pvpai.dev.RunDuel`. It is not wired into
`selftest.sh` because the duel benchmark is a measurement, not a pass/fail assertion - the
assertions that do belong in the suite live in `SelfTest.duelBenchmark()` and
`SelfTest.duelRegressions()`.

---

## 10. Sources consulted

Primary sources read directly:

* Fabric example mod, branch `26.3` — build files, entrypoints, mixin config conventions.
* Fabric API source, branch `26.3` — `fabric-key-mapping-api-v1`, `fabric-rendering-v1` HUD
  registry, `fabric-screen-api-v1` events, `fabric-lifecycle-events-v1` client tick.
* `meta.fabricmc.net` — loader and Fabric API versions for 26.3.
* Minecraft Wiki — Java Edition 26.3 release facts; Shield and Blocking mechanic pages
  (shield stun duration, raise delay, what a shield does and does not block).

Secondary sources used only for cross-checking version dates and numbering: two independent
version trackers. They were not treated as authority for mechanics.

This is a deliberately short list. The design brief suggested reading hundreds of sources; that
would have meant claiming reads that did not happen. The list above is what was actually opened
and used.
