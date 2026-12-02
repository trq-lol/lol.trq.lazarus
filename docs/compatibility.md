# Compatibility

## Tested

Each row was booted with the development harness: real Minecraft 1.8.9 and Forge 11.15.1.2318, downloaded from
Mojang and Forge, launched through Lazarus.

| Java | Forge only | + Mixin 0.7.11 mod | + OptiFine HD U M5 | World | Where |
|------|-----------|--------------------|--------------------|-------|-------|
| 17 (Temurin 17.0.19) | ✔ | ✔ | ✔ | ✔ | Windows 10 |
| 21 (Corretto 21.0.9) | ✔ | ✔ | ✔ | ✔ | Windows 10 |
| 25 (Corretto 25.0.4) | ✔ | ✔ | ✔ | ✔ | Windows 10 |
| 17, 21, 25 (Temurin) | ✔ | ✔ | not run (OptiFine cannot be redistributed) | | Linux, CI, Xvfb with software OpenGL |

"Forge only" means the main menu is reached with FML, Forge and a test mod loaded. "Mixin" means a mod that bundles
Mixin 0.7.11 and registers through `MixinTweaker`, the way most 1.8.9 mods do, injected into `GuiMainMenu`.
"World" means a new singleplayer world was created and played for five seconds on the integrated server.

### Forge 1.7.10

Minecraft 1.7.10 and Forge 10.13.4.1614, booted the same way with `-Pmc=1.7.10`.

| Java | LWJGL | Renderer | Forge only | + Mixin 0.7.11 mod | World | Where |
|------|-------|----------|-----------|--------------------|-------|-------|
| 17, 21, 25 | 2.9.1 | legacy | ✔ | ✔ | ✔ | Linux, Xvfb with software OpenGL |
| 21, 25 | 2.9.1 | legacy, stock class path with no agent | ✔ | ✔ | ✔ | Linux, Xvfb with software OpenGL |
| 17, 21, 25 | 3 | legacy | ✔ | ✔ | ✔ | Linux, Xvfb with software OpenGL |
| 25 | 3 | core, stock class path with no agent | ✔ | ✔ | ✔ | Linux, Xvfb with software OpenGL |
| 17, 21 | 3 | core | ✔ | ✔ | ✔ | Linux, Xvfb with software OpenGL |
| 25 | 3 | core, with a post shader and the hurt tint | ✔ | ✔ | ✔ | Linux, Xvfb with software OpenGL |
| 25 | 3 | core, with the hurt tint | ✔ | ✔ | ✔ | macOS 26.5, Apple M2 |
| 25 | 3 | legacy (OpenGL 2.1) | ✔ | ✔ | ✔ | macOS 26.5, Apple M2 |
| 25 | 2.9.1 | legacy | ✔ | ✔ | ✔ | Windows 10, NVIDIA RTX 4070 |
| 25 | 3 | legacy and core | ✔ | ✔ | ✔ | Windows 10, NVIDIA RTX 4070 |
| 25 | 2.9.1 | legacy, OptiFine HD U E7 | ✔ | ✔ | ✔ | Windows 10, NVIDIA RTX 4070 |
| 25 | 3 | legacy and core, OptiFine HD U E7 | ✔ | | ✔ | Windows 10, NVIDIA RTX 4070 |
| 25 | 2.9.1, 3 | legacy and core, OptiFine HD U E7 with BSL 10.1.8 | ✔ | | ✔ | Windows 10, NVIDIA RTX 4070 |
| 23 | 3 | legacy and core, OptiFine HD U E7, with and without BSL 10.1.8 | ✔ | | ✔ | macOS 26.5, Apple silicon |

The core renderer's output matches the legacy renderer's in a screenshot of the same world. No driver errors were
reported on any machine. The profiles the installer writes for Forge 1.7.10, on LWJGL 2 and on LWJGL 3, were
launched with `runProfile` from a directory whose path contains a space. With OptiFine and BSL the core renderer's
screenshot matches the legacy renderer's on Windows; on macOS the legacy renderer's OpenGL 2.1 cannot compile two of
BSL's programs, so only the core renderer draws shadows. OptiFine E7 logs `Invalid enum at pre-final` every frame with BSL; stock
Forge on Java 8 logs the same. Complementary Reimagined refuses OptiFine on 1.7.10 and asks for Angelica, on every
renderer. Not yet run on 1.7.10: mods other than the test mods.

The core renderer (the LWJGL 3 default, see [core renderer](core-renderer.md)) boots into a world with no driver
errors on Windows (NVIDIA), Linux (Mesa, in CI) and macOS (Apple M2), with OptiFine and with the BSL, Complementary
Reimagined and Sildur's Vibrant shader packs.

Also tested:

- **Stock class path, no agent, no flags** (`runBare21`, `runBare25`): the bootstrap relaunches and the game boots.
- **An installed launcher profile** (`runProfile`): the version and profile the installer writes, launched the way
  the official launcher launches legacy versions, from a directory whose path contains a space.

## Expected to work

- Other Forge 1.8.9 builds that share 11.15.1.2318's internals.
- Mods that only use Forge APIs.
- Mods that bundle Mixin 0.7.x, relocated or not.
- Coremods and `ITweaker` mods, including ones in the `mods` folder.

## Known limitations

- **Mods that reach into JDK internals themselves**, beyond what Forge does, may still fail. The agent opens the JDK
  to the game's class loaders, which covers plain reflection; removed APIs are only replaced where Forge, FML,
  Mixin 0.7 or OptiFine used them. Report anything else as an issue with the stack trace.
- **Nashorn** (the `javax.script` JavaScript engine) left the JDK in Java 15. Mods that script with it need the
  standalone `org.openjdk.nashorn` library, which uses a different package.
- **LWJGL 2.9.4 by default**, which runs on Java 17 to 25 on Windows and Linux x64. The optional LWJGL 3 install
  ([lwjgl3.md](lwjgl3.md)) runs on Apple silicon (tested on an M2 with macOS 26.5).
- **Minecraft and Forge versions other than 1.8.9 and 1.7.10** are not supported.
- **Servers** are out of scope: Lazarus is for the client.
- **macOS, LWJGL 3:** while another app has focus right after the game pauses (for example a launcher overlay such as
  Raycast), the cursor can stay hidden over that app; it returns as soon as the game has focus again.
- **macOS, legacy renderer:** Apple gives legacy programs OpenGL 2.1, so OptiFine's VBO regions (which need OpenGL
  3.1) are unavailable and shader packs lose programs that need GLSL 1.30 or newer. OptiFine's log calls this
  "OpenGL 1.3", a typo for 3.1. The core renderer has neither limit.
