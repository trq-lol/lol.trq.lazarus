/* SPDX-License-Identifier: LGPL-3.0-or-later */
package lol.trq.lazarus.compat;

import java.io.File;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Libraries Lazarus adds to the class path, which FML must not scan for mods. */
public final class Libraries {
    /** File name prefixes of the libraries a Lazarus launch profile adds. */
    static final List<String> PREFIXES = List.of(
            "lol.trq.lazarus", "asm-", "mixin-", "sponge-mixin-", "mixinextras-", "lwjgl-", "commons-compress-");

    private static final Set<String> CLASS_PATH_LIBRARIES = Stream.of(
                    System.getProperty("java.class.path", "").split(File.pathSeparator))
            .map(File::new)
            .filter(Libraries::isLibrary)
            .map(File::getName)
            .collect(Collectors.toUnmodifiableSet());

    private Libraries() {}

    /**
     * Replaces {@code List.contains} in Forge 1.7.10's mod discoverer, which looks a jar's file name up in its list of
     * known libraries before scanning it for mods.
     *
     * @param known FML's list of library file names
     * @param fileName the jar's file name
     * @return whether FML knows the jar, or it is a library Lazarus put on the class path
     */
    public static boolean isKnownLibrary(List<?> known, Object fileName) {
        return known.contains(fileName) || CLASS_PATH_LIBRARIES.contains(fileName);
    }

    /**
     * {@return whether a class path jar is a library rather than a mod}
     *
     * <p>Extra prefixes can be given, comma-separated, in {@code -Dlazarus.libraryPrefixes}.
     *
     * @param file the jar
     */
    public static boolean isLibrary(File file) {
        String name = file.getName();
        if (!name.endsWith(".jar")) {
            return false;
        }
        String extra = System.getProperty("lazarus.libraryPrefixes", "");
        return Stream.concat(PREFIXES.stream(), Stream.of(extra.split(",")))
                .filter(p -> !p.isBlank())
                .anyMatch(name::startsWith);
    }
}
