package ru.heeyyooy.cinematiccompat.client;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import ru.heeyyooy.cinematiccompat.CinematicCompat;

/**
 * Removes references to items from uninstalled mods before the first world is opened.
 *
 * EMI restores its persistent favorites during its first resource reload, which can happen
 * after the client has already entered a world. Running the cleanup during client setup
 * ensures the saved file is valid before that reload begins.
 */
@EventBusSubscriber(
        modid = CinematicCompat.MOD_ID,
        value = Dist.CLIENT,
        bus = EventBusSubscriber.Bus.MOD
)
public final class CinematicCompatClientSetup {
    private CinematicCompatClientSetup() {
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        if (!ModList.get().isLoaded("emi")) {
            return;
        }

        EmiPersistentDataCompatHooks.sanitizePersistentData("client setup");
    }
}
