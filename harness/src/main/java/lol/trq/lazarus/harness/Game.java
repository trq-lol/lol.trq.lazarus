/* SPDX-License-Identifier: LGPL-3.0-or-later */
package lol.trq.lazarus.harness;

import java.util.List;

/**
 * A Minecraft and Forge pair the harness can boot.
 *
 * @param minecraft the Minecraft version id
 * @param forge the Forge version as it appears in Forge's Maven path
 * @param tweaker FML's tweak class
 */
record Game(String minecraft, String forge, String tweaker) {
    static final Game FORGE_1_8_9 =
            new Game("1.8.9", "1.8.9-11.15.1.2318-1.8.9", "net.minecraftforge.fml.common.launcher.FMLTweaker");
    static final Game FORGE_1_7_10 =
            new Game("1.7.10", "1.7.10-10.13.4.1614-1.7.10", "cpw.mods.fml.common.launcher.FMLTweaker");

    static final List<Game> ALL = List.of(FORGE_1_8_9, FORGE_1_7_10);

    static Game of(String minecraft) {
        return ALL.stream()
                .filter(game -> game.minecraft().equals(minecraft))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("no harness support for Minecraft " + minecraft));
    }

    String universalJarPath() {
        return "net/minecraftforge/forge/" + forge + "/forge-" + forge + "-universal.jar";
    }
}
