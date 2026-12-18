package ru.heeyyooy.cinematiccompat.mixin;

import net.minecraft.client.resources.language.ClientLanguage;
import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Cinematic Interactions 0.18.30 labels its field-guide recipe viewer as JEI.
 * When EMI is installed, show the viewer that is actually handling those actions.
 */
@Mixin(ClientLanguage.class)
public abstract class CinematicEmiLabelsMixin {
    @Inject(
            method = "getOrDefault(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;",
            at = @At("RETURN"),
            cancellable = true
    )
    private void cinematiccompat$renameJeiToEmi(
            String key, String defaultValue, CallbackInfoReturnable<String> cir) {
        if (!ModList.get().isLoaded("emi")
                || key == null
                || !key.startsWith("cinematic.guide.")) {
            return;
        }

        String translated = cir.getReturnValue();
        if (translated == null) {
            return;
        }

        String updated = translated
                .replace("JEI", "EMI")
                .replace("Just Enough Items", "EMI");
        if (!updated.equals(translated)) {
            cir.setReturnValue(updated);
        }
    }
}
