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
 * Adds native EMI workstation outputs to the field guide without replacing
 * recipes already discovered by Cinematic Interactions through TMRV/JEI.
 */
@Pseudo
@Mixin(targets = "dev.dyslexic.cinematic.client.compat.jei.JeiRecipeViewer", remap = false)
public abstract class TMRVStationOutputsMixin {
    @Inject(
            method = "stationOutputs(Lnet/minecraft/world/item/ItemStack;)Ljava/util/List;",
            at = @At("RETURN"),
            cancellable = true,
            remap = false
    )
    private void cinematiccompat$mergeStationOutputs(
            ItemStack station, CallbackInfoReturnable<List<ItemStack>> cir) {
        List<ItemStack> emiOutputs = TMRVCraftingCompatHooks.stationOutputs(this, station);
        List<ItemStack> merged = TMRVCraftingCompatHooks.mergeStationOutputs(cir.getReturnValue(), emiOutputs);
        if (merged != cir.getReturnValue()) {
            cir.setReturnValue(merged);
        }
    }
}
