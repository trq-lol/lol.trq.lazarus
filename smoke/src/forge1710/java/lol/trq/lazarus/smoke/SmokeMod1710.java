/* SPDX-License-Identifier: LGPL-3.0-or-later */
package lol.trq.lazarus.smoke;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.ModContainer;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** The smoke test's entry on Forge 1.7.10, whose FML lives in {@code cpw.mods.fml}. See {@link SmokeRun}. */
@Mod(modid = "lazarus_smoke", name = "Lazarus Smoke", version = "1", acceptableRemoteVersions = "*")
public class SmokeMod1710 {
    private final SmokeRun run = new SmokeRun(
            SmokeMod1710.class.getClassLoader(),
            SmokeMod1710::activeMods,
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
        for (ModContainer mod : Loader.instance().getActiveModList()) {
            mods.append(mod.getModId()).append(' ');
        }
        return mods.toString();
    }
}
