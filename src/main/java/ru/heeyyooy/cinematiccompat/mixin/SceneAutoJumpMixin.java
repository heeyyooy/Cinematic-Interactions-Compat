package ru.heeyyooy.cinematiccompat.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.cinematiccompat.client.SceneMovementState;

/**
 * Prevents movement assistance from climbing onto a workstation while Cinematic
 * Interactions is walking the player into or out of a scene.
 *
 * The original Auto-Jump option is kept for the entire scene and restored on
 * every normal finish path, including aborts and transitions between workstations.
 */
@Pseudo
@Mixin(targets = "dev.dyslexic.cinematic.client.Scene", remap = false)
public abstract class SceneAutoJumpMixin {
    @Unique
    private static boolean cinematiccompat$autoJumpCaptured;

    @Unique
    private static boolean cinematiccompat$autoJumpWasEnabled;

    @Inject(method = "startIntro", at = @At("HEAD"), remap = false)
    private static void cinematiccompat$disableMovementAssistanceForScene(CallbackInfo ci) {
        SceneMovementState.setSceneActive(true);

        Minecraft minecraft = Minecraft.getInstance();
        cinematiccompat$disableAccessibleStep(minecraft);

        if (minecraft.options == null) {
            return;
        }

        if (!cinematiccompat$autoJumpCaptured) {
            cinematiccompat$autoJumpWasEnabled = minecraft.options.autoJump().get();
            cinematiccompat$autoJumpCaptured = true;
        }

        minecraft.options.autoJump().set(false);
    }

    @Unique
    private static void cinematiccompat$disableAccessibleStep(Minecraft minecraft) {
        if (minecraft.player == null || !cinematiccompat$isAccessibleStepLoaded()) {
            return;
        }

        AttributeInstance stepHeight = minecraft.player.getAttribute(Attributes.STEP_HEIGHT);
        if (stepHeight != null) {
            // Accessible Step uses this attribute to raise the player over full blocks.
            // Reset it immediately, before the next client tick can process movement.
            stepHeight.setBaseValue(0.6D);
        }
    }

    @Unique
    private static boolean cinematiccompat$isAccessibleStepLoaded() {
        try {
            Class.forName(
                    "co.secretonline.accessiblestep.event.StepHeightHandler",
                    false,
                    SceneAutoJumpMixin.class.getClassLoader()
            );
            return true;
        } catch (ClassNotFoundException | RuntimeException | LinkageError ignored) {
            return false;
        }
    }

    @Inject(method = "finish", at = @At("HEAD"), remap = false)
    private static void cinematiccompat$restoreMovementAssistanceAfterScene(CallbackInfo ci) {
        SceneMovementState.setSceneActive(false);

        if (!cinematiccompat$autoJumpCaptured) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.options != null) {
            minecraft.options.autoJump().set(cinematiccompat$autoJumpWasEnabled);
        }

        cinematiccompat$autoJumpCaptured = false;
    }
}
