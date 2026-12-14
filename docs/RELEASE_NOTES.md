# Arena PvP AI 0.5.2

A client-side PvP assistant for **Minecraft 26.3** (Fabric). Download the jar below and drop it in
`.minecraft/mods`.

- **File:** `pvpai-0.5.2.jar`
- **SHA-256:** printed by the build for each artefact; the release asset is the verified one
- **Build:** commit `c81835e` lineage, by GitHub Actions against real Minecraft 26.3 + Fabric API

## What changed in 0.4.0 - the panel was blank

0.3.0 had a real bug, and it was mine. `PvpAiScreen` overrode `Screen.extractRenderState` to paint
the dark backdrop, then relied on the base class to draw the buttons "afterwards". The base class
does not draw them afterwards - that method *is* what draws them. Its bytecode walks the
`renderables` list and calls `Renderable.extractRenderState` on every widget. Overriding it without
calling `super` rendered the backdrop over the top of a list nobody drew: a panel with no buttons on
it. That is why the UI "did not work" no matter what was wired up behind the buttons.

The override now calls `super`, and the reasoning is recorded in a comment next to it so it does not
get "tidied away" again. Two related things were fixed while I was in there:

- Every in-panel rebuild now goes through `Screen.init(width, height)` instead of `init()`. The
  two-argument form sets the width/height fields first; calling the one-argument form by hand lays
  the panel out against the previous window size.
- Gradle now retries Maven Central transport failures. A build died on `HTTP 429` from Central with
  no code error in it, which looks like a broken mod and is not.

The build now also disassembles the **published jar** and asserts that `PvpAiScreen` really does
invoke `Screen.extractRenderState`, so this class of bug is checked against the artefact you
download rather than against my memory of the API.

## What changed in 0.4.1 - controls that do what they say

0.4.0 fixed the blank panel. This release fixes the reasons individual controls misbehaved once
they were visible. Each of these was found by tracing the click handler to its effect, not guessed:

- **The panel could only be opened once per session.** Nothing told `ScreenRegistry` that the panel
  had closed, so after Escape the menu key saw "already open" and did nothing. The panel now reports
  its own `removed()`, which covers Escape, the Close button and leaving the world.
- **Every dashboard action button did nothing unless the AI was already running.** `tickOneShot`
  sat below the `if (!isRunning()) return;` gate. Travel / Scan / Heal / Place now run while idle.
- **Stepper "sliders" moved once and then stuck.** They captured the value at build time, so the
  second click recomputed from the same number. They read the live value now.
- **Toggles could flip from a stale value** for the same reason; fixed the same way.
- **Rebuilding the widget list inside a click** mutated vanilla's child list mid-iteration;
  rebuilds are now deferred to the next render frame.
- **Tab strip overlapped Back / Save & close** on a 240px-tall GUI, hiding the bottom tabs and the
  row below them. The strip is sized to clear the button row.
- **Status readout was drawn under the action buttons** and therefore looked missing; it now sits
  below them.
- **The HUD toggle disagreed with the Settings page** (a transient flag vs the real config). The
  overlay visibility is the config setting itself; the overlay also hides while the panel is open
  so it does not draw through the backdrop.
- **`[` / `]` / emergency stop did nothing while any screen was open**, because a key mapping's
  `consumeClick()` does not fire with a screen up. Emergency stop is now taken over in chat (so it
  works there) while normal typing is untouched; the panel handles `[` itself.
- **The dashboard showed no live state until Start was pressed.** The world snapshot is now
  refreshed a few times a second while idle, so health / target / inventory are real from the start.
- **`repositionElements()` was empty** — `Screen.init(int,int)` only calls `init()` once, so the
  first deferred rebuild would have frozen the controls in their opening state. Both hooks rebuild.

Still not run inside Minecraft by the author: this is verified by compilation against the real 26.3
API, by the published-jar bytecode check, and by tracing every control's path. The click-through
itself is the step that needs you.

## What changed in 0.5.0 - Automatic Mode

Open the panel with `[`, press **Start**, and the AI works the rest out itself. Automatic Mode is on
by default and can be turned off from the dashboard or Settings > General.

**What happens when you press Start**

1. Validates a world is loaded and the AI engine is ready (the same safety gate as before).
2. Reads player state, surroundings and the full inventory (hotbar, offhand, armour, counts).
3. Builds an **AutoPlan** from what you are actually carrying: sword / axe / bow / crossbow,
   shield, healing, blocks, cobwebs, water bucket, ender pearl, totem.
4. Detects the fighting style (melee / ranged / unarmed) and the best-matching kit profile.
5. Creates a *session copy* of the config with only the behaviours your items support enabled -
   no bow without arrows, no ranged poke without ammo, no block placement with no blocks, no
   healing with no healing items. The saved config is never modified.
6. Re-plans every second (20 ticks) while running, so picking up an item or running out of one
   changes what the AI does on the next scan.

**Visible in the panel**

