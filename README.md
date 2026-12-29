<p align="center">
  <a href="https://ko-fi.com/A2G829QSLU"><img alt="ko-fi" src="https://ko-fi.com/img/githubbutton_sm.svg"></a>
</p>

![Warsmash Reforged](docs/images/banner.png)

<p align="center">
  <b>W3 on Windows, macOS and on Android phones and tablets: an engine and a launcher that play from your own copy of the game.</b>
</p>

<p align="center">
  <img alt="Platform: Windows, macOS and Android" src="https://img.shields.io/badge/platform-Windows%20%7C%20macOS%20%7C%20Android%208.0%2B-3DDC84?logo=android&logoColor=white">
  <img alt="Version 0.7.405" src="https://img.shields.io/badge/version-0.7.405-blue">
  <img alt="Licence: AGPL-3.0" src="https://img.shields.io/badge/licence-AGPL--3.0-orange">
  <img alt="Engine: Warsmash" src="https://img.shields.io/badge/engine-Warsmash-8a2be2">
  <img alt="Languages: Java 17, JASS2, GLSL" src="https://img.shields.io/badge/code-Java%2017%20%7C%20JASS2%20%7C%20GLSL-lightgrey">
  <img alt="Game data: not included" src="https://img.shields.io/badge/game%20data-not%20included-critical">
</p>

> [!IMPORTANT]
> **This project contains no game content.** The Android APK and the desktop builds (Windows, macOS) hold the engine and the launcher only.
> Models, textures, sound, music, maps, campaigns, movies and texts are read at run time from **your own, legally
> owned copy of W3**, whose folder you choose when the app starts for the first time.
> No game data is distributed here and none may be requested here.
>
> This project is not affiliated with or endorsed by Blizzard Entertainment.

## Contents

