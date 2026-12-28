package ru.heeyyooy.cinematiccompat.mixin;

import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.cinematiccompat.client.CinematicCompatClientHooks;

/**
 * Hides Jade's complete tooltip render pass for the entire cinematic scene,
 * including its intro and outro. Clearing the retained tooltip prevents Jade
 * from leaving a stale, lingering panel on screen after rendering is resumed.
 */
@Pseudo
@Mixin(targets = "snownee.jade.overlay.OverlayRenderer", remap = false)
public abstract class JadeOverlayMixin {
    @Inject(method = "renderOverlay478757", at = @At("HEAD"), cancellable = true, remap = false)
    private static void cinematiccompat$hideJadeOverlayDuringScene(
            GuiGraphics graphics,
            float partialTick,
            CallbackInfo ci
    ) {
        if (CinematicCompatClientHooks.isSceneActive()) {
            CinematicCompatClientHooks.clearJadeOverlayState();
            ci.cancel();
        }
    }
}
