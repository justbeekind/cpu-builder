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
- Progress is saved automatically to `~/.cpu-builder/save.json`.

Signal names, control tables, and ALU operation codes match the course lectures.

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

This produces an installer with Java bundled, for the system it is run on: `.msi` on Windows, `.deb` on Linux, `.dmg` on macOS. The file lands under `composeApp/build/compose/binaries/`. An installer for one system cannot be built on another.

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
