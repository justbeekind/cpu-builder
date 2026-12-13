# CPU Builder

A desktop puzzle game for CSE 3666 (Introduction to Computer Architecture). You wire a RISC-V processor from blocks, fill in its control tables, and run assembly through what you built. Each level is a contract with tests; a failing test shows which block produced the wrong value.

## Levels

20 levels in six eras, following the course lectures.

| Era | Topic | What you do |
| --- | --- | --- |
| 1 | Datapath | Wire the single-cycle datapath step by step: fetch, R-type, load and store, branch |
| 2 | Control | Fill in the ALU control and main control tables |
| 3 | Run code | Encode and decode instructions by hand, then write programs: sum an array, call a function, load a 32-bit constant |
| 4 | Pipeline | Carry the destination register and control signals through the pipeline registers; pad with NOPs |
| 5 | Data hazards | Wire forwarding and the load-use stall; reorder code to avoid stalls |
| 6 | Control hazards | Flush the wrong path after a taken branch |

There is also a sandbox with every part and four ready-made processors (lecture datapath, extended datapath, pipeline, pipeline with forwarding) to load, change, and step through.

## How it plays

- Drag parts from the list onto the board; drag from an output to an input to wire them.
- Step, step back, or run at up to 64 cycles per second. Every wire shows its current value.
- Write assembly in the Program tab (RARS-style syntax). The Registers tab shows machine state, and the Pipeline tab draws the multi-cycle pipeline diagram from the lectures.
- Right-click deletes; `Ctrl+Z` and `Ctrl+Y` undo and redo.
- Parts that a level puts on the board are locked. Select one and press `L` (or use "Unlock to move" on its card) to open its lock and drag it somewhere else. A level's own parts cannot be deleted.
- Progress is saved automatically to `~/.cpu-builder/save.json`.

Signal names, control tables, and ALU operation codes match the course lectures.

## Unlock every level

A level opens when the one before it is completed. To open all 20 at once, for grading or a demo:

- Press `Ctrl+Shift+U` on the level select screen. Press it again to go back to normal.
- Or start the game with the environment variable `CPUBUILDER_UNLOCK_ALL=1`, for example `CPUBUILDER_UNLOCK_ALL=1 ./gradlew :composeApp:run`. The JVM property `-Dcpubuilder.unlockAll=true` does the same.

Neither changes the save file: saved progress is kept, and completing a level still records its score.

## Run it

You need a JDK on your PATH to start Gradle; Gradle downloads JDK 21 for the build itself.

```
./gradlew :composeApp:run
```

On Windows use `gradlew.bat` instead of `./gradlew`.

## Build an installer

```
./gradlew :composeApp:packageDistributionForCurrentOS
```

This produces an installer with Java bundled, so the player needs no JDK. It is built for the system the command runs on, and an installer for one system cannot be built on another.

| System | File | Folder under `composeApp/build/compose/binaries/main/` | Needs |
| --- | --- | --- | --- |
| Windows | `.msi` | `msi/` | Nothing extra; the build downloads the WiX toolset |
| Linux (Debian, Ubuntu) | `.deb` | `deb/` | `dpkg` and `fakeroot` (`sudo apt install fakeroot`) |
| macOS | `.dmg` | `dmg/` | Xcode command line tools |

To install: double-click the `.msi` or `.dmg`; on Linux run `sudo apt install ./<file>.deb`, which puts the game in `/opt/cpu-builder` (start it with `/opt/cpu-builder/bin/cpu-builder`).

## Uninstall

The installed game carries its own uninstaller. It deletes your saved progress and settings, then removes the program.

| System | How to run it |
| --- | --- |
| Windows | Open the install folder (by default `C:\Program Files\cpu-builder`), then `app\resources`, and double-click `uninstall.cmd` |
| Linux | `sh /opt/cpu-builder/lib/app/resources/uninstall.sh` (as yourself, not with `sudo`; it asks for the password when it needs it) |
| macOS | In Terminal: `bash /Applications/cpu-builder.app/Contents/app/resources/uninstall.command` |

Removing the game the usual way (Settings, then Apps on Windows; `sudo apt remove cpu-builder` on Linux; dragging the app to the Trash on macOS) also works, but leaves the saved progress and settings behind. To delete only those and keep the game, start it once with `--delete-user-data` (from the source tree: `./gradlew :composeApp:run --args="--delete-user-data"`). The uninstaller cleans up for the user who runs it; other accounts on the same computer keep their own progress.

For now only the Linux uninstaller has been tried. The Windows and macOS scripts are written but have not been run on those systems yet; if one fails, remove the game the usual way and delete the two items in the table below by hand.

What the game keeps outside its install folder:

| What | Where |
| --- | --- |
| Saved progress | `.cpu-builder` in your home folder |
| UI scale and "Reduce motion" | Java's per-user settings store, entry `edu/uconn/cpubuilder`: the registry under `HKEY_CURRENT_USER\Software\JavaSoft\Prefs` on Windows, `~/.java/.userPrefs` on Linux, `~/Library/Preferences/com.apple.java.util.prefs.plist` on macOS |

For a runnable folder without an installer, use `./gradlew :composeApp:createDistributable`; the app lands in `composeApp/build/compose/binaries/main/app/`.

## Project layout

Kotlin and Compose Multiplatform (desktop), built with Gradle. Three modules, each depending only on the one below it:

| Module | Contents |
| --- | --- |
| `composeApp` | The window: board, parts list, dock, level select |
| `game` | Levels (JSON files), the test bench that judges a board, saved progress |
| `core` | RV32I encoder and assembler, the circuit simulator, the components, and a reference CPU that every design is checked against |

Levels are JSON files in `game/src/main/resources/levels/`; adding one needs no code changes.

## Tests

```
./gradlew test
```
