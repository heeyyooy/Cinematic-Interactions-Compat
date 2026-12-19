package ru.heeyyooy.cinematiccompat.mixin;

import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.cinematiccompat.client.EmiPersistentDataCompatHooks;

/**
 * Prevent EMI's item serializer from throwing when persistent data references an item
 * that has been removed from the current modpack.
 */
@Pseudo
@Mixin(targets = "dev.emi.emi.stack.serializer.ItemEmiStackSerializer", remap = false)
public abstract class EmiItemStackSerializerMixin {
    @Inject(
            method = "create(Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/core/component/DataComponentPatch;J)Ldev/emi/emi/api/stack/EmiStack;",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private void cinematiccompat$skipMissingRegistryItems(
            ResourceLocation id,
            DataComponentPatch componentPatch,
            long amount,
            CallbackInfoReturnable cir) {
        if (!EmiPersistentDataCompatHooks.isRegisteredItem(id)) {
            cir.setReturnValue(EmiPersistentDataCompatHooks.emptyEmiStack());
        }
    }
}
