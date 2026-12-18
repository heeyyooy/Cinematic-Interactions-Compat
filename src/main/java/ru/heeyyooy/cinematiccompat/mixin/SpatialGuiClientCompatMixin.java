package ru.heeyyooy.cinematiccompat.mixin;

import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.cinematiccompat.client.CinematicInputCompatHooks;
import ru.heeyyooy.cinematiccompat.client.TMRVCraftingCompatHooks;

/**
 * Keep Spatial GUI from taking over Cinematic Interactions' scene overlay or
 * the ordinary EMI recipe viewer screens opened from that scene.
 */
@Pseudo
@Mixin(targets = "org.tastytrash.spatialGUI.client.SpatialGUIClient", remap = false)
public abstract class SpatialGuiClientCompatMixin {
    @Inject(
            method = "shouldHookScreen(Lnet/minecraft/client/gui/screens/Screen;)Z",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private static void cinematiccompat$excludeSceneAndEmiScreens(
            Screen screen, CallbackInfoReturnable<Boolean> cir) {
        if (CinematicInputCompatHooks.isCinematicSceneScreen(screen)
                || TMRVCraftingCompatHooks.isEmiScreenOpening()) {
            cir.setReturnValue(false);
        }
    }
}
