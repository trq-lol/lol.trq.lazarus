/* SPDX-License-Identifier: LGPL-3.0-or-later */
package lol.trq.lazarus.smoke;

import java.io.File;
import java.lang.reflect.Method;
import java.util.function.Supplier;

/**
 * The smoke test itself, shared by the mod entry classes of each FML generation. When the main menu has been up for a
 * while it prints a report line; with {@code -Dlazarus.smoke.world=true} it then creates a singleplayer world, plays
 * in it for a while and reports again. It exits the game at the end unless {@code -Dlazarus.smoke.stay=true}.
 *
 * <p>With {@code -Dlazarus.smoke.bench=<seconds>} the world stage becomes a benchmark: once the world has loaded and
 * settled it turns the frame cap and vsync off, holds the player still and turns the camera one full circle over the
 * given time, then prints frame time statistics on a {@code LAZARUS-BENCH} line.
 *
 * <p>With {@code -Dlazarus.smoke.hurt=true} the world stage spawns a sheep in front of the player and holds it in its
 * hurt state, so the screenshot shows the red damage tint. {@code -Dlazarus.smoke.postShader=<name>} turns on one of
 * the game's post-processing shaders (for example {@code invert} or {@code blobs2}) when the world loads.
 *
 * <p>Minecraft is reached by reflection with SRG names, the names Forge uses at run time, which Minecraft 1.7.10 and
 * 1.8.9 share for everything used here.
 */
public final class SmokeRun {
    private static final String MAIN_MENU = "net.minecraft.client.gui.GuiMainMenu";
    private static final int MENU_TICKS = Integer.getInteger("lazarus.smoke.ticks", 40);
    private static final int WORLD_TICKS = Integer.getInteger("lazarus.smoke.worldTicks", 100);
    private static final boolean WORLD = Boolean.getBoolean("lazarus.smoke.world");
    private static final boolean SCREENSHOT = Boolean.getBoolean("lazarus.smoke.screenshot");
    private static final String POST_SHADER = System.getProperty("lazarus.smoke.postShader");
    private static final boolean HURT = Boolean.getBoolean("lazarus.smoke.hurt");
    private static final int BENCH_SECONDS = Integer.getInteger("lazarus.smoke.bench", 0);
    private static final int BENCH_SETTLE_TICKS = Integer.getInteger("lazarus.smoke.benchSettleTicks", 300);

    private enum Stage {
        BOOTING,
        MENU,
        LOADING_WORLD,
        IN_WORLD,
        DONE
    }

    private final ClassLoader loader;
    private final Supplier<String> activeMods;
    private final Runnable exitFallback;
    private final Bench bench = new Bench(BENCH_SECONDS);
    private Stage stage = Stage.BOOTING;
    private int ticks;
    private Object sheep;

    /**
     * Creates the test.
     *
     * @param loader the class loader Minecraft's classes load from
     * @param activeMods the ids of the mods FML loaded, separated by spaces
     * @param exitFallback how to leave the game if Minecraft's own shutdown cannot be called
     */
    public SmokeRun(ClassLoader loader, Supplier<String> activeMods, Runnable exitFallback) {
        this.loader = loader;
        this.activeMods = activeMods;
        this.exitFallback = exitFallback;
    }

    /** Called at the end of every client tick. */
    public void clientTickEnd() throws ReflectiveOperationException {
        switch (stage) {
            case BOOTING:
                Object screen = field(minecraft(), "field_71462_r");
                if (screen != null && screen.getClass().getName().equals(MAIN_MENU)) {
                    stage = Stage.MENU;
                    ticks = 0;
                }
                break;
            case MENU:
                if (++ticks >= MENU_TICKS) {
                    log4shellProbe();
                    report("menu");
                    if (WORLD || BENCH_SECONDS > 0) {
                        stage = Stage.LOADING_WORLD;
                        ticks = 0;
                        launchWorld();
                    } else {
                        finish();
                    }
                }
                break;
            case LOADING_WORLD:
                if (field(minecraft(), "field_71439_g") != null) {
                    stage = Stage.IN_WORLD;
                    ticks = 0;
                    if (POST_SHADER != null) {
                        loadPostShader(POST_SHADER);
                    }
                }
                break;
            case IN_WORLD:
                if (BENCH_SECONDS > 0) {
                    if (++ticks == BENCH_SETTLE_TICKS) {
                        bench.start(minecraft());
                    }
                    if (bench.done()) {
                        bench.report(optifineVersion());
                        finish();
                    }
                } else if (HURT && ++ticks > 0 && hurtSheep(ticks)) {
                    report("world");
                    finish();
                } else if (!HURT && ++ticks >= WORLD_TICKS) {
                    report("world");
                    finish();
                }
                break;
            default:
                break;
        }
    }

