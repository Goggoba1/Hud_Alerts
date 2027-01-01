# BedWatch (Fabric, Minecraft 1.21.11)

Client-only bed and player warnings for BedWars.

**Server rules:** this mod is a radar. It reports players you may not be able to see, and servers
commonly ban that. Ask Mineberry staff before using it there. "Only things I can directly see"
limits what it reports, but does not make it approved.

**Status:** builds on GitHub Actions; not yet tested in game.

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
| N | Mute warnings for a while |
| (unbound) | Open menu, clear bed |

Change keys in Options > Controls. Settings: Mods > BedWatch > config button.

## HUD and filters
- **Dyed leather filter** (on by default): ignores anyone not wearing dyed leather armor.
- **Radar:** 3D tilted or 2D. Centered on the bed, or on you if no bed is set.
  The half circle under a player shows blocks at their sides and behind. "B" means bridging (estimated).
- **360 view:** the closest enemy's model turning, with blocks around their feet. It is not a world camera.
- **Enemy list:** closest enemies, distance, direction and held item.
- **Bed:** warns when a covered side opens up, or the bed is gone.
- **More warnings:** lit TNT, ender pearls, enemies holding a fireball or TNT.

## New in 1.2
- Pointer arrow to the closest enemy, based on the camera, so F5 and free look work.
- Arrow notifications, screen markers and a chase camera. Predictions are estimates.
- Bed is set automatically when you spawn in full dyed armor, and highlighted with particles.
- The enemy view shows their pose and facing as seen from your position, on a dithered floor.
- The chase camera draws the predicted victim's model; other players are simple figures.

Without any dyed armor for 15 seconds, an automatically set bed is forgotten.

## New in 1.3
- Round flat map with player heads; the tilted view was removed.
- Enemy view shows real surrounding blocks (map colors) with a dithered fade, painted only on change.
- Bed is outlined instead of pointed at.
- Resource, block and match time panel, plus a low block warning.

## New in 1.4
- Teams are matched by the flag color next to names.
- Lobby mode: while you hold a bed item and white wool, the HUD stays hidden.
- Enemy view follows the line from your eyes to them; blocks in the way become dotted outlines.
- Bed defense checker, Tab team panel, optional shop reminder.
- Outline on enemies near your bed, hidden by walls.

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
