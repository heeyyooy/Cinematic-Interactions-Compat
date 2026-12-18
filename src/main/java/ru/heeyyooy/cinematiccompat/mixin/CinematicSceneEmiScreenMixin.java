package ru.heeyyooy.cinematiccompat.mixin;

import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.cinematiccompat.client.TMRVCraftingCompatHooks;

/**
 * Cinematic Interactions cancels InventoryScreen while a scene is active.
 * EMI needs that temporary screen as the parent for its recipe viewer when opened from SceneScreen.
 * Only uncancel the screen during our synchronous EMI API call.
 */
@Pseudo
@Mixin(targets = "dev.dyslexic.cinematic.client.CinematicClient$Events", remap = false)
public abstract class CinematicSceneEmiScreenMixin {
    @Inject(method = "onScreenOpening", at = @At("TAIL"), remap = false)
    private static void cinematiccompat$allowEmiTemporaryInventoryScreen(
            ScreenEvent.Opening event, CallbackInfo ci) {
        if (TMRVCraftingCompatHooks.isEmiScreenOpening()
                && event.getNewScreen() instanceof InventoryScreen) {
            event.setCanceled(false);
        }
    }
}