    /** Called at the start of every rendered frame. */
    public void renderTickStart() throws ReflectiveOperationException {
        if (stage == Stage.IN_WORLD) {
            bench.frame(minecraft());
        }
    }

    /** Spawns the sheep once, keeps it hurt, and returns true when it is time to report. */
    private boolean hurtSheep(int tick) throws ReflectiveOperationException {
        Object mc = minecraft();
        Object world = field(mc, "field_71441_e");
        Object player = field(mc, "field_71439_g");
        if (sheep == null) {
            Class<?> worldClass = type("net.minecraft.world.World");
            Class<?> sheepClass = type("net.minecraft.entity.passive.EntitySheep");
            sheep = sheepClass.getConstructor(worldClass).newInstance(world);
            Class<?> entity = type("net.minecraft.entity.Entity");
            double yaw = Math.toRadians(entity.getField("field_70177_z").getFloat(player));
            double x = entity.getField("field_70165_t").getDouble(player) - Math.sin(yaw) * 3;
            double y = entity.getField("field_70163_u").getDouble(player);
            double z = entity.getField("field_70161_v").getDouble(player) + Math.cos(yaw) * 3;
            entity.getField("field_70125_A").setFloat(player, 20f);
            entity.getMethod("func_70107_b", double.class, double.class, double.class)
                    .invoke(sheep, x, y, z);
            world.getClass().getMethod("func_73027_a", int.class, entity).invoke(world, -4242, sheep);
        }
        Class<?> living = type("net.minecraft.entity.EntityLivingBase");
        living.getField("field_70737_aN").setInt(sheep, 10);
        return tick >= WORLD_TICKS;
    }

    private void loadPostShader(String name) throws ReflectiveOperationException {
        Class<?> location = type("net.minecraft.util.ResourceLocation");
        Object id = location.getConstructor(String.class).newInstance("shaders/post/" + name + ".json");
        Object mc = minecraft();
        Object renderer = field(mc, "field_71460_t");
        try {
            renderer.getClass().getMethod("func_175069_a", location).invoke(renderer, id);
        } catch (NoSuchMethodException minecraft17) {
            installShaderGroup(mc, renderer, id);
        }
        System.out.println("LAZARUS-SMOKE post shader " + name + " loaded");
    }

    /** Minecraft 1.7.10 has no loader for a named post shader, only a public field holding the active one. */
    private void installShaderGroup(Object mc, Object renderer, Object id) throws ReflectiveOperationException {
        Class<?> linker = type("net.minecraft.client.shader.ShaderLinkHelper");
        if (linker.getMethod("func_148074_b").invoke(null) == null) {
            linker.getMethod("func_148076_a").invoke(null);
        }
        Class<?> group = type("net.minecraft.client.shader.ShaderGroup");
        Object textures = mc.getClass().getMethod("func_110434_K").invoke(mc);
        Object resources = mc.getClass().getMethod("func_110442_L").invoke(mc);
        Object framebuffer = mc.getClass().getMethod("func_147110_a").invoke(mc);
        Object shader = group.getConstructors()[0].newInstance(textures, resources, framebuffer, id);
        int width = mc.getClass().getField("field_71443_c").getInt(mc);
        int height = mc.getClass().getField("field_71440_d").getInt(mc);
        group.getMethod("func_148026_a", int.class, int.class).invoke(shader, width, height);
        renderer.getClass().getField("field_147707_d").set(renderer, shader);
    }

    private void finish() {
        stage = Stage.DONE;
        if (SCREENSHOT) {
            screenshot();
        }
        if (!Boolean.getBoolean("lazarus.smoke.stay")) {
            // Quit the way the menu does: calling System.exit inside a tick deadlocks with the shutdown hook, which
            // waits on the client thread to disconnect from the integrated server.
            try {
                Object mc = minecraft();
                mc.getClass().getMethod("func_71400_g").invoke(mc);
            } catch (ReflectiveOperationException e) {
                exitFallback.run();
            }
        }
    }

