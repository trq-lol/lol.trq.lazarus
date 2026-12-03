# Benchmarks

## Method

The smoke mod has a benchmark mode. It creates a world from a fixed seed, waits 15 seconds for chunks to load, turns
the frame cap and vsync off, holds the player still and turns the camera one full circle over the run, then prints:

```text
LAZARUS-BENCH fps=… avg_ms=… p50_ms=… p99_ms=… p999_ms=… max_ms=… low1_fps=… frames=… gc=… gc_ms=… heap_mb=…
              java=… gl=… lwjgl=… optifine=…
```

`low1_fps` is the average frame rate over the slowest 1% of frames; `gc` and `gc_ms` count collections during the
run only.

```sh
./gradlew :harness:runLazarus25 -PjvmArgs="-Dlazarus.smoke.bench=60"                       # LWJGL 2
./gradlew :harness:runLwjgl3_25 -PjvmArgs="-Dlazarus.smoke.bench=60"                       # LWJGL 3, core renderer
./gradlew :harness:runLwjgl3_25 -PjvmArgs="-Dlazarus.smoke.bench=60 -Dlazarus.gl=compat"   # LWJGL 3, legacy renderer
```

Add `-Pmc=1.7.10` for Forge 1.7.10, `-Poptifine=/path/OptiFine.jar` for OptiFine and `-PshaderPack=/path/pack.zip` for a
shader pack. Figures are for Forge 1.8.9 unless a table says otherwise.
`-Dlazarus.smoke.benchDebug=true` keeps the F3 screen open. Runs on one machine vary by up to 25%, so compare several
runs of each configuration and only compare runs from the same machine.

## macOS

MacBook Air M2, macOS 26.5, Java 25.0.5, 30 second runs. On macOS the legacy renderer gets OpenGL 2.1; the core
renderer gets OpenGL 4.1.

| | Legacy OpenGL 2.1 | Core renderer |
|---|---:|---:|
| Vanilla | 160 fps | 364 fps |
| OptiFine HD U M5 | 223 fps | 528 fps |
| OptiFine, F3 open | | 507 fps |

With shader packs, OptiFine HD U M5:

| Pack | Legacy OpenGL 2.1 | Core renderer |
|---|---|---|
| BSL 10.1.8 | 26 fps; shadow program does not compile | 81 fps, all programs |
| Sildur's Vibrant 2.02 Medium | 120 fps; one composite pass does not compile | 107 fps, all programs |
| Complementary Reimagined r5.10 | does not load | 76 fps, all programs |

Apple's OpenGL 2.1 only accepts GLSL 1.20, which is why packs lose programs on the legacy renderer. The core renderer
compiles all of them, so on Sildur's it does more work than the legacy renderer and the two are not directly
comparable.

### Forge 1.7.10 and 1.8.9

Mac mini M2, macOS 26.5, Java 25.0.5, vanilla, 30 second runs: four per version on the core renderer, two on the
legacy renderer.

| | Core renderer, mean | Range | p50 | p99 | Legacy OpenGL 2.1, mean | Collections per run |
|---|---:|---:|---:|---:|---:|---:|
| Forge 1.8.9 | 205 fps | 191 to 214 fps | 4.1 ms | 10.1 ms | 98 fps | 46 (82 ms) |
| Forge 1.7.10 | 188 fps | 175 to 193 fps | 4.6 ms | 10.4 ms | 104 fps | 10 (18 ms) |

On the core renderer Forge 1.7.10 measures about 8% below 1.8.9, with overlapping runs; on the legacy renderer it
measures 6% above. Both allocate less on 1.7.10. The core renderer is about twice as fast as the legacy one for
either version. Compare these with each other, not with the MacBook Air figures above.

Forge 1.7.10 with OptiFine HD U E7 on a second Apple silicon Mac (Mac14,15, macOS 26.5, Java 23), two 30 second
runs each, mean frame rate:

| | Core renderer | Legacy OpenGL 2.1 |
|---|---:|---:|
| Vanilla | 181 fps | 102 fps |
| OptiFine | 257 fps | 137 fps |
| OptiFine with BSL 10.1.8 | 30 fps | 17 fps; `gbuffers_basic` and `shadow` do not compile |

As with 1.8.9, BSL only compiles in full on the core renderer on macOS.

## Windows

Windows 10, NVIDIA RTX 4070, Java 25.0.4, 1280×720, render distance 8.

| | Vanilla | OptiFine HD U M5 |
|---|---:|---:|
| LWJGL 2 | 491 fps | 1475 fps |
| LWJGL 3 | 1239 fps | 1382 fps |
| LWJGL 3, core renderer | 740 fps | 2270 fps |

On a driver with a fast legacy OpenGL path, the core renderer is slower on vanilla, where the frame is mostly the
game's own CPU work, and faster with OptiFine. Stock Forge 1.8.9 on Java 8 measures in the same range as Lazarus on
Java 25 (666 fps vanilla on LWJGL 2).

### Forge 1.7.10 and 1.8.9

Same machine, vanilla, two 30 second runs per configuration, mean frame rate. The game's default VBO setting; the
table above predates a harness fix and some of its runs had VBOs on.

| | Forge 1.7.10 | p50 | Forge 1.8.9 | p50 |
|---|---:|---:|---:|---:|
| Stock Forge on Java 8, LWJGL 2 | 743 fps | 1.13 ms | | |
| LWJGL 2 | 730 fps | 1.19 ms | 488 fps | 1.93 ms |
| LWJGL 3, legacy renderer | 746 fps | 1.16 ms | 739 fps | 1.28 ms |
| LWJGL 3, core renderer, 0.5.0 | 434 fps (509, 360) | 1.90 ms | 902 fps | 1.06 ms |
| LWJGL 3, core renderer, 0.5.1 | 627 fps | 1.24 ms | 888 fps | 1.07 ms |

Lazarus on Java 25 matches stock Forge 1.7.10 on Java 8. Minecraft 1.7.10's models draw each face separately, so its
display lists replay up to twice the draw calls of 1.8.9. 0.5.1 joins them into one draw where it can; on the core
renderer 1.7.10 is now about 12% below the legacy renderer (709 fps in the same session).

Forge 1.7.10 with OptiFine HD U E7, same method:

| | OptiFine | OptiFine with BSL 10.1.8 |
|---|---:|---:|
| Stock Forge on Java 8, LWJGL 2 | 1212 fps | 92 fps |
| LWJGL 2 | 1147 fps | 92 fps (one run of 244 fps left out) |
| LWJGL 3, legacy renderer | 1149 fps | 90 fps |
| LWJGL 3, core renderer, 0.5.0 | 912 fps (1033, 791) | 117 fps |
| LWJGL 3, core renderer, 0.5.1 | 1011 fps | |

With BSL the core renderer is about 25% faster than every other configuration. Forge 1.8.9 with OptiFine HD U M5 on
the core renderer measures 2924 fps on 0.5.1.

## Garbage collectors

Java 25, vanilla, two runs per collector, mean frame rate:

| Collector | Windows, RTX 4070, LWJGL 3 legacy renderer | macOS, Apple M2, core renderer |
|-----------|---:|---:|
| G1 (default) | 775 fps | 356 fps |
| Parallel | 923 fps | 375 fps |
| ZGC | 731 fps | 348 fps |
| Shenandoah | 737 fps | 349 fps |

The differences are within run-to-run noise on the M2, and with OptiFine G1 and Parallel measure the same (525 and
521 fps). ZGC uses two to three times the heap of the others. Lazarus keeps the JVM's default, G1;
`-XX:+UseParallelGC` is a reasonable alternative on machines where it measures better.
