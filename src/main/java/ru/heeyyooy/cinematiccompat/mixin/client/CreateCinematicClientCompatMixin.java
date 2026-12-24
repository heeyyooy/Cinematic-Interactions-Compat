package ru.heeyyooy.cinematiccompat.mixin.client;

import java.lang.reflect.InvocationTargetException;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Keeps Create Cinematic Interactions from registering client scenes for the
 * hand crank and valve handles when CineCreate already owns those blocks.
 *
 * The matching common-side station registrations are skipped by
 * CreateCinematicStationCompatMixin. Its client scene registrations must be
 * skipped as well, otherwise AddonScenes rejects the missing station.
 */
@Pseudo
@Mixin(targets = "dev.createcinematic.client.CreateCinematicClient", remap = false)
public abstract class CreateCinematicClientCompatMixin {
    @Redirect(
            method = "registerScenes",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/dyslexic/cinematic/api/client/AddonScenes;register(Lnet/minecraft/resources/ResourceLocation;Ldev/dyslexic/cinematic/api/client/AddonScenes$Factory;)V"
            ),
            remap = false,
            require = 0
    )
    private static void cinematiccompat$skipCineCreateOwnedScenes(ResourceLocation id, @Coerce Object factory) {
        if (ModList.get().isLoaded("cinecreate") && cinematiccompat$isHandledByCineCreate(id)) {
            return;
        }

        try {
            ClassLoader loader = CreateCinematicClientCompatMixin.class.getClassLoader();
            Class<?> scenes = Class.forName("dev.dyslexic.cinematic.api.client.AddonScenes", false, loader);
            Class<?> factoryType = Class.forName("dev.dyslexic.cinematic.api.client.AddonScenes$Factory", false, loader);
            scenes.getMethod("register", ResourceLocation.class, factoryType).invoke(null, id, factory);
        } catch (ReflectiveOperationException exception) {
            Throwable cause = exception instanceof InvocationTargetException invocation
                    ? invocation.getCause()
                    : exception;
            throw new IllegalStateException("Could not register Create Cinematic Interactions client scene " + id, cause);
        }
    }

    private static boolean cinematiccompat$isHandledByCineCreate(ResourceLocation id) {
        if (!"createcinematic".equals(id.getNamespace())) {
            return false;
        }

        String path = id.getPath();
        return path.equals("hand_crank")
                || path.equals("copper_valve_handle")
                || path.endsWith("_valve_handle");
    }
}