    /**
     * Logs a Log4Shell payload that points at a local listener and reports whether Log4j connected to it, and whether
     * a harmless {@code sys} lookup was expanded in the message.
     */
    private static void log4shellProbe() {
        try (java.net.ServerSocket listener =
                new java.net.ServerSocket(0, 1, java.net.InetAddress.getLoopbackAddress())) {
            listener.setSoTimeout(3000);
            org.apache.logging.log4j.Logger log = org.apache.logging.log4j.LogManager.getLogger("LazarusProbe");
            log.info("LAZARUS-PROBE sys=${sys:java.vendor} jndi=${jndi:ldap://127.0.0.1:" + listener.getLocalPort()
                    + "/x}");
            boolean connected;
            try (java.net.Socket ignored = listener.accept()) {
                connected = true;
            } catch (java.net.SocketTimeoutException e) {
                connected = false;
            }
            System.out.println("LAZARUS-LOG4SHELL jndiConnected=" + connected);
        } catch (java.io.IOException e) {
            System.out.println("LAZARUS-LOG4SHELL probe failed: " + e);
        }
    }

    private void report(String where) {
        System.out.println("LAZARUS-SMOKE OK at=" + where + " java=" + System.getProperty("java.version") + " optifine="
                + optifineVersion() + " mods=[" + activeMods.get().trim() + "]");
    }

    /**
     * Creates and enters a default world named {@code lazarus-smoke} with a fixed seed. The harness deletes it before
     * every run, so each run starts from the same fresh world and no worlds pile up.
     */
    private void launchWorld() throws ReflectiveOperationException {
        Class<?> gameType = type("net.minecraft.world.WorldSettings$GameType");
        Object survival = gameType.getField("SURVIVAL").get(null);
        Class<?> worldType = type("net.minecraft.world.WorldType");
        Object defaultType = worldType.getField("field_77137_b").get(null);
        Class<?> settingsClass = type("net.minecraft.world.WorldSettings");
        Object settings = settingsClass
                .getConstructor(long.class, gameType, boolean.class, boolean.class, worldType)
                .newInstance(1891L, survival, true, false, defaultType);
        String folder = "lazarus-smoke";
        Object mc = minecraft();
        mc.getClass()
                .getMethod("func_71371_a", String.class, String.class, settingsClass)
                .invoke(mc, folder, "lazarus-smoke", settings);
    }

    /** Saves a screenshot to {@code screenshots/} through Minecraft's own helper. */
    private void screenshot() {
        try {
            Object mc = minecraft();
            Class<?> type = mc.getClass();
            File dir = (File) type.getField("field_71412_D").get(mc);
            int width = type.getField("field_71443_c").getInt(mc);
            int height = type.getField("field_71440_d").getInt(mc);
            Object framebuffer = type.getMethod("func_147110_a").invoke(mc);
            Class<?> helper = type("net.minecraft.util.ScreenShotHelper");
            for (Method m : helper.getMethods()) {
                if (m.getName().equals("func_148260_a") && m.getParameterTypes().length == 4) {
                    System.out.println("LAZARUS-SMOKE screenshot " + m.invoke(null, dir, width, height, framebuffer));
                }
            }
        } catch (ReflectiveOperationException | LinkageError e) {
            System.out.println("LAZARUS-SMOKE screenshot failed: " + e);
        }
    }

    private Object minecraft() throws ReflectiveOperationException {
        return type("net.minecraft.client.Minecraft").getMethod("func_71410_x").invoke(null);
    }

    private Class<?> type(String name) throws ClassNotFoundException {
        return Class.forName(name, true, loader);
    }

    private static Object field(Object owner, String name) throws ReflectiveOperationException {
        return owner.getClass().getField(name).get(owner);
    }

    private String optifineVersion() {
        try {
            Class<?> config = Class.forName("Config", false, loader);
            return String.valueOf(config.getMethod("getVersion").invoke(null));
        } catch (ReflectiveOperationException | LinkageError e) {
            return "absent";
        }
    }
}
