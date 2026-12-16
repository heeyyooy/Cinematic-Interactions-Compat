package ru.heeyyooy.cinematiccompat.mixin;

import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.heeyyooy.cinematiccompat.client.TMRVCraftingCompatHooks;

import java.util.List;

/** Uses native EMI recipes for the selected item rather than TMRV's JEI-only recipe conversion. */
@Pseudo
@Mixin(targets = "dev.dyslexic.cinematic.client.compat.jei.JeiRecipeViewer", remap = false)
public abstract class TMRVStationRecipesMixin {
    @Inject(
            method = "stationRecipes(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Ljava/util/List;",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private void cinematiccompat$useNativeEmiRecipes(
            ItemStack station, ItemStack output, CallbackInfoReturnable<List<?>> cir) {
        List<?> cards = TMRVCraftingCompatHooks.stationRecipeCards(this, station, output);
        if (cards != null) {
            cir.setReturnValue(cards);
        }
    }
}
