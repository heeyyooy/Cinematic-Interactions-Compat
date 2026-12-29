package ru.heeyyooy.cinematiccompat.mixin;

import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Access to the vanilla campfire's private cook timers for held cooked results. */
@Mixin(CampfireBlockEntity.class)
public interface CampfireBlockEntityAccessor {
    @Accessor("cookingProgress")
    int[] cinematiccompat$getCookingProgress();

    @Accessor("cookingTime")
    int[] cinematiccompat$getCookingTime();
}
