package ru.heeyyooy.cinematiccompat.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Prevents Minecraft's independent auto-jump mechanic from climbing onto a workstation
 * while Cinematic Interactions is walking the player into or out of a scene.
 *
 * The original option value is kept for the entire scene and restored on every normal
 * scene finish path, including aborts and transitions between workstations.
 */
@Pseudo
@Mixin(targets = "dev.dyslexic.cinematic.client.Scene", remap = false)
public abstract class SceneAutoJumpMixin {
    @Unique
    private static boolean cinematiccompat$autoJumpCaptured;

    @Unique
    private static boolean cinematiccompat$autoJumpWasEnabled;

    @Inject(method = "startIntro", at = @At("HEAD"), remap = false)
    private static void cinematiccompat$disableAutoJumpForScene(CallbackInfo ci) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.options == null) {
            return;
        }

        if (!cinematiccompat$autoJumpCaptured) {
            cinematiccompat$autoJumpWasEnabled = minecraft.options.autoJump().get();
            cinematiccompat$autoJumpCaptured = true;
        }

        minecraft.options.autoJump().set(false);
    }

    @Inject(method = "finish", at = @At("HEAD"), remap = false)
    private static void cinematiccompat$restoreAutoJumpAfterScene(CallbackInfo ci) {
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
