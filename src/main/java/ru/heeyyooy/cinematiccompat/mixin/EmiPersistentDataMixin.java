package ru.heeyyooy.cinematiccompat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.cinematiccompat.client.EmiPersistentDataCompatHooks;

/**
 * Clean removed item ids before EMI restores favorites and sidebar history from emi.json.
 */
@Pseudo
@Mixin(targets = "dev.emi.emi.runtime.EmiPersistentData", remap = false)
public abstract class EmiPersistentDataMixin {
    @Inject(method = "load()V", at = @At("HEAD"), remap = false)
    private static void cinematiccompat$sanitizeRemovedItems(CallbackInfo ci) {
        EmiPersistentDataCompatHooks.sanitizePersistentData();
    }
}
