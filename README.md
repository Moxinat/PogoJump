# PogoJump

A festive pogo stick for Hytale, made by Moxinat and DEL for the Thankmas Mod Jam (Gadgets & Toys).

Bounce higher with well-timed jumps, lean and flip in the air, stomp mobs and friends, crack ice in arena games, chase records on the leaderboards, earn coins, and unlock festive skins and trails.

## Building

Requires Java 25.

With Gradle (the [Hytale plugin template](https://github.com/AzureDoom/plugin-template) tooling):

```bash
./gradlew build
./gradlew setupHytaleDev
./gradlew runServer
```

On Windows, use `gradlew.bat` instead of `./gradlew`.

Without Gradle: put the game's `HytaleServer.jar` in `libs/` and run `build.sh` (or `build.bat` on Windows). It writes `PogoJump-<version>.jar` in the project folder.

## Project layout

- `src/main/java/dev/moxinatdel/pogojump/`: the plugin code. Start at `PogoJumpPlugin`.
  - `PogoRide`: riding, input, tilt and the lean poses.
  - `PogoBounce`: the bounce rules.
  - `PogoFlipSpin` / `PogoTiltControl`: flips and leaning.
  - `PogoStats`, `PogoLeaderboardPage`, `PogoScoreHud`: records, menus and HUD.
  - `PogoIce`, `PogoIceArena`: breakable ice and arena games.
  - `PogoSkinRegistry`, `PogoColors`, `PogoTrails`, `PogoCrown`: skins, colours, trails and the record crown.
- `src/main/resources/`: the asset pack (models, textures, animations, sounds, particles, UI) and `manifest.json`.
- `tools/`: Python scripts that generate some of the assets:
  - `make_lean_grid.py`: the 598 lean and flip poses in `Common/Characters/Animations/PogoJump/Lean/Grid`.
  - `merge_anims.py`: combines DEL's player and pogo clips into the ride animations (`Pogo_Ride_*`).
  - `make_held_skin_items.py`: the held pogo item for each skin and colour combination.
  - `make_customize_ui.py`, `make_leaderboard_ui.py`: the Customize and Leaderboard menu layouts.
  - `make_crown_model.py`: the record crown, built from the game's King's Crown model (see the script for where to copy it from).

Run the scripts from the project root, for example `python3 tools/make_lean_grid.py`.

## Commands

Everyone:
- `/pogo reset`: reset your own progress.
- `/pogoflipstyle`: cycle your flip style (also on the Customize tab).
- `/pogoscores`: everyone's current and best scores.
- `/pogoice info`, `/pogoice list`: show the ice arenas.

Admins only (the `pogojump.admin` permission, or the owner of a singleplayer world):
- The other `/pogoice` commands and `/pogosetspectatorteleport`.
  - Arena setup: `/pogoice pos1`, `/pogoice pos2`, `/pogoice create <arena> [radius]` (no radius = pos1/pos2 or the game's selection tool), `rescan`, `reset`, `losey`, `spectator <arena> [1-4|clear]`, `repair`, `respawn`, `delete`.
  - Team mode: `/pogoice setgamemode <arena> normal|team`, `/pogoice setnumberofteams <arena> <2-4>`, `/pogoice setteamspawn <arena> <team> <name> <radius> [colour]`.
  - Games: `/pogoice start <arena> [seconds]`, `/pogoice stop <arena>`.
- Platform areas: `/pogoplatforms pos1`, `pos2`, `create <name> [radius]`, `delete <name>`, `list`.
- `/pogo reset all`, `/pogo reset <leaderboard>` and `/pogo reset <player>`.
- `/pogo debuglog`: turn the detailed log lines on or off (for testing and bug reports).
- `/pogo dummies` (also allowed for anyone alone on the server).
- `/pogounlockall`, `/pogocandycane`, `/pogogingerbread` and `/pogosnowman`.

## Art

All art is by DEL or comes from the game, per the mod jam rules.

## Changes

See [CHANGELOG.md](CHANGELOG.md).

## Authors

- Moxinat
- DEL
