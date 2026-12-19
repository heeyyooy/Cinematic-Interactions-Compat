package ru.heeyyooy.cinematiccompat.mixin;

import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.cinematiccompat.client.TMRVCraftingCompatHooks;

/**
 * Refreshes the field guide after EMI has finished rebuilding its recipe manager.
 *
 * Cinematic Interactions refreshes station outputs only when the active station changes.
 * If the guide asks EMI while its reload worker has temporarily installed an empty manager,
 * the empty result otherwise remains cached for the rest of that station scene.
 */
@Pseudo
@Mixin(targets = "dev.dyslexic.cinematic.client.FieldGuide", remap = false)
public abstract class CinematicFieldGuideEmiRefreshMixin {
    @Shadow(remap = false)
    private ItemStack selected;

    @Shadow(remap = false)
    private void refresh() {
        throw new AssertionError();
    }

    @Shadow(remap = false)
    private void select(ItemStack stack) {
        throw new AssertionError();
    }

    @Unique
    private long cinematiccompat$lastEmiReloadRevision;

    @Inject(method = "tick()V", at = @At("TAIL"), remap = false)
    private void cinematiccompat$refreshAfterEmiReload(CallbackInfo ci) {
        long revision = TMRVCraftingCompatHooks.emiReloadRevision();
        if (revision <= cinematiccompat$lastEmiReloadRevision) {
            return;
        }

        cinematiccompat$lastEmiReloadRevision = revision;
        ItemStack previousSelection = selected;
        refresh();

        // Rebuild the right-page recipes for the selected output as well as the left-page list.
        if (previousSelection != null && !previousSelection.isEmpty()) {
            select(previousSelection);
        }
    }
}
