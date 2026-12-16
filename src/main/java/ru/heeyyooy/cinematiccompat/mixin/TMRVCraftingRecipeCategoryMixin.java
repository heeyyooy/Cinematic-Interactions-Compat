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
 * Restores the vanilla crafting-table category when Cinematic Interactions queries JEI through TMRV/EMI.
 * This only targets its recipe-viewer adapter and does not change normal JEI behavior.
 */
@Pseudo
@Mixin(targets = "dev.dyslexic.cinematic.client.compat.jei.JeiRecipeViewer", remap = false)
public abstract class TMRVCraftingRecipeCategoryMixin {
    @Inject(
            method = "stationCategories(Lnet/minecraft/world/item/ItemStack;)Ljava/util/List;",
            at = @At("RETURN"),
            cancellable = true,
            remap = false
    )
    private void cinematiccompat$includeCraftingCategoryForTMRV(
            ItemStack station, CallbackInfoReturnable<List<?>> cir) {
        List<?> current = cir.getReturnValue();
        List<?> expanded = TMRVCraftingCompatHooks.includeCraftingCategory(this, station, current);
        if (expanded != current) {
            cir.setReturnValue(expanded);
        }
    }
}
