/* SPDX-License-Identifier: LGPL-3.0-or-later */
package lol.trq.lazarus.harness;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Development launcher: downloads Minecraft and Forge, builds the class path, and boots the game on a chosen
 * JDK, either the stock way (LaunchWrapper, Java 8) or through Lazarus.
 *
 * <p>Arguments are {@code key=value} pairs: {@code java} (path to a java executable, required), {@code mc} (the
 * Minecraft version, {@code 1.8.9} by default), {@code mode} ({@code
 * lazarus} or {@code stock}), {@code runtime} (the Lazarus runtime jar), {@code extra} (extra class path jars,
 * separated by the path separator), {@code mods} (jars copied into the mods directory), {@code cache}, {@code
 * gameDir}, {@code timeout} (seconds; 0, or {@code -Dlazarus.smoke.stay=true} in {@code jvmArgs}, waits forever).
 */
public final class DevLaunch {
    static final String MANIFEST = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";
    static final String FORGE_MAVEN = "https://maven.minecraftforge.net/";
    static final String MOJANG_LIBS = "https://libraries.minecraft.net/";

    private final HttpClient http = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(20))
            .build();
    private final Path cache;
    private final Game game;
    private String assetIndex;

    DevLaunch(Path cache, Game game) {
        this.cache = cache;
        this.game = game;
    }

    public static void main(String[] args) throws Exception {
        Map<String, String> opts = new LinkedHashMap<>();
        for (String arg : args) {
            int eq = arg.indexOf('=');
            if (eq > 0) {
                opts.put(arg.substring(0, eq), arg.substring(eq + 1));
            }
        }
        String javaExe = require(opts, "java");
        String mode = opts.getOrDefault("mode", "lazarus");
        Path cache = Path.of(opts.getOrDefault("cache", "build/harness-cache")).toAbsolutePath();
        Path gameDir = Path.of(opts.getOrDefault("gameDir", "build/harness-run/" + mode))
                .toAbsolutePath();
        long timeout = Long.parseLong(opts.getOrDefault("timeout", "240"));

        Game game = Game.of(opts.getOrDefault("mc", Game.FORGE_1_8_9.minecraft()));
        DevLaunch launch = new DevLaunch(cache, game);
        List<Path> classpath = new ArrayList<>();
        boolean useLwjgl3 = Boolean.parseBoolean(opts.getOrDefault("lwjgl3", "false"));
        Path natives = launch.vanilla(classpath, useLwjgl3, mode.equals("bare"));
        if (useLwjgl3) {
            classpath.add(Path.of(require(opts, "lwjgl3Jar")).toAbsolutePath());
        }
        boolean lazarus = !mode.equals("stock");
        launch.forge(classpath, mode.equals("lazarus") ? lazarusLibraries(Path.of(require(opts, "runtime"))) : null);
        if (mode.equals("lazarus")) {
            classpath.add(0, Path.of(require(opts, "runtime")).toAbsolutePath());
        } else if (mode.equals("bare")) {
            // Worst case for the bootstrap: stock Forge class path with asm-all, Lazarus last, no agent, no flags.
            classpath.add(Path.of(require(opts, "runtime")).toAbsolutePath());
        }
        for (String extra : opts.getOrDefault("extra", "").split(File.pathSeparator)) {
            if (!extra.isBlank()) {
                classpath.add(Path.of(extra).toAbsolutePath());
            }
        }

        Files.createDirectories(gameDir.resolve("mods"));
        try (var old = Files.list(gameDir.resolve("mods"))) {
            for (Path p : old.toList()) {
                Files.deleteIfExists(p);
            }
        }
        for (String mod : opts.getOrDefault("mods", "").split(File.pathSeparator)) {
            if (!mod.isBlank()) {
                Path src = Path.of(mod);
                Files.copy(
                        src, gameDir.resolve("mods").resolve(src.getFileName()), StandardCopyOption.REPLACE_EXISTING);
            }
        }
        writeMutedOptions(gameDir);
        // Screenshots and benchmarks need the world, not the pause menu that opens when the window loses focus.
        setOption(gameDir.resolve("options.txt"), "pauseOnLostFocus", "false");
        // Keep Forge's splash screen on (OptiFine turns it off), so the splash thread's rendering is always exercised.
        Files.createDirectories(gameDir.resolve("config"));
        setOption(gameDir.resolve("config").resolve("splash.properties"), "enabled", "true");
        deleteSmokeWorlds(gameDir);
        selectShaderPack(gameDir, opts.getOrDefault("shaderPack", ""));
        if (!opts.getOrDefault("useVbo", "").isBlank()) {
            setOption(gameDir.resolve("options.txt"), "useVbo", opts.get("useVbo"));
        }

        List<String> command = new ArrayList<>();
        command.add(javaExe);
        command.add("-Xmx2G");
        command.add("-Djava.library.path=" + natives);
        command.add("-Dfml.ignoreInvalidMinecraftCertificates=true");
        command.add("-Dfml.ignorePatchDiscrepancies=true");
        if (mode.equals("lazarus")) {
            command.add("-javaagent:" + Path.of(require(opts, "runtime")).toAbsolutePath());
            command.addAll(List.of(
                    "-XX:+IgnoreUnrecognizedVMOptions",
                    "--enable-native-access=ALL-UNNAMED",
                    "--sun-misc-unsafe-memory-access=allow",
                    "-XX:-UseBASE64Intrinsics"));
        }
        command.addAll(List.of(opts.getOrDefault("jvmArgs", "").split(" ")).stream()
                .filter(s -> !s.isBlank())
                .toList());
        command.add("-cp");
        command.add(String.join(
                File.pathSeparator, classpath.stream().map(Path::toString).toList()));
        command.add(lazarus ? "lol.trq.lazarus.launch.Lazarus" : "net.minecraft.launchwrapper.Launch");
        command.addAll(List.of(
                "--username",
                "Lazarus",
                "--version",
                game.forge(),
                "--gameDir",
                gameDir.toString(),
                "--assetsDir",
                cache.resolve("assets").toString(),
                "--assetIndex",
                launch.assetIndex(),
                "--uuid",
                "00000000000000000000000000000000",
                "--accessToken",
                "0",
                "--userProperties",
                "{}",
                "--userType",
                "legacy",
                "--tweakClass",
                game.tweaker()));

        System.out.println("[harness] Forge " + game.forge() + ", " + mode + " on " + javaExe);
        Process process = new ProcessBuilder(command)
                .directory(gameDir.toFile())
                .inheritIO()
                .start();
        boolean stay = opts.getOrDefault("jvmArgs", "").contains("-Dlazarus.smoke.stay=true");
        if (stay || timeout <= 0) {
            process.waitFor();
        } else if (!process.waitFor(timeout, TimeUnit.SECONDS)) {
            process.descendants().forEach(ProcessHandle::destroyForcibly);
            process.destroyForcibly();
            System.out.println("[harness] TIMEOUT after " + timeout + "s");
            System.exit(124);
        }
        System.out.println("[harness] exit " + process.exitValue());
        System.exit(process.exitValue());
    }

    Path vanilla(List<Path> classpath) throws IOException, InterruptedException {
        return vanilla(classpath, false, false);
    }

    /** LWJGL 3 version used when a launch replaces LWJGL 2. */
    static final String LWJGL3 = "3.4.3";

    /**
     * Adds Minecraft's libraries and client jar to the class path and extracts natives.
     *
     * @param lwjgl3 whether to replace LWJGL 2 (its jar and natives) with LWJGL 3
     * @return the natives directory
     */
    Path vanilla(List<Path> classpath, boolean lwjgl3, boolean keepLwjgl2) throws IOException, InterruptedException {
        JsonObject manifest = json(fetch(MANIFEST, cache.resolve("version_manifest_v2.json"), false));
        String url = null;
        for (JsonElement v : manifest.getAsJsonArray("versions")) {
            if (v.getAsJsonObject().get("id").getAsString().equals(game.minecraft())) {
                url = v.getAsJsonObject().get("url").getAsString();
            }
        }
        JsonObject version = json(fetch(url, cache.resolve("versions/" + game.minecraft() + ".json"), true));
        assetIndex = version.get("assets").getAsString();
        Path natives = cache.resolve("natives/" + game.minecraft() + (lwjgl3 && !keepLwjgl2 ? "-lwjgl3" : ""));
        Files.createDirectories(natives);
        for (JsonElement el : version.getAsJsonArray("libraries")) {
            JsonObject lib = el.getAsJsonObject();
            if (!allowed(lib)) {
                continue;
            }
            String libName = lib.get("name").getAsString();
            if (lwjgl3
                    && !keepLwjgl2
                    && (libName.startsWith("org.lwjgl.lwjgl:lwjgl:")
                            || libName.startsWith("org.lwjgl.lwjgl:lwjgl-platform:"))) {
                continue;
            }
            JsonObject downloads = lib.getAsJsonObject("downloads");
            if (downloads.has("artifact")) {
                JsonObject art = downloads.getAsJsonObject("artifact");
                classpath.add(fetch(
                        art.get("url").getAsString(),
                        cache.resolve("libraries/" + art.get("path").getAsString()),
                        true));
            }
            if (lib.has("natives") && lib.getAsJsonObject("natives").has(osKey())) {
                String classifier = lib.getAsJsonObject("natives")
                        .get(osKey())
                        .getAsString()
                        .replace("${arch}", "64");
                JsonObject art = downloads.getAsJsonObject("classifiers").getAsJsonObject(classifier);
                Path jar = fetch(
                        art.get("url").getAsString(),
                        cache.resolve("libraries/" + art.get("path").getAsString()),
                        true);
                extractNatives(jar, natives);
            }
        }
        if (lwjgl3) {
            String classifier =
                    switch (osKey()) {
                        case "windows" -> "natives-windows";
                        case "osx" ->
                            System.getProperty("os.arch").contains("aarch64") ? "natives-macos-arm64" : "natives-macos";
                        default -> "natives-linux";
                    };
            for (String module : List.of("lwjgl", "lwjgl-glfw", "lwjgl-opengl", "lwjgl-openal")) {
                classpath.add(maven(MAVEN_CENTRAL, "org.lwjgl:" + module + ":" + LWJGL3));
                classpath.add(maven(MAVEN_CENTRAL, "org.lwjgl:" + module + ":" + LWJGL3 + ":" + classifier));
            }
        }
        JsonObject client = version.getAsJsonObject("downloads").getAsJsonObject("client");
        classpath.add(
                fetch(client.get("url").getAsString(), cache.resolve("versions/" + game.minecraft() + ".jar"), true));
        return natives;
    }

    /** {@return the asset index Minecraft's version names; known once {@link #vanilla} has run} */
    String assetIndex() {
        return assetIndex;
    }

    private void forge(List<Path> classpath, JsonObject lazarus) throws IOException, InterruptedException {
        List<String> removed = new ArrayList<>();
        if (lazarus != null) {
            lazarus.getAsJsonArray("remove").forEach(e -> removed.add(e.getAsString()));
        }
        String path = game.universalJarPath();
        Path universal = fetch(FORGE_MAVEN + path, cache.resolve("libraries/" + path), true);
        JsonObject profile;
        try (ZipFile zip = new ZipFile(universal.toFile())) {
            try (InputStream in = zip.getInputStream(zip.getEntry("version.json"))) {
                profile = JsonParser.parseString(new String(in.readAllBytes())).getAsJsonObject();
            }
        }
        List<Path> forgeLibs = new ArrayList<>();
        for (JsonElement el : profile.getAsJsonArray("libraries")) {
            JsonObject lib = el.getAsJsonObject();
            String name = lib.get("name").getAsString();
            if (name.startsWith("net.minecraftforge:forge:")) {
                continue;
            }
            if (lib.has("clientreq") && !lib.get("clientreq").getAsBoolean()) {
                continue;
            }
            if (removed.stream().anyMatch(r -> name.startsWith(r + ":"))) {
                continue;
            }
            if (alreadyPresent(classpath, name)) {
                continue;
            }
            String base = lib.has("url") ? lib.get("url").getAsString() : MOJANG_LIBS;
            forgeLibs.add(mavenWithFallback(base, name));
        }
        if (lazarus != null) {
            JsonArray add = lazarus.has("add") ? lazarus.getAsJsonArray("add") : new JsonArray();
            for (JsonElement el : add) {
                JsonObject lib = el.getAsJsonObject();
                forgeLibs.add(
                        maven(lib.get("url").getAsString(), lib.get("name").getAsString()));
            }
        }
        classpath.addAll(0, forgeLibs);
        classpath.add(0, universal);
    }

    /** Reads {@code libraries.json} from the Lazarus runtime jar. */
    static JsonObject lazarusLibraries(Path runtime) throws IOException {
        try (ZipFile zip = new ZipFile(runtime.toFile())) {
            try (InputStream in = zip.getInputStream(zip.getEntry("lol/trq/lazarus/libraries.json"))) {
                return JsonParser.parseString(new String(in.readAllBytes())).getAsJsonObject();
            }
        }
    }

    private static boolean alreadyPresent(List<Path> classpath, String coordinate) {
        String[] parts = coordinate.split(":");
        String file = parts[1] + "-" + parts[2] + ".jar";
        return classpath.stream().anyMatch(p -> p.getFileName().toString().equals(file));
    }

    private Path mavenWithFallback(String base, String coordinate) throws IOException, InterruptedException {
        List<String> bases =
                new ArrayList<>(List.of(base, FORGE_MAVEN, MOJANG_LIBS, "https://repo1.maven.org/maven2/"));
        IOException last = null;
        for (String b : bases) {
            try {
                return maven(b, coordinate);
            } catch (IOException e) {
                last = e;
            }
        }
        throw last;
    }

    static final String MAVEN_CENTRAL = "https://repo1.maven.org/maven2/";

    private Path maven(String base, String coordinate) throws IOException, InterruptedException {
        String[] parts = coordinate.split(":");
        String classifier = parts.length > 3 ? "-" + parts[3] : "";
        String path = parts[0].replace('.', '/') + "/" + parts[1] + "/" + parts[2] + "/" + parts[1] + "-" + parts[2]
                + classifier + ".jar";
        if (!base.endsWith("/")) {
            base = base + "/";
        }
        return fetch(base + path, cache.resolve("libraries/" + path), true);
    }

    private Path fetch(String url, Path target, boolean cached) throws IOException, InterruptedException {
        if (cached && Files.isRegularFile(target) && Files.size(target) > 0) {
            return target;
        }
        Files.createDirectories(target.getParent());
        HttpResponse<Path> response = http.send(
                HttpRequest.newBuilder(URI.create(url))
                        .header("User-Agent", "lazarus-harness")
                        .build(),
                HttpResponse.BodyHandlers.ofFile(target));
        if (response.statusCode() != 200) {
            Files.deleteIfExists(target);
            throw new IOException("GET " + url + " -> " + response.statusCode());
        }
        System.out.println("[harness] fetched " + url);
        return target;
    }

    static boolean allowed(JsonObject lib) {
        if (!lib.has("rules")) {
            return true;
        }
        boolean allow = false;
        for (JsonElement el : lib.getAsJsonArray("rules")) {
            JsonObject rule = el.getAsJsonObject();
            boolean matches = !rule.has("os")
                    || rule.getAsJsonObject("os").get("name").getAsString().equals(osKey());
            if (matches) {
                allow = rule.get("action").getAsString().equals("allow");
            }
        }
        return allow;
    }

    static String osKey() {
        String os = System.getProperty("os.name").toLowerCase();
        return os.contains("win") ? "windows" : os.contains("mac") ? "osx" : "linux";
    }

    private static void extractNatives(Path jar, Path dir) throws IOException {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            for (ZipEntry e : java.util.Collections.list(zip.entries())) {
                if (e.isDirectory() || e.getName().startsWith("META-INF")) {
                    continue;
                }
                Path out = dir.resolve(e.getName()).normalize();
                if (!out.startsWith(dir)) {
                    continue;
                }
                Files.createDirectories(out.getParent());
                try (InputStream in = zip.getInputStream(e)) {
                    Files.copy(in, out, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    /**
     * Copies an OptiFine shader pack into the game folder and selects it, or turns shaders off when none is given.
     * Shader packs also run with VBOs on, the path OptiFine's shaders are written for; other runs use the game's
     * default, so a shader run does not change later benchmarks.
     */
    private static void selectShaderPack(Path gameDir, String pack) throws IOException {
        Path packs = gameDir.resolve("shaderpacks");
        Files.createDirectories(packs);
        String selected = "OFF";
        if (!pack.isBlank()) {
            Path source = Path.of(pack);
            Files.copy(source, packs.resolve(source.getFileName()), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            selected = source.getFileName().toString();
            setOption(gameDir.resolve("options.txt"), "useVbo", "true");
            // OptiFine refuses to load shaders with Fast Render or antialiasing on.
            setOption(gameDir.resolve("optionsof.txt"), "ofFastRender", "false");
            setOption(gameDir.resolve("optionsof.txt"), "ofAaLevel", "0");
        } else {
            removeOption(gameDir.resolve("options.txt"), "useVbo");
        }
        setOption(gameDir.resolve("optionsshaders.txt"), "shaderPack", selected);
    }

    /** Sets {@code key:value} ({@code key=value} in optionsshaders.txt) in an options file, keeping other lines. */
    private static void setOption(Path file, String key, String value) throws IOException {
        String name = file.getFileName().toString();
        String separator = name.equals("optionsshaders.txt") || name.endsWith(".properties") ? "=" : ":";
        List<String> lines =
                Files.exists(file) ? new java.util.ArrayList<>(Files.readAllLines(file)) : new java.util.ArrayList<>();
        lines.removeIf(line -> line.startsWith(key + separator));
        lines.add(key + separator + value);
        Files.write(file, lines);
    }

    /** Removes {@code key} from a {@code key:value} options file, if the file exists. */
    private static void removeOption(Path file, String key) throws IOException {
        if (Files.exists(file)) {
            List<String> lines = new java.util.ArrayList<>(Files.readAllLines(file));
            if (lines.removeIf(line -> line.startsWith(key + ":"))) {
                Files.write(file, lines);
            }
        }
    }

    /** Removes the smoke mod's worlds, including the per-run ones older builds left behind. */
    private static void deleteSmokeWorlds(Path gameDir) throws IOException {
        Path saves = gameDir.resolve("saves");
        if (!Files.isDirectory(saves)) {
            return;
        }
        try (var worlds = Files.list(saves)) {
            for (Path world : worlds.filter(p -> p.getFileName().toString().startsWith("lazarus-smoke"))
                    .toList()) {
                try (var tree = Files.walk(world)) {
                    for (Path p :
                            tree.sorted(java.util.Comparator.reverseOrder()).toList()) {
                        Files.deleteIfExists(p);
                    }
                }
            }
        }
    }

    private static void writeMutedOptions(Path gameDir) throws IOException {
        Path options = gameDir.resolve("options.txt");
        if (!Files.exists(options)) {
            Files.writeString(options, "soundCategory_master:0.0\nmusicVolume:0.0\nfboEnable:true\n");
        }
    }

    private static JsonObject json(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
    }

    private static String require(Map<String, String> opts, String key) {
        String v = opts.get(key);
        if (v == null || v.isBlank()) {
            throw new IllegalArgumentException("missing " + key + "=...");
        }
        return v;
    }
}
