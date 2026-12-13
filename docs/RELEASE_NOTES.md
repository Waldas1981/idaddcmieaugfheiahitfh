# Arena PvP AI 0.1.0

A client-side PvP assistant for **Minecraft 26.3** (Fabric). Download the jar below and drop it in
`.minecraft/mods`.

- **File:** `pvpai-0.1.0.jar` — 229,067 bytes, 108 classes
- **SHA-256:** `42c8816ae68bb07f9ca055be3ae2805ae31530c790c272b4396e99afb90b14c8`
- **Build:** commit `27132c6`, by GitHub Actions against real Minecraft 26.3 + Fabric API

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
2. In **Settings → Safety**, tick the rules acknowledgement.
3. In **Settings → Server**, confirm automation is allowed for the world you are in — the AI refuses
   to start otherwise. Leave it off for public servers unless their rules explicitly permit it.
4. Press **Start**.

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

## Known gaps

- Untested in game (see above).
- Shield behaviour, crit timing and trap placement are modelled from vanilla mechanics, not verified
  against a live client.
- The duel benchmark is a scripted opponent, not a human.
