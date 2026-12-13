# Verification notes

Every claim in this project is tagged with how strongly it is supported. Nothing here was tested
in a running Minecraft client, because none was available while the project was written.

**Update — what has actually been executed since the first draft:**

* The AI core (38 files, no Minecraft imports) **compiles with a real Java 25 compiler, 0 errors**
  (`tools/typecheck/scripts/typecheck.sh core`).
* The core **self tests run and pass: 82 assertions** (`tools/typecheck/scripts/selftest.sh`),
  including a 400-tick sparring match with reach, cooldown, healing, shield use and knockback
  modelled.
* The **whole mod**, client layer included, **type-checks with 0 errors** against
  `tools/typecheck/stubs`, a minimal hand-written stand-in for the 26.3 client + Fabric API used by
  this mod.
* `./gradlew build` was **not** run: this environment has no access to Mojang's or Fabric's Maven
  repositories, so no Minecraft jar was ever downloaded. No `.jar` was produced.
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

**It has been run**: 82 assertions pass. The output of the last run:

```
fight summary: ticks=47 swings=2 hits=2 botHits=4 crits=0 heals=1 blocks=12 finalBotHp=6 finalHp=0
Result: 82 passed, 0 failed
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

## 6. Sources consulted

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
