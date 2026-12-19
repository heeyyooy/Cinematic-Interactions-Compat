package ru.heeyyooy.cinematiccompat.mixin.client;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.cinematiccompat.client.CampfireEmfAnimationCompat;

/**
 * Keeps the outer head/hat layer of player skins aligned with the base head during the campfire pose.
 *
 * Cinematic Interactions adjusts the humanoid pose in HumanoidModel.setupAnim. Copying the final
 * head transform here, at the end of PlayerModel.setupAnim, makes the skin's outer head layer
 * follow the exact final player-head transform without changing any other skin layers.
 */
@Mixin(PlayerModel.class)
public abstract class CampfirePlayerHeadLayerMixin {
    @Inject(
            method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V",
            at = @At("TAIL")
    )
    private void cinematiccompat$syncOuterHeadLayer(
            LivingEntity entity,
            float limbSwing,
            float limbSwingAmount,
            float ageInTicks,
            float netHeadYaw,
            float headPitch,
            CallbackInfo ci
    ) {
        if (!(entity instanceof Player player) || !CampfireEmfAnimationCompat.isPlayerAtCampfire(player)) {
            return;
        }

        PlayerModel<?> model = (PlayerModel<?>) (Object) this;
        model.hat.copyFrom(model.head);
    }
}
