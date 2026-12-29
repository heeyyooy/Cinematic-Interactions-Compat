package ru.heeyyooy.cinematiccompat.client;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.common.NeoForge;
import ru.heeyyooy.cinematiccompat.CinematicCompat;
import ru.heeyyooy.cinematiccompat.blockentity.GoetyDarkAnvilBlockEntities;

@EventBusSubscriber(
        modid = CinematicCompat.MOD_ID,
        bus = EventBusSubscriber.Bus.MOD,
        value = Dist.CLIENT
)
public final class CinematicCompatClientModEvents {
    private CinematicCompatClientModEvents() {
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            CampfireEmfAnimationCompat.register();
            NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post tick) ->
                    InteracticAutoPickupCampfireCompat.tick(
                            CinematicCompatClientHooks.isCampfireSceneActive()
                    )
            );
        });
    }

    @SubscribeEvent
    public static void registerBlockEntityRenderers(EntityRenderersEvent.RegisterRenderers event) {
        if (!ModList.get().isLoaded("goety")) {
            return;
        }

        event.registerBlockEntityRenderer(
                GoetyDarkAnvilBlockEntities.DARK_ANVIL.get(),
                GoetyDarkAnvilRenderer::new
        );
    }
}
