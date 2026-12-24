package ru.heeyyooy.cinematiccompat.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.cinematiccompat.client.SceneMovementState;

/**
 * Prevents Accessible Step from restoring its configured step-height attribute
 * while Cinematic Interactions is moving the player into, through, or out of a scene.
 *
 * Accessible Step is optional, so this mixin is applied only when its handler exists.
 */
@Pseudo
@Mixin(targets = "co.secretonline.accessiblestep.event.StepHeightHandler", remap = false)
public abstract class AccessibleStepSceneMixin {
    @Inject(method = "onEndTick", at = @At("HEAD"), cancellable = true, remap = false)
    private void cinematiccompat$disableAccessibleStepDuringScene(Minecraft client, CallbackInfo ci) {
        if (!SceneMovementState.isSceneActive()) {
            return;
        }

        LocalPlayer player = client.player;
        if (player != null) {
            AttributeInstance stepHeight = player.getAttribute(Attributes.STEP_HEIGHT);
            if (stepHeight != null) {
                stepHeight.setBaseValue(0.6D);
            }
        }

        // Accessible Step writes its configured attribute on every client tick.
        // Skip that write until the cinematic scene has completely finished.
        ci.cancel();
    }
}
