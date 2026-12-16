package ru.heeyyooy.cinematiccompat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.cinematiccompat.client.CinematicInputCompatHooks;

/**
 * Spatial GUI normally releases the OS mouse while any screen is open.
 * Do not do that while Cinematic Interactions' ALT orbit has captured it.
 */
@Pseudo
@Mixin(targets = "org.tastytrash.spatialGUI.util.MouseHandlerUtil", remap = false)
public abstract class SpatialGuiMouseCompatMixin {
    @Inject(method = "syncCursorGrab()V", at = @At("HEAD"), cancellable = true, remap = false)
    private static void cinematiccompat$preserveFreeLookMouseCapture(CallbackInfo ci) {
        if (CinematicInputCompatHooks.isFreeLookMouseGrabbed()) {
            ci.cancel();
        }
    }
}
