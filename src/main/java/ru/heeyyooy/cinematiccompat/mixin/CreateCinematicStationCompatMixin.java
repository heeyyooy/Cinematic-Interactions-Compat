package ru.heeyyooy.cinematiccompat.mixin;

import dev.dyslexic.cinematic.api.AddonStations;
import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Lets CineCreate and Create Cinematic Interactions coexist.
 *
 * Both add-ons provide scenes for Create's hand crank and valve handles, but
 * Cinematic Interactions allows only one add-on station per block. When
 * CineCreate is present, it owns those overlapping blocks; all other stations
 * from Create Cinematic Interactions are registered normally.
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
    private static void cinematiccompat$registerWithoutCineCreateDuplicates(AddonStations.Definition definition) {
        if (ModList.get().isLoaded("cinecreate") && cinematiccompat$isHandledByCineCreate(definition)) {
            return;
        }

        AddonStations.register(definition);
    }

    private static boolean cinematiccompat$isHandledByCineCreate(AddonStations.Definition definition) {
        if (!"create".equals(definition.blockId().getNamespace())) {
            return false;
        }

        String path = definition.blockId().getPath();
        return path.equals("hand_crank")
                || path.equals("copper_valve_handle")
                || path.endsWith("_valve_handle");
    }
}
