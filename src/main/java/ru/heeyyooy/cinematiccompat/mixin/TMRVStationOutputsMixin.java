package ru.heeyyooy.cinematiccompat.mixin;

import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.cinematiccompat.client.TMRVCraftingCompatHooks;

import java.util.List;

/** Uses a catalyst-focused lookup for the field guide's initial output list when TMRV/EMI is installed. */
@Pseudo
@Mixin(targets = "dev.dyslexic.cinematic.client.compat.jei.JeiRecipeViewer", remap = false)
public abstract class TMRVStationOutputsMixin {
    @Inject(
            method = "stationOutputs(Lnet/minecraft/world/item/ItemStack;)Ljava/util/List;",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private void cinematiccompat$queryStationOutputsWithFocus(
            ItemStack station, CallbackInfoReturnable<List<ItemStack>> cir) {
        List<ItemStack> outputs = TMRVCraftingCompatHooks.stationOutputs(this, station);
        if (outputs != null) {
            cir.setReturnValue(outputs);
        }
    }
}
