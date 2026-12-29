package ru.heeyyooy.cinematiccompat.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import ru.heeyyooy.cinematiccompat.campfire.CampfireCookedFoodCompat;

/**
 * Keeps vanilla campfire cooking results in their original slots during an
 * active Cinematic Interactions campfire scene.
 */
@Mixin(CampfireBlockEntity.class)
public abstract class CampfireBlockEntityCookedFoodMixin {

    @Redirect(
            method = "cookTick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/Containers;dropItemStack(Lnet/minecraft/world/level/Level;DDDLnet/minecraft/world/item/ItemStack;)V"
            ),
            require = 1
    )
    private static void cinematiccompat$captureCookedFoodInsteadOfDropping(
            Level dropLevel,
            double x,
            double y,
            double z,
            ItemStack cookedStack,
            Level cookingLevel,
            BlockPos pos,
            BlockState state,
            CampfireBlockEntity campfire
    ) {
        if (!CampfireCookedFoodCompat.capture(
                cookingLevel,
                pos,
                campfire,
                cinematiccompat$findCompletedSlot(campfire, cookedStack),
                cookedStack
        )) {
            Containers.dropItemStack(dropLevel, x, y, z, cookedStack);
        }
    }

    @Redirect(
            method = "cookTick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/core/NonNullList;set(ILjava/lang/Object;)Ljava/lang/Object;"
            ),
            require = 1
    )
    private static Object cinematiccompat$keepCookedFoodInCampfireSlot(
            NonNullList<ItemStack> items,
            int slot,
            Object replacement,
            Level level,
            BlockPos pos,
            BlockState state,
            CampfireBlockEntity campfire
    ) {
        return CampfireCookedFoodCompat.keepCookedResult(items, slot, replacement, campfire);
    }

    /**
     * Vanilla's drop call does not receive the slot index. Find the slot whose
     * current cooking recipe produces this exact stack and is already complete.
     */
    private static int cinematiccompat$findCompletedSlot(
            CampfireBlockEntity campfire,
            ItemStack cookedStack
    ) {
        CampfireBlockEntityAccessor access = (CampfireBlockEntityAccessor) campfire;
        int[] progress = access.cinematiccompat$getCookingProgress();
        int[] time = access.cinematiccompat$getCookingTime();
        NonNullList<ItemStack> items = campfire.getItems();

        for (int i = 0; i < items.size(); i++) {
            if (i < progress.length && i < time.length
                    && time[i] > 0 && progress[i] >= time[i]
                    && !items.get(i).isEmpty()) {
                // In vanilla cookTick the item in this slot is the input, while
                // the supplied stack is the recipe output. Several completed
                // slots can share an output; the first matching completed slot
                // is captured and the immediate clear operation uses that slot.
                return i;
            }
        }
        return -1;
    }
}
