package ru.heeyyooy.cinematiccompat.mixin;

import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.cinematiccompat.client.TMRVCraftingCompatHooks;

import java.util.List;

/**
 * Adds native EMI recipe cards to the original TMRV/JEI result instead of
 * replacing categories that the standard viewer can already resolve.
 */
@Pseudo
@Mixin(targets = "dev.dyslexic.cinematic.client.compat.jei.JeiRecipeViewer", remap = false)
public abstract class TMRVStationRecipesMixin {
    @Inject(
            method = "stationRecipes(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Ljava/util/List;",
            at = @At("RETURN"),
            cancellable = true,
            remap = false
    )
    private void cinematiccompat$mergeNativeEmiRecipes(
            ItemStack station, ItemStack output, CallbackInfoReturnable<List<?>> cir) {
        List<?> emiCards = TMRVCraftingCompatHooks.stationRecipeCards(this, station, output);
        List<?> merged = TMRVCraftingCompatHooks.mergeStationRecipeCards(cir.getReturnValue(), emiCards);
        if (merged != cir.getReturnValue()) {
            cir.setReturnValue(merged);
        }
    }
}
