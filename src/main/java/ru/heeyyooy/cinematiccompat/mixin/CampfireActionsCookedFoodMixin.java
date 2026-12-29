package ru.heeyyooy.cinematiccompat.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Redirect;
import ru.heeyyooy.cinematiccompat.campfire.CampfireCookedFoodCompat;

/**
 * Applies the same keep-on-fire behavior to Cinematic Interactions' stalled-slot
 * cooking fallback. This path is used when vanilla campfire progress stops advancing
 * while a player is using the CAMPFIRE station.
 */
@Pseudo
@Mixin(targets = "dev.dyslexic.cinematic.campfire.CampfireActions", remap = false)
public abstract class CampfireActionsCookedFoodMixin {

    @Redirect(
            method = "advanceStalledSlot",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/Containers;dropItemStack(Lnet/minecraft/world/level/Level;DDDLnet/minecraft/world/item/ItemStack;)V",
                    remap = false
            ),
            remap = false,
            require = 1
    )
    private static void cinematiccompat$captureFallbackCookedFood(
            net.minecraft.world.level.Level dropLevel,
            double x,
            double y,
            double z,
            ItemStack cookedStack,
            ServerLevel cookingLevel,
            BlockPos pos,
            BlockState state,
            CampfireBlockEntity campfire,
            @Coerce Object cookingWatch,
            int slot
    ) {
        if (!CampfireCookedFoodCompat.capture(cookingLevel, pos, campfire, slot, cookedStack)) {
            Containers.dropItemStack(dropLevel, x, y, z, cookedStack);
        }
    }

    @Redirect(
            method = "advanceStalledSlot",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/core/NonNullList;set(ILjava/lang/Object;)Ljava/lang/Object;",
                    remap = false
            ),
            remap = false,
            require = 1
    )
    private static Object cinematiccompat$keepFallbackCookedFoodInSlot(
            NonNullList<ItemStack> items,
            int slot,
            Object replacement,
            ServerLevel level,
            BlockPos pos,
            BlockState state,
            CampfireBlockEntity campfire,
            @Coerce Object cookingWatch,
            int cookingSlot
    ) {
        return CampfireCookedFoodCompat.keepCookedResult(items, slot, replacement, campfire);
    }
}