The dashboard now shows the detected style and the behaviours currently on (e.g.
`auto: melee: Sword, Shield, Healing, Blocks`, `on: Melee combat (automatic) / Shield guard /
Automatic healing / Block placement`), plus one honest warning when something is missing
(`! No healing items`). The same readout is shown before Start, as a preview of what the AI will do.

**Result checking**

The AI now checks whether an action had the effect it asked for (did the hotbar switch land, did the
heal use the item, did the last of a consumable disappear) via a new `ActionVerifier`. Failures are
counted and an action that keeps failing is parked for the session instead of being retried forever.

Also new: `PvpConfig.deepCopy()` (explicit, not a JSON round trip, which silently broke
`activeKit()` by leaving raw maps in the list).

Not verified in-game: the plan selection is covered by 25 new self-tests (118 total passing), but
the Start-to-fight behaviour has not been observed in a live client by the author.

## What changed in 0.5.1 - the freeze fix

The game froze because the path finder read blocks from **unloaded chunks**. On the client,
`level.getBlockState()` on an unloaded chunk *blocks the render thread* while the chunk is fetched,
and the path finder probes up to 900 nodes per search, each probing several blocks - and it was
re-run on every tick when a wall was ahead. One search near the edge of render distance could stall
the whole client.

Fixes:

- **Never touch unloaded chunks.** `BlockProbe` now has `loaded(pos)` and the client's terrain probe
  checks it before reading any block. `Compat.blockAt` and `Compat.hasLineOfSight` (which called
  `level.clip()` through the same chunks) refuse unloaded positions instead of stalling.
- **Path node cap is no longer the only limit.** `PathFinder` also has a wall-clock budget (10 ms per
  search); a search that runs out returns its best partial route, exactly as when it hits the node
  cap.
- **Per-tick re-routing is throttled** to once per `pathRefreshTicks` instead of every tick.
- **Block lookups are cached per tick** (cleared each client tick, hard-capped at 4096 entries).
- **Entity scan capped** at 256 per snapshot.
- **JSON config parser depth-capped** at 64 - a corrupted config can no longer recurse arbitrarily.
- **Panel rebuild guarded** to at most once per frame.

A regression test drives the path finder across a world edge with unloaded chunks and asserts both
that no node inside the unloaded area is ever used and that the search finishes in milliseconds.

The loaded-chunk check now uses the real 26.3 API: `ClientLevel.hasChunk(int, int)` (confirmed by
CI's javap dump in `tools/ci/verify-chunk-guard.sh`). It is a direct call, not reflection, so a
rename fails the build rather than degrading silently. 0.5.2 is 0.5.1 with that direct call wired.

## Requirements

| | |
| --- | --- |
| Minecraft | 26.3 (protocol 777) |
| Fabric Loader | 0.20.1 or newer |
| Fabric API | any build for 26.3 (e.g. `0.169.0+26.3`) |
| Java | 25 |

Client side only. Nothing here works on a server without the client half installed.

## First run

1. Press `[` to open the dashboard.
2. Press **Start**. There is no acknowledgement step any more; Start just works.
3. If you see a red **Fix** banner, it names the one setting blocking you — **Settings → Server →
   Server allows automation** — and clicking the banner takes you there.

"Stop" and "Backspace" (emergency stop) release every input the AI is holding.

`Backspace` is the emergency stop: it releases every input immediately. `]` toggles the AI.

## Please read this

**This build has never been run inside Minecraft.** It compiles against the real 26.3 client, its
UI classes are verified present inside this jar, and the click handling is covered by 25 tests that
run without a client — but nobody has pressed `[`, watched the dashboard draw, or fought with it in
a world. Drawing and the screen transition are the parts those tests cannot reach.

There is no trained model in this build. The AI is a rule engine; the learning tab records
demonstrations and can blend a checkpoint if you supply one.

It does not read opponent health, hidden inventories, or server-side state, does not bypass
anti-cheat, and interacts only through the same key mappings a player uses.

No bot programmed this way is unbeatable, and none of the numbers in `docs/VERIFICATION.md` are a
claim that it is.

## What changed in 0.3.0

The whole interface was rebuilt on **vanilla `Button` widgets** instead of this mod's own
hit-testing. That hand-rolled layer had to agree with drawing, GUI scale, panel origin and the
scissor at once; when it did not, every button silently did nothing, which is what happened three
times. Now the game dispatches every click, so there is no hit-testing of ours left to be wrong.

- Every control is a real button: `init()` clears and re-registers them, so nothing stacks.
- Toggles and numbers show their current value in the label and write the real setting on click.
- Start / Stop / **EMERGENCY STOP** are always present; Stop releases all held inputs.
- The action buttons now do real work through the same input path as the AI: approach a target for
  a bounded burst, scan the inventory, use healing, place a block. Each says why if it cannot.
- No acknowledgement step. `[` opens the panel and is rebindable in Options → Controls → PvP AI.

## Known gaps

- Untested in game (see above). The panel's lifecycle logs to the game log so a failure can be
  identified: `panel opened`, `panel rendering`, and `panel received a click`.
- Shield behaviour, crit timing and trap placement are modelled from vanilla mechanics, not verified
  against a live client.
- The duel benchmark is a scripted opponent, not a human.
