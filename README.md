# BedWatch (Fabric, Minecraft 1.21.11)

Client-only bed and player warnings for BedWars.

**Server rules:** this mod is a radar. It reports players you may not be able to see, and servers
commonly ban that. Ask Mineberry staff before using it there. "Only things I can directly see"
limits what it reports, but does not make it approved.

**Status:** this source has not been compiled or run in game yet.

## Get the .jar without installing anything
1. Create a new repository on github.com.
2. Upload everything in this folder, including the hidden `.github` folder.
3. Open the Actions tab, run "build", and download `bedwatch-jar` when it finishes.
4. Unzip it and use `bedwatch-1.0.0.jar` (not the `-sources` one).

## Build on your PC
Install JDK 25, then run `gradlew build` (Windows) or `./gradlew build`. The jar is in `build/libs/`.

## Install
Put these in your `mods` folder: bedwatch, Fabric API (1.21.11), Cloth Config (21.11.x), Mod Menu (17.x).
Use Fabric Loader 0.20.1.

## Use
| Key | Action |
|---|---|
| B | Set bed: look at your bed block and press |
| K | Turn the mod on/off |
| J | Mark/unmark the player you look at as a teammate |
| (unbound) | Open menu, clear bed |

Change keys in Options > Controls. Settings: Mods > BedWatch > config button.

## Limits
- The server only sends you nearby entities (often around 48 blocks). If you are far from your bed,
  the mod cannot see who is there.
- Team detection depends on how the server marks teams. Check it in your first game.
- Arrow and fireball warnings are estimates from the flight path.

## Adding features
| File | What is in it |
|---|---|
| `detect/AlertType.java` | List of warnings. Add one and it gets a settings page |
| `detect/Detector.java` | Rules. Call `raise(AlertType.X, key, "text")` |
| `detect/TeamCheck.java` | Friend or enemy |
| `hud/HudRenderer.java` | Drawing |
| `config/BedWatchConfig.java` | Saved settings |
| `config/ConfigScreens.java` | Settings screen |

Example, warn when an enemy holds a fireball: add `HOLDING_FIREBALL(...)` to `AlertType`, then in
the player loop in `Detector`:

    if (p.getMainHandItem().is(Items.FIRE_CHARGE))
        raise(AlertType.HOLDING_FIREBALL, name, name + " has a fireball");

Custom sounds: drop a mono `.ogg` in `assets/bedwatch/sounds/` and list it in `sounds.json`.
