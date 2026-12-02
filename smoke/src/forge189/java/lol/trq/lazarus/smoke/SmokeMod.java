/* SPDX-License-Identifier: LGPL-3.0-or-later */
package lol.trq.lazarus.smoke;

import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/** The smoke test's entry on Forge 1.8.9, whose FML lives in {@code net.minecraftforge.fml}. See {@link SmokeRun}. */
@Mod(modid = "lazarus_smoke", name = "Lazarus Smoke", version = "1", acceptableRemoteVersions = "*")
public class SmokeMod {
    private final SmokeRun run = new SmokeRun(
            SmokeMod.class.getClassLoader(),
            SmokeMod::activeMods,
            () -> FMLCommonHandler.instance().exitJava(0, false));

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance().bus().register(this);
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) throws ReflectiveOperationException {
        if (event.phase == TickEvent.Phase.END) {
            run.clientTickEnd();
        }
    }

    @SubscribeEvent
    public void onRender(TickEvent.RenderTickEvent event) throws ReflectiveOperationException {
        if (event.phase == TickEvent.Phase.START) {
            run.renderTickStart();
        }
    }

    private static String activeMods() {
        StringBuilder mods = new StringBuilder();
        Loader.instance()
                .getActiveModList()
                .forEach(mod -> mods.append(mod.getModId()).append(' '));
        return mods.toString();
    }
}
