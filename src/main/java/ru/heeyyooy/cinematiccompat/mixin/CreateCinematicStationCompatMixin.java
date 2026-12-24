package ru.heeyyooy.cinematiccompat.mixin;

import java.lang.reflect.InvocationTargetException;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Lets CineCreate and Create Cinematic Interactions coexist.
 *
 * Both add-ons provide scenes for Create's hand crank and valve handles, but
 * Cinematic Interactions allows only one add-on station per block. When
 * CineCreate is present, it owns those overlapping blocks; all other stations
 * from Create Cinematic Interactions are registered normally.
 *
 * Reflection keeps Create Cinematic Interactions optional at compile time.
 */
@Pseudo
@Mixin(targets = "dev.createcinematic.Stations", remap = false)
public abstract class CreateCinematicStationCompatMixin {
    @Redirect(
            method = "registerAll",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/dyslexic/cinematic/api/AddonStations;register(Ldev/dyslexic/cinematic/api/AddonStations$Definition;)V"
            ),
            remap = false,
            require = 0
    )
    private static void cinematiccompat$registerWithoutCineCreateDuplicates(@Coerce Object definition) {
        if (ModList.get().isLoaded("cinecreate") && cinematiccompat$isHandledByCineCreate(definition)) {
            return;
        }

        try {
            Class<?> api = Class.forName(
                    "dev.dyslexic.cinematic.api.AddonStations",
                    false,
                    CreateCinematicStationCompatMixin.class.getClassLoader());
            api.getMethod("register", definition.getClass()).invoke(null, definition);
        } catch (ReflectiveOperationException exception) {
            Throwable cause = exception instanceof InvocationTargetException invocation
                    ? invocation.getCause()
                    : exception;
            throw new IllegalStateException("Could not register Create Cinematic Interactions station", cause);
        }
    }

    private static boolean cinematiccompat$isHandledByCineCreate(Object definition) {
        try {
            Object value = definition.getClass().getMethod("blockId").invoke(definition);
            if (!(value instanceof ResourceLocation blockId)
                    || !"create".equals(blockId.getNamespace())) {
                return false;
            }

            String path = blockId.getPath();
            return path.equals("hand_crank")
                    || path.equals("copper_valve_handle")
                    || path.endsWith("_valve_handle");
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Could not inspect Create Cinematic Interactions station", exception);
        }
    }
}