- [What it is](#what-it-is)
- [Screenshots](#screenshots)
- [Feature status](#feature-status)
- [Requirements](#requirements)
- [Installing and supplying the game files](#installing-and-supplying-the-game-files)
- [How it fits together](#how-it-fits-together)
- [Building](#building)
- [Tests](#tests)
- [Project layout](#project-layout)
- [Status and roadmap](#status-and-roadmap)
- [Credits](#credits)
- [Licence and legal notice](#licence-and-legal-notice)

## What it is

Warsmash Reforged is a continuation of Retera's [Warsmash](https://github.com/Retera/WarsmashModEngine) engine for Windows,
macOS (community-supported) and Android. It has two parts:

- **The engine** — a Java 17 / [libGDX](https://libgdx.com/) engine that reads the game's own data (CASC install or
  extracted files), runs the game simulation and the map scripts in its own JASS2 interpreter, and draws the game
  with OpenGL ES shaders. This fork adds touch and S Pen controls, the campaign flow, save and load, cinematics,
  graphics sets (Classic, HD, Reforged), several touch schemes, determinism work for replays, and the memory and speed work needed on phones.
- **The launcher** — the front end that replaces the engine's own menus: game data check, player profiles,
  campaign and mission lists, Custom Campaigns, Custom Game, Load Game, Options and the result page after every
  campaign mission. It is built from your game data in either the Classic or the Reforged look, and the same
  launcher runs on Android (native views) and on Windows.

The aim is to play W3 on phones and tablets with classic graphics at a steady 30 FPS on weaker devices and up to
120 FPS on faster ones, with game rules matching W3 as closely as measurements allow.

## Screenshots

### Tablet view

<table>
  <tr>
    <th width="50%">Classic</th>
    <th width="50%">Reforged</th>
  </tr>
  <tr>
    <td width="50%"><img src="docs/images/screenshots/tablet-launcher-classic.jpg" alt="Tablet view: Launcher, Classic"><br><sub>Launcher</sub></td>
    <td width="50%"><img src="docs/images/screenshots/tablet-launcher-reforged.jpg" alt="Tablet view: Launcher, Reforged"><br><sub>Launcher</sub></td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/images/screenshots/tablet-campaigns-classic.jpg" alt="Tablet view: Campaigns, Classic"><br><sub>Campaigns</sub></td>
    <td width="50%"><img src="docs/images/screenshots/tablet-campaigns-reforged.jpg" alt="Tablet view: Campaigns, Reforged"><br><sub>Campaigns</sub></td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/images/screenshots/tablet-briefing-classic.jpg" alt="Tablet view: Campaign briefing, Classic"><br><sub>Campaign briefing</sub></td>
    <td width="50%"><img src="docs/images/screenshots/tablet-briefing-reforged.jpg" alt="Tablet view: Campaign briefing, Reforged"><br><sub>Campaign briefing</sub></td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/images/screenshots/tablet-campaign-game-classic.jpg" alt="Tablet view: Campaign, in game, Classic"><br><sub>Campaign, in game</sub></td>
    <td width="50%"><img src="docs/images/screenshots/tablet-campaign-game-reforged.jpg" alt="Tablet view: Campaign, in game, Reforged"><br><sub>Campaign, in game</sub></td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/images/screenshots/tablet-custom-loading-classic.jpg" alt="Tablet view: Custom game, loading, Classic"><br><sub>Custom game, loading</sub></td>
    <td width="50%"><img src="docs/images/screenshots/tablet-custom-loading-reforged.jpg" alt="Tablet view: Custom game, loading, Reforged"><br><sub>Custom game, loading</sub></td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/images/screenshots/tablet-custom-game-classic.jpg" alt="Tablet view: Custom game, in game, Classic"><br><sub>Custom game, in game</sub></td>
    <td width="50%"><img src="docs/images/screenshots/tablet-custom-game-reforged.jpg" alt="Tablet view: Custom game, in game, Reforged"><br><sub>Custom game, in game</sub></td>
  </tr>
</table>

### Phone view

<table>
  <tr>
    <th width="50%">Classic</th>
    <th width="50%">Reforged</th>
  </tr>
  <tr>
    <td width="50%"><img src="docs/images/screenshots/phone-launcher-classic.jpg" alt="Phone view: Launcher, Classic"><br><sub>Launcher</sub></td>
    <td width="50%"><img src="docs/images/screenshots/phone-launcher-reforged.jpg" alt="Phone view: Launcher, Reforged"><br><sub>Launcher</sub></td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/images/screenshots/phone-campaigns-classic.jpg" alt="Phone view: Campaigns, Classic"><br><sub>Campaigns</sub></td>
    <td width="50%"><img src="docs/images/screenshots/phone-campaigns-reforged.jpg" alt="Phone view: Campaigns, Reforged"><br><sub>Campaigns</sub></td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/images/screenshots/phone-briefing-classic.jpg" alt="Phone view: Campaign briefing, Classic"><br><sub>Campaign briefing</sub></td>
    <td width="50%"><img src="docs/images/screenshots/phone-briefing-reforged.jpg" alt="Phone view: Campaign briefing, Reforged"><br><sub>Campaign briefing</sub></td>
  </tr>
  <tr>
    <td colspan="2"><img src="docs/images/screenshots/phone-campaign-game.jpg" alt="Phone view: Campaign, in game"><br><sub>Campaign, in game</sub></td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/images/screenshots/phone-custom-loading-classic.jpg" alt="Phone view: Custom game, loading, Classic"><br><sub>Custom game, loading</sub></td>
    <td width="50%"><img src="docs/images/screenshots/phone-custom-loading-reforged.jpg" alt="Phone view: Custom game, loading, Reforged"><br><sub>Custom game, loading</sub></td>
  </tr>
  <tr>
    <td colspan="2"><img src="docs/images/screenshots/phone-custom-game.jpg" alt="Phone view: Custom game, in game"><br><sub>Custom game, in game</sub></td>
  </tr>
</table>

### Hero Arena touch controls

Hero Arena is a touch layout for hero-vs-hero maps. The left thumb stick moves the hero, a tap on an enemy attacks it and locks the target, and the top row shows the allied and enemy heroes of the match.

**How to turn it on:** open Options › Debugging and tick **Experimental controls**, then open Options › Touch and pick **Hero Arena** as the touch layout. The next game shows the Hero Arena HUD: hero portrait, health, mana and experience bars, inventory and minion buttons. Pick another touch layout the same way to switch back.

<table>
  <tr>
    <td width="50%"><img src="docs/images/screenshots/phone-arena-dota.jpg" alt="Hero Arena touch controls in a team hero map"><br><sub>Team hero map, mid-fight: thumb stick, hero HUD, allied and enemy heroes in the top row</sub></td>
    <td width="50%"><img src="docs/images/screenshots/phone-arena-bvo.jpg" alt="Hero Arena touch controls in a six against six hero map"><br><sub>Six against six hero map, mid-fight</sub></td>
  </tr>
</table>

<p align="center"><sub>The engine and launcher on Android devices with the user's own game data; game art © Blizzard Entertainment.</sub></p>

## Feature status

Legend: **Working** — used in the regular test runs or played on real devices ·
**In progress** — partly built, not finished or not fully verified · **Planned** — decided, not built · **Not planned** — will never be implemented.

| Area | Feature | Status | Notes |
|---|---|---|---|
| Game data | Game data folder screen and check on first start | Working | CASC install or extracted files; 1.30 and newer, including Reforged; incomplete data is reported with a choice to import it |
| Game data | Import of MPQ games (1.29.2 and older) | In progress | Imported on first start into the app's own game data; tested with 1.29.2 and 1.27.1 |
| Game data | Import ZIP of prepared data | Working | Classic data, graphics sets and language packs, into the game data folder in use |
| Launcher | Home, player profiles with levels, statistics and achievements, Options | Working | Classic and Reforged look; on Android profiles, progress and saves can be kept after uninstall |
| Launcher | Campaign and mission lists | Working | Reign of Chaos and The Frozen Throne, grouped by game; campaign version and difficulty |
| Launcher | Custom Game, Load Game | Working | Players, races, teams and colours are remembered per map and kept in saved games; save filter on Load Game |
| Launcher | Result page after every campaign mission, Continue to the next or Restart after a defeat | Working | Scores, hero, time and difficulty; both looks |
| Launcher | Windows launcher | Working | Same pages and recorded scenes as on Android |
| Launcher | View Replay | Working | Games are recorded automatically; playback on Android and Windows with any graphics set |
| Launcher | Bug reports | Working | Session logs of the last 5 runs are kept on the device; Capture a Bug marks the moment in the game with a screenshot; Report a Bug packs logs, crashes, replay and settings into one ZIP of at most 24 MB, saved in Download/Warsmash for a GitHub issue |
| Game | Campaigns: cinematics, missions, victory and defeat, carry-over to the next mission | Working | Every Reign of Chaos and The Frozen Throne mission can be completed; tweaking required |
| Game | Forsaken Kingdom campaigns | Sooner or later™ | Listed as coming soon; needs Reforged 3.0 data |
| Game | Custom games against computer players | Working | Score screen at the end; full melee AI (expanding, buying items, attack waves) is planned |
| Game | Popular custom maps (DotA, Pudge Wars, Bleach, Naruto arenas) | Working | Fixed-settings lobbies let the host close slots or add computer players; platform (DzAPI) natives are provided, and a map that needs memory reading is refused before it starts, with the reason; some heavy maps are still slow on phones |
| Game | Custom maps with Lua scripts (Reforged-era maps) | In progress | Some heavy Lua maps still have script errors or run slowly |
| Game | Save and load, also from the main menu | Working | |
| Game | Cinematics: campaign intro, opening and ending movies | Working | Windows x64 and Android |
| Graphics | Classic (SD), HD and Reforged (DE) graphics sets | Working | Custom games use the chosen set; campaigns follow the campaign version; model-shaped shadows in HD |
| Controls | Full touch control; S Pen | Working | Classic, Double tap and Smart schemes, switchable in the game; layout editor for the touch buttons; larger control group buttons |
| Controls | Hero Arena touch scheme | In progress | Hero stick, target lock and team hero bar for hero arena maps; off by default, shown under Options › Debugging › Experimental controls |
| Rules | Unit behaviour, combat, spells, abilities and timings | In progress | Checked against measurements of W3 and calibrated step by step |
| Simulation | Determinism and replays | In progress | |
| Performance | Frame rate on phones and tablets | In progress | |
| Multiplayer | LAN | Working | Up to 12 players, observers and referees, map transfer, rejoin and host migration; Classic and Reforged players and all graphics sets in one game |
| Multiplayer | Online multiplayer | Not planned | Will never be implemented |

## Requirements

**To play**

- An Android phone or tablet with Android 8.0 (API 26) or later and OpenGL ES 3.0 (`arm64-v8a` or `x86_64`). 32-bit systems are not supported.
  Development devices are a Samsung Galaxy Tab S8 Ultra, a Galaxy S20+ and a Galaxy S23 Ultra.
- Snapdragon processors (Adreno graphics) are the main target. Support for Mali and other non-Snapdragon devices is limited and not a priority.
- Or a Windows PC with Java 17 (movies need Windows x64).
- Or, community-supported and not tested by the maintainer, a Mac (Apple Silicon or Intel) with Java 17; movies are not expected to work there.
- Your own copy of W3 with The Frozen Throne: an installed game folder or files extracted from it, for example with
  the [Reforged Extractor toolkit](https://github.com/nikoltu/W3-Android-prep-tool).
  Supported game file versions: 1.29.2 and older (MPQ, experimental), 1.30.4 and 1.31.1 (CASC), 1.32.10 and 3.0.1 (Reforged).
  The launcher imports MPQ games into its own game data on first start; CASC installs are used in place.

**To build**

- JDK 17.
- Android SDK with platform 36 for the Android build.
- Gradle comes with the wrapper (`gradlew`).

## Installing and supplying the game files

### Android

1. Build and install the app (see [Building](#building)), or install an APK from the [Releases](../../releases)
   page when one is attached.
2. Copy the game data to the device: an installed game folder (CASC) or extracted files. The
   [Reforged Extractor toolkit](https://github.com/nikoltu/W3-Android-prep-tool) prepares the data from your own
   copy for this engine. Files copied into the app's own folder
   (`Android/data/com.etheller.warsmash.android/files/data`) are found by themselves.
3. On first start, choose that folder in the **Game data folder** screen with **Choose folder** and tap
   **Continue**. A folder outside the app's own folder needs storage access (**All files access** on Android 11 and later),
   which the screen asks for.
4. Later starts go straight to the launcher. To pick another folder, hold the app icon and choose **Game data**.

The app only reads the game folder. Profiles, saves and settings are kept in the app's own storage.

### Windows

Without a map argument the program opens on its launcher, where you choose the game data folder. To start the
engine directly instead:

1. Copy `core/assets/warsmash.ini` to `core/assets/warsmash.local.ini`.
2. Point `[DataSources]` at your game install:

   ```ini
   [DataSources]
   Count=3
   Type00=CASC
   Path00="C:\Path\To\Game"
   Prefixes00=war3.w3mod,war3.w3mod\_deprecated.w3mod,war3.w3mod\_locales\enus.w3mod
   Type01=Folder
   Path01="..\..\resources"
   Type02=Folder
   Path02="."
   ```

3. Run:

   ```bash
   ./gradlew desktop:runGame -Pargs="-window -ini warsmash.local.ini"
   ```

### macOS (community-supported)

The macOS desktop build was contributed by [Micnovic](https://github.com/Micnovic) and is not tested by the maintainer. The engine is built with an
LWJGL 2 rebuild that ships Apple Silicon natives, and a GLSL 330 core compatibility header is added to the shaders on
macOS only. Build and run it as on Windows, with the game folder given as a macOS path, for example
`Path00="/Applications/Warcraft III"` and `Prefixes00` using forward slashes. The Android SDK is not needed: the
`android` module is included in the build only when an SDK is found. Movies are not expected to work on macOS yet. Bug reports
and fixes for macOS are welcome.

## How it fits together

```mermaid
flowchart LR
    GF[("Player's game data<br/>CASC install or extracted files")]
    subgraph App["Android APK or Windows build — no game content"]
        L["Launcher<br/>profiles · campaigns · custom game · load · options"]
        E["Engine (core)<br/>simulation · JASS2 interpreter · renderer"]
        DS["Data sources<br/>CASC · folders · ZIP"]
    end

    L -- "launch request" --> E
    E -- "game result" --> L
    GF --> DS --> E
    DS -. "skins, fonts, icons, scenes" .-> L
```

- Every game start goes through one **launch request** (map or mission, players, difficulty, graphics set);
  every game end leaves one **game result**, from which the launcher shows the result page and starts the next
  mission. A campaign's game cache is carried from mission to mission.
- The engine reads the game data directly through layered data sources. Nothing derived from the retail files is
  packaged; the launcher builds its skins, fonts and buttons on the device from the player's files.
- The simulation is kept separate from rendering and input, which is the basis for save games, replays and LAN games.

## Building

| Path | State |
|---|---|
| Windows host, JDK 17, debug APK and Windows build | Tested — this is how every development build is made |
| Release APK (minified) | Tested — `android:assembleRelease`, then signed with your own key (`zipalign` + `apksigner`) |
| macOS host (Apple Silicon arm64 and Intel x86_64), JDK 17 | Community-supported (contributed by a user); not tested by the maintainer, who has no Mac |
| Linux host | Not tested |

**Android:**

```bash
./gradlew android:assembleDebug
./gradlew android:installDebug
```

The libGDX native libraries for each ABI are unpacked into `android/libs` by the build.

**Windows:**

```bash
./gradlew desktop:classes
./gradlew desktop:runGame -Pargs="-window -ini warsmash.local.ini"
```

## Tests

Engine unit tests ([JUnit](https://junit.org/)) run on the host:

```bash
./gradlew core:test
```

About 2,000 tests at the time of writing: determinism (simulation checksums, `StrictMath`, handle allocation, static state),
replays, saved games, path finding, player commands and selection, timers, sound timing, data sources, LAN, the Lua
bridge, file parsers and the launcher's campaign and result logic.

Game rules are also checked against measurements of W3, and the Android builds are checked on real
devices before every version; those tools are not part of this repository.

## Project layout

```
core/                   engine: simulation, JASS2 interpreter, rendering, launcher logic shared by both platforms
  src/com/etheller/warsmash/launcher/    launch request, game result, campaigns, skins, profiles
  src/com/etheller/warsmash/viewer5/     model and terrain rendering, game simulation
  assets/               engine settings, shaders, icons
  test/                 unit tests
android/                Android app: launcher pages, data folder screen, engine activity
desktop/                Windows launcher and engine start (LWJGL)
shared/                 networking protocol shared by client and server
server/                 game server (inherited from Warsmash)
jassparser/             JASS2 grammar (ANTLR)
lua/                    Lua runtime and its native bridge for custom map scripts
fdfparser/              FDF interface definition grammar (ANTLR)
resources/              engine-side scripts and interface files
jars/                   bundled libraries
docs/images/            images used in this file
```

## Status and roadmap

Current version: **v0.7.405**

- **Custom games:** work end-to-end.
- **Campaigns:** Reign of Chaos and The Frozen Throne can be completed to the end. Tweaking required.
- **Controls:** full touch screen control with switchable schemes and an editable button layout, with S Pen support.
- **Launcher:** built from your own game data, with Campaign, Custom Campaigns, Custom Game, Load Game and Options; the same
  launcher on Android and Windows.
- **Cinematics:** campaign intro, opening and ending movies play from the game data (Windows x64 and Android).
- **Map downloads:** maps and custom campaigns from EpicWar, Hive Workshop and wc3maps are downloaded in the launcher
  and installed into Custom Games and Custom Campaigns.
- **Save and load**, also from the main menu.
- **LAN games:** hosting and joining over the local network between phones, tablets and PCs; players that drop out
  rejoin the running game, and the game moves to another host if the host leaves.

Next: performance on phones, controls and graphics, importing your own maps, then full melee AI for all four races
and calibration of the remaining rules.

Known issues: Forsaken Kingdom campaigns cannot be played yet; movies on Windows need the x64 build of Java.

## Credits

- **[Retera](https://github.com/Retera)** for [Warsmash](https://github.com/Retera/WarsmashModEngine), the engine this
  repository continues, and everyone who contributed to it.
- **[Micnovic](https://github.com/Micnovic)** for the macOS desktop build.
- **[libGDX](https://libgdx.com/)** with `gdx-freetype`, **LWJGL 2**, **ANTLR 4**, **Gson**, **Guava**,
  **Apache Commons Compress and IO**, and **FFmpeg** (JavaCPP) for movies on Windows, each under its own licence. The macOS build uses the LWJGL 2 rebuild
  from Legacy Fabric (BSD licence) for Apple Silicon support.
- **[Lua](https://www.lua.org/) 5.3.6** (MIT, PUC-Rio), **[Eris](https://github.com/fnuecke/eris)** (MIT, Florian Nücke) and
  the math routines of **[musl](https://musl.libc.org/)** (MIT) run the Lua scripts of custom maps.
- The VP9 decoder of **[libvpx](https://chromium.googlesource.com/webm/libvpx)** (BSD, The WebM Project; licence and patent
  grant in `android/jni/vpx/libvpx`) plays the menu recordings a phone's own decoders cannot.

## Licence and legal notice

The engine and the launcher are free software under the **GNU Affero General Public License, version 3**, same as
upstream; see [`LICENSE`](LICENSE). Third-party components keep their own licences.

W3, its models, textures, sound, music, maps, campaigns, movies and texts are the property of Blizzard
Entertainment, Inc. They are **not** part of this repository or of any package built from it, and are not covered
by the licence above. To use this engine you must own the game and supply its files yourself. Do not ask for, post
or link game data in this project's issues or discussions.

This is an independent, non-commercial project. It is not affiliated with, endorsed by or sponsored by Blizzard
Entertainment. Blizzard Entertainment is a trademark or registered trademark of Blizzard Entertainment, Inc.

Donations are voluntary and support development only; they do not unlock any features or game content.
