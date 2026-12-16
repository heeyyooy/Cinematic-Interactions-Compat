package ru.heeyyooy.cinematiccompat.mixin;

import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.cinematiccompat.client.TMRVCraftingCompatHooks;

/** Opens native EMI recipe/uses pages from the field guide's action buttons. */
@Pseudo
@Mixin(targets = "dev.dyslexic.cinematic.client.compat.jei.JeiRecipeViewer", remap = false)
public abstract class TMRVRecipeViewerNavigationMixin {
    @Inject(method = "showHowToGet(Lnet/minecraft/world/item/ItemStack;)V", at = @At("HEAD"), cancellable = true, remap = false)
    private void cinematiccompat$showEmiRecipes(ItemStack stack, CallbackInfo ci) {
        if (TMRVCraftingCompatHooks.showEmiPage(this, stack, false)) {
            ci.cancel();
        }
    }

    @Inject(method = "showUses(Lnet/minecraft/world/item/ItemStack;)V", at = @At("HEAD"), cancellable = true, remap = false)
    private void cinematiccompat$showEmiUses(ItemStack stack, CallbackInfo ci) {
        if (TMRVCraftingCompatHooks.showEmiPage(this, stack, true)) {
            ci.cancel();
        }
    }
}
