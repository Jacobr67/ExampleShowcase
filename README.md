# Showcase Example (`example-showcase`) for EdenMods

A complete, working example mod for **Eden Mod Loader 0.9.6** (it targets loader API 2, so it also runs on 0.7.2+). It uses every part of the loader
API and every data feature the loader reads, and it is written as a tutorial: each section below explains one
feature and points to the file and class that does it. Copy whatever you need into your own mod.

Singleplayer only. Normal build costs: every piece costs what a comparable game piece costs.

| Piece | Where in the build menu | Shows |
|---|---|---|
| Showcase Glass Panel | **Showcase** tab > Basics | custom model, see-through glass, colliders |
| Showcase Platform | **Showcase** tab > Basics | walkable deck and sloped ramp, placement snapping, `costScale` |
| Showcase Big Sign | **Showcase** tab > Basics | a game model + game behaviour at a new size, `previewScale` |
| Showcase Lamp | **Showcase** tab > Interactive | use = on/off, shown/hidden sub-parts, real game light, custom chime, saved state |
| Showcase Fan | **Showcase** tab > Interactive | animated sub-part with smooth speed-up/slow-down, config value |
| Showcase Music Box | **Showcase** tab > Interactive | custom looping positional sound, opening lid, turning drum |
| Showcase Crate | Furniture tab > **Furnishings** (the game's own section) | data-only piece (no code), building-colour slot, adding to an existing section |

Chat: `/showcase`, `/showcase status`, `/showcase reload`, `/showcase sound`, `/showcase crashtest`.

---

## 1. Install (players)

This repository is the source. Built release zips can be added on GitHub later.

1. Close the game completely.
2. After building (see `build.sh`), copy the built `example-showcase` folder into `C:\EdenMods\mods\` for the regular 1.11 game, so you have `C:\EdenMods\mods\example-showcase\mod.json`.
3. There is no separate 1.11d beta build of this example.
4. Start the game with EdenModLoader **0.9.6 or newer**. Open the build menu: a **Showcase** tab is at the end.

To uninstall, remove the folder while the game is closed. Placed Showcase pieces then disappear from the world;
nothing else changes. The loader makes a daily backup of your saves in `C:\EdenMods\backups`.

## 2. Folder layout

```
example-showcase/                      (the installed mod folder)
  mod.json                             manifest, every key explained inside (_keys are comments)
  showcase.properties                  the mod's own settings (read by ShowcaseConfig.java)
  example-showcase.jar                 compiled code (every *.jar in the folder is on the mod's class path)
  data/descriptors/showcase-*.json     one file = one piece
  data/models/Showcase*.model          compiled models, + optional .colliders files
  data/menu.json, data/menu-extra.json build menu entries
  sounds/chime.ogg, sounds/musicbox.ogg
  src/                                 the Java source of the jar (for reading)

source tree (to build it):
  build.sh                             builds everything into pkg/EdenMods/mods/example-showcase/
  models/gen_models.py, meshlib.py     model generator (Python + numpy)
  tools/gen_descriptors.py             descriptor generator, descriptor-template.json
  sound/gen_sounds.py                  sound synthesizer
  tools/Unclash.java                   compile helper for obfuscated game classes (section 15)
  tools/CheckRefs.java                 offline check of the built jar against the game jar (section 15)
  src/example/showcase/*.java          the code
```

## 3. API map: where each part of the loader API is used

### `edenmod.api.EdenMod` (callbacks)

| Callback | API | Used in | What for |
|---|---|---|---|
| public no-arg constructor | 1 | `ShowcaseMod()` | log line at start |
| `onDescriptorsLoaded()` | 1 | `ShowcaseMod`, `Pieces.scan`, `ShowcaseConfig.load` | version check, config, descriptor uids |
| `onBuildMenu(List<Object>)` | 1 | `ShowcaseTab.move` | own build tab |
| `onFrame()` | 2 | `Devices.frame`, `Sounds.frame`, `Floors.frame`, `ShowcaseTab.frame` | animation, sound, walkable platform, tab button |
| `onPieceUse(...)` | 2 | `Devices.onUse` | on/off |
| `onPieceUpdate(...)` | 2 | `Devices.tick` | find placed pieces, saved state |
| `onPieceMatrix(...)` | 2 | `Devices.matrix` | move / turn / hide sub-parts |
| `onPlacementTarget()` | 2 | `Snapping.placement` | platforms snap side by side |
| `onCompartmentNeighbours(Object)` | 2 | `ShowcaseMod.onCompartmentNeighbours` | read-only observer (section 14) |
| `onChatCommand(String)` | 2 | `Commands.handle` | `/showcase ...` |

### `edenmod.api.ModApi` (helpers)

| Member | Used in |
|---|---|
| `LOADER_API` | `ShowcaseMod()` log, `/showcase status` |
| `BEHAVIOUR_ELEVATOR` (35) | `ShowcaseMod.onPieceUse / onPieceUpdate / onPieceMatrix` |
| `loaderVersion()` | `ShowcaseMod.checkLoaderVersion` (the `minLoaderVersion` check) |
| `isOn(id)` | `Devices`, `Sounds`, `Floors`, `Snapping`, `/showcase status` (F8 switch) |
| `descriptorUid(id, file)` | `Pieces.scan`, `/showcase status` |
| `modFolder(id)` | `Pieces.scan`, `ShowcaseConfig.file`, `Sounds.load` |
| `exactGameBuild()` | `onDescriptorsLoaded` log, `/showcase status` |
| `gameBuild()` | same |
| `hookReady(name)` | `/showcase status` lists all ten hook names |
| `log / warn / error` | everywhere; `error` in `ShowcaseMod.safe` |

### Data the loader reads

| Data | Used in |
|---|---|
| `mod.json`: `id name version author description loaderApi singleplayerOnly gameBuild loadAfter entrypoint data.models data.descriptors data.menu` (+ `minLoaderVersion`, informational) | `mod.json` |
| `data/models/*.model` + `*.colliders` | `models/gen_models.py` |
| `data/descriptors/*.json` (`PartUid`, `CustomBehaviourId`, `Childrens`, `Scale`, `Angle*`, `Offset*`, `NoColliders`, `Parameters`, placement flags) | `tools/gen_descriptors.py` |
| `menu.json`: `category`, `categories`, `insertBefore`, `piece` (`mod:` / `#uid` / name), `like` (with `A\|B` fallbacks), `costScale`, `previewScale`, `name`, `description`; several menu files; adding to an existing section | `data/menu.json`, `data/menu-extra.json` |

## 4. mod.json

Open `mod.json`: every key has a `_key` note next to it (the loader ignores keys starting with `_`).

- `id` (required): lowercase letters, digits, `_` or `-`, max 40. **Never change it after release**: piece uids are made from it.
- `loaderApi`: the highest loader API the mod needs. A loader with a lower API skips the mod and logs why.
- `minLoaderVersion`: the loader does **not** read this key. The mod checks it itself in
  `ShowcaseMod.checkLoaderVersion()` with `ModApi.loaderVersion()` and writes a warning to the log.
- `gameBuild`: SHA-256 of the game jar(s) the mod was made for, or `["any"]`. On a different build the loader
  switches the mod off. Mods that touch obfuscated game classes (like this one) must list the exact build.
- `loadAfter` (alias `dependencies`): mods to load first. A missing one is only a warning. Order = these first, then alphabetical by id.
- `entrypoint`: your class implementing `edenmod.api.EdenMod`.
- `data.models / data.descriptors / data.menu`: one path or a list (this mod uses two menu files).

A folder whose name starts with `_` or `.` is skipped; an id listed in `C:\EdenMods\disabled-mods.txt` is not loaded at all.

## 5. Descriptors and stable uids

`tools/gen_descriptors.py` writes `data/descriptors/showcase-*.json` from `tools/descriptor-template.json`.

- The **file name is the piece's identity**. The loader gives each file the uid
  `(("edenmod:" + modId + ":" + fileName).hashCode() & 0x1FFFFFFF) | 0x20000000`, and saves store that uid.
  Do not rename a descriptor file or the mod id once people have placed the piece.
- Code asks for the uid with `ModApi.descriptorUid(modId, fileName)` (see `Pieces.scan`) instead of hard-coding it.
- `Uid` and `Cost` inside the file are ignored: costs come from `menu.json` `like` (section 7).
- `Main.PartUid` picks the model: Java `hashCode()` of `"<Model name> FBX"`.
- `Main.CustomBehaviourId`: `0` = plain piece, the game handles everything (crate, glass panel, big sign).
  `35` = the game's Elevator behaviour, which the loader forwards to code mods (platform, lamp, fan, music box).
- `Main.Childrens`: sub-parts with their own model, offset, angle and scale. The lamp has two shades and
  the game's real light part (`PartUid` 32), which shines while its piece is on.
- **Reusing a game model and behaviour**: `showcase-big-sign` uses the game's sign model (`-1195894624`) with the
  sign's own `Parameters` at `Scale` 1.75. The game's sign editing just works. Find game models and uids in
  `C:\EdenMods\logs\registry-dump.tsv`.

## 6. Custom models

`models/gen_models.py` builds every model from boxes, cylinders and quads and writes the game's compiled model
format (byte layout in `models/meshlib.py`). Each `data/models/<Name>.model` becomes part `"<Name> FBX"`.

- **Textures**: a model carries no texture. Each face picks a rectangle of the game's own texture atlas (`R` regions
  in `meshlib.py`) and a shading style. Nothing from the game is copied: the atlas is read at runtime from the
  player's own installation.
- **Building colour**: style `ACCENT` (colour slot 7) follows the player's building colour (crate frame, fan blades).
- **Glass**: faces drawn with the `GLASS` style go to the model's separate glass triangle list (`write()` in
  `gen_models.py`). The game draws that list in its see-through glass pass, like its own windows.
- **Colliders**: `<Name>.colliders` = one `x y z` point per line; the game puts a collision sphere around each.
  Without the file the game would use every vertex, which fills doorways and makes decks unwalkable.
  The platform only has points at its legs, so its deck and ramp are free (section 11).
- Keep every box's min below its max (the helper sorts them): reversed bounds give inside-out, invisible faces.
- Loader 0.7.2 shares a 1.5x bigger mesh buffer between all mods. A model that does not fit is skipped and logged.

## 7. Build menu (`menu.json`)

- A file holds one category (`menu-extra.json`) or a list in `categories` (`menu.json`).
- `insertBefore`: the section header to insert before (`"Blocks"` = in the Foundations tab).
- `piece`: `mod:<descriptor file>`, `#<uid>`, or a game descriptor name.
- `like`: a piece that is in the **normal** build menu. Its cost and unlock are copied, so costs stay normal.
  `"A|B"` = first one found. No template in the menu = the piece is skipped (logged).
- `costScale`: multiplies the copied cost (rounded up, at least 1 of each). The platform costs 1.5x a Platform.
- `previewScale`: only the build-menu preview size (the 1.75x sign uses 0.5714).
- `name` / `description`: shown in the build menu.
- **Existing section**: when `category` equals a section that is already in the menu (here the game's
  `Furnishings`), the pieces are appended to it and no second header is made (`menu-extra.json`).
- The F8 switch removes and re-adds these entries live.

## 8. An own build tab

The loader puts sections inside existing tabs. `ShowcaseTab.java` moves the two `Showcase: ...` sections under a
new **Showcase** tab row and adds a button to the tab bar. The class comment explains the game's menu list (tab
rows, headers, pieces). It uses tab index 7 so it can share the bar with Perimeter (index 6), and it re-applies
itself about once a second, because a live F8 switch rebuilds the menu without calling `onBuildMenu`. Only the
menu changes: pieces and uids are untouched.

## 9. Code: life cycle, errors and the F8 switch

- One instance, created with the public no-argument constructor. All callbacks run on the game thread.
- An exception escaping a callback switches off **that callback** of this mod for the session
  (`onDescriptorsLoaded` / `onBuildMenu`: the whole mod). The reason goes to `C:\EdenMods\logs\status.txt`.
  `ShowcaseMod.safe(...)` catches errors per feature so one bad frame never costs a whole callback.
  `/showcase crashtest` (with `allowCrashTest=true`) throws on purpose: `status.txt` then shows
  "onChatCommand off after an error", and everything else keeps working until the next start.
- Callbacks still arrive while the player has switched the mod **OFF** in the F8 menu, so placed pieces keep
  looking right. Gameplay checks `ModApi.isOn(ID)`: the fan runs down, the music stops, the platform no longer
  holds you, snapping stops, and using a piece only shows a message.
- Hooks marked "exact build" only fire on a game build the loader was checked against
  (`ModApi.exactGameBuild()`, `ModApi.hookReady(name)`; `/showcase status` lists all of them).

## 10. Interactive and animated pieces

`Devices.java`, for pieces that use `CustomBehaviourId` 35:

- `onPieceUse` toggles a piece and returns `true` ("handled": the game's own elevator action is skipped and later
  mods are not asked). It returns `false` for pieces that are not ours, so other mods and the game still work.
- In singleplayer one use arrives twice (local server copy + client copy). The state is kept per piece id, and a
  second call within 0.35 s is ignored.
- **Saved state without save code**: the on/off state is mirrored into the main sub-part's state value (`dB.m`),
  which the game saves with the world. `onPieceUpdate` reads it back after loading.
- `onPieceUpdate` also resets behaviour 35's lift offset (`dL`), which would otherwise raise the piece like an elevator.
- `onFrame` advances time-based animation values (eased fan speed and angle, lid opening, drum angle).
- `onPieceMatrix` applies them to the sub-parts' libGDX `Matrix4`: it turns the fan rotor around Z, opens the
  music box lid around its hinge, and hides the lamp shade that is not in use (moved far below and scaled to
  nothing, so its collision goes too). Keep this callback cheap: it runs for every sub-part every frame.

## 11. Walkable surfaces

`Floors.java`: mod models collide only through their collider points, so nothing holds the player up on a raised
deck. Every frame the mod finds a platform under the player, computes the surface height at the player's position
from the piece's own shape (flat deck 0.6 m, ramp sloping down to 0), puts the player on it and sets "on ground".
`surface()` must match the model geometry in `gen_models.py`.

## 12. Custom sounds

`Sounds.java` loads `sounds/*.ogg` from the mod folder with libGDX (`Gdx.audio.newSound`). The chime plays once
when the lamp is switched; the music box plays a seamless loop while it is on. libGDX sounds are not positional, so
the mod sets the volume by distance and the pan by where the camera looks, follows the game's sound switch and
volume, and stops loops when a piece is off, removed or out of range, or when the mod is switched off. If a file is
missing it falls back to a game sound by id (`GameBridge.gameSound`). The fan click is a game sound (id 4).
The sounds are synthesized by `sound/gen_sounds.py` (no recordings or samples).

## 13. Placement snapping

`Snapping.java` (`onPlacementTarget`): while you hold a Showcase Platform, the build ghost jumps right beside the
nearest placed platform (2 m to the side you aim at) with the same angle. The game's placement code has already
run; the mod changes its result (`l.R` target, `l.T` angle).

## 14. Compartment neighbours, chat commands, config

- `onCompartmentNeighbours(compartment)` runs after a base compartment has looked up its neighbours. A mod can
  add stand-in neighbours so a compartment opens its wall towards the mod's own piece (the Elevators mod does that
  for its elevator compartment). This example only counts the calls (`/showcase status`): changing compartments
  can affect saves, so a tutorial mod should not.
- `onChatCommand(cmd)` gets the text after `/`. Return `true` only for your own commands. The loader owns `/mods`,
  `/modmenu` and `/edenmods`.
- Config: the loader has no per-mod settings API. `ShowcaseConfig.java` reads `showcase.properties` from
  `ModApi.modFolder(id)` and clamps the values; `/showcase reload` reads it again.

## 15. Game classes, obfuscation and building

Everything a piece *does* needs game objects, and the game's class and field names are obfuscated
(`net.osaris.alchemist.d.c`, field `ak`, ...). They can change with each game update. This mod keeps all of them in
`GameBridge.java` (plus the menu classes in `ShowcaseTab.java`), lists the exact `gameBuild` in `mod.json`, and
documents each name it uses.

To compile against those classes, `build.sh`:
1. runs `tools/Unclash.java` on a **private, local** copy of the game jar. A few class names equal package names
   (class `e.a` next to package `e.a`), which `javac` cannot name, so they are renamed (`e.a_K`);
2. compiles `src/` against that copy plus `EdenModLoader.jar`;
3. runs `Unclash --back` to map the compiled references back to the real names;
4. deletes the private copy. Never commit or share the game jar.

Build:

```
GAME_JAR=/path/to/your/game.jar LOADER_JAR=/path/to/EdenModLoader.jar ./build.sh
```

It needs JDK 17+, Python 3 with numpy, and ffmpeg with libvorbis. Output: `pkg/EdenMods/mods/example-showcase/`.

Check the result without starting the game:

```
java -cp "build/tools:tools/lib/asm-9.7.1.jar:tools/lib/asm-commons-9.7.1.jar:tools/lib/asm-tree-9.7.1.jar" \
  CheckRefs pkg/EdenMods/mods/example-showcase/example-showcase.jar "$GAME_JAR" "$LOADER_JAR"
java -cp "$LOADER_JAR" edenmod.tools.OfflineCheck "$GAME_JAR" pkg/EdenMods/mods/example-showcase/data/descriptors/*.json
```

`CheckRefs` (in `tools/`, compiled by `build.sh`) checks that every game, libGDX and loader field and method the jar
uses exists with the same signature, then lets the JVM load and verify every class with the class loader layout
the loader uses. `OfflineCheck` (in the loader) parses the descriptors with the game's own JSON reader.

## 16. What the loader does not offer (and what this example does instead)

| Not in the loader API | Notes |
|---|---|
| Behaviour hooks for other behaviour ids | Only behaviour 35 is forwarded (use / update / matrix). Interactive mod pieces use 35. |
| Own textures | Models use regions of the game's atlas; there is no texture loading. |
| Recipes, crafting, new items | Build pieces only. Costs and unlocks are copied from game pieces (`like`, `costScale`); descriptor `Cost` is ignored. |
| Per-mod settings | The mod reads its own file (section 14). |
| Saving custom data per piece | Only the game's own part state (`dB.m`, one number) is saved; used here for on/off. |
| Positional audio, UI windows, key bindings | Use libGDX directly (`Gdx.audio`, `Gdx.input`); messages go to the chat. |
| Mod-to-mod API | Only load order (`loadAfter`). |
| Multiplayer | Singleplayer only. |
| `gameBuild: ["any"]` | Possible for data-only mods; not used here, because the code uses obfuscated game classes. |

Loader features outside a mod, for reference: the F8 / `/mods` menu (`mod-switches.txt`, `disabled-mods.txt`),
`C:\EdenMods\logs\loader-*.log`, `status.txt`, `registry-dump.tsv` and `menu-dump.txt` (with `dumpRegistry=true`
in `loader.properties`), and daily save backups.

## 17. Testing checklist

1. `C:\EdenMods\logs\status.txt`: `example-showcase` loaded, no failed callbacks. The loader log shows 11 models and 7 descriptors.
2. Build menu: **Showcase** tab with Basics (3) and Interactive (3); Showcase Crate at the end of Furnishings. Costs match the named game pieces.
3. Glass Panel: you can see through the pane.
4. Platform: walk up the ramp onto the deck and back down. Hold another platform next to it: it snaps beside it.
5. Lamp: use it: bright shade, real light, chime. Save, quit, load: still on.
6. Fan: speeds up and slows down smoothly. Change `fanSpeed`, type `/showcase reload`, use it again.
7. Music box: the lid opens, the drum turns, the tune gets louder as you walk closer and moves left/right as you turn.
8. F8: switch Showcase off: the tab disappears, the fan stops, the music stops. Switch it on again.
9. `/showcase status` lists versions, hooks and piece uids.

---

## License

Made by Jacob Rasmussen. Code, models, sounds and documentation are original work for this mod
and are released under the MIT License (copyright 2026 Jacob Rasmussen). See `LICENSE` and
`CREDITS-LICENSE.txt`.

This unofficial community mod only works with a copy of the game that you already own. It does
not include any game files.

Unofficial community project for Eden Crafters. Not affiliated with, endorsed by or supported by Osaris Games.
