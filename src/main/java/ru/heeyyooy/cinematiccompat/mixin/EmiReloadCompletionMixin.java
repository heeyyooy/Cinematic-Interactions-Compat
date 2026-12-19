package ru.heeyyooy.cinematiccompat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.cinematiccompat.client.TMRVCraftingCompatHooks;

/**
 * Signals completed EMI recipe-manager rebuilds to the Cinematic Interactions field guide.
 */
@Pseudo
@Mixin(targets = "dev.emi.emi.runtime.EmiReloadManager$ReloadWorker", remap = false)
public abstract class EmiReloadCompletionMixin {
    @Inject(method = "run()V", at = @At("RETURN"), remap = false)
    private void cinematiccompat$notifyFieldGuide(CallbackInfo ci) {
        TMRVCraftingCompatHooks.onEmiReloadWorkerFinished();
    }
}
