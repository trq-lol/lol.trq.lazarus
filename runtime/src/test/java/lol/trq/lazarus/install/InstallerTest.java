/* SPDX-License-Identifier: LGPL-3.0-or-later */
package lol.trq.lazarus.install;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class InstallerTest {
    private static final String FORGE_1_8_9 = "1.8.9-forge1.8.9-11.15.1.2318-1.8.9";
    private static final String FORGE_1_7_10 = "1.7.10-Forge10.13.4.1614-1.7.10";

    @Test
    void minecraftVersionReadsBothForgeIdShapes() {
        assertEquals("1.8.9", VanillaInstall.minecraftVersion(FORGE_1_8_9));
        assertEquals("1.7.10", VanillaInstall.minecraftVersion(FORGE_1_7_10));
        assertNull(VanillaInstall.minecraftVersion("1.12.2-forge-14.23.5.2859"));
        assertNull(VanillaInstall.minecraftVersion("1.7.10"));
    }

    @Test
    void profileNameCarriesTheMinecraftVersion() {
        assertEquals("Forge 1.8.9 (Lazarus)", Installer.profileName(FORGE_1_8_9, false));
        assertEquals("Forge 1.7.10 (Lazarus, LWJGL 3)", Installer.profileName(FORGE_1_7_10, true));
        assertEquals("Forge (Lazarus)", Installer.profileName("custom", false));
    }

    @Test
    void forgeVersionsListsSupportedForgeAndSkipsLazarusVersions(@TempDir Path dir) throws Exception {
        for (String id : List.of(FORGE_1_8_9, FORGE_1_7_10, FORGE_1_7_10 + "-lazarus", "1.12.2-forge-14.23.5.2859")) {
            Path version = Files.createDirectories(dir.resolve("versions").resolve(id));
            Files.writeString(version.resolve(id + ".json"), "{}");
        }
        assertEquals(List.of(FORGE_1_8_9, FORGE_1_7_10), new VanillaInstall(dir, null, "test").forgeVersions());
    }
}
