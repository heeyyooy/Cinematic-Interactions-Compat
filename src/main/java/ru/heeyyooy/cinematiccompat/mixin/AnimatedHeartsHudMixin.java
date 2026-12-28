package ru.heeyyooy.cinematiccompat.mixin;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.heeyyooy.cinematiccompat.client.CinematicCompatClientHooks;

/**
 * Prevents Animated Hearts from replacing the vanilla health layer during a
 * Cinematic Interactions scene. The original layer is cancelled as well, so
 * neither vanilla hearts nor Animated Hearts remain visible over the scene.
 */
@Pseudo
@Mixin(targets = "com.animatedhearts.client.hud.HeartHud", remap = false)
public abstract class AnimatedHeartsHudMixin {
    @Inject(method = "onRender", at = @At("HEAD"), cancellable = true, remap = false)
    private static void cinematiccompat$hideAnimatedHeartsDuringScene(
            RenderGuiLayerEvent.Pre event,
            CallbackInfo ci
    ) {
        if (!CinematicCompatClientHooks.isSceneActive()) {
            return;
        }

        ResourceLocation layer = event.getName();
        boolean playerHealthLayer = VanillaGuiLayers.PLAYER_HEALTH.equals(layer);
        boolean appleSkinHealthLayer = "appleskin".equals(layer.getNamespace())
                && "health_restored".equals(layer.getPath());

        if (playerHealthLayer || appleSkinHealthLayer) {
            event.setCanceled(true);
            ci.cancel();
        }
    }
}
