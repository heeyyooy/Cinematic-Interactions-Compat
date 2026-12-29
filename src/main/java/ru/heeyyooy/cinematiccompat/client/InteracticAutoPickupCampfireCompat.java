package ru.heeyyooy.cinematiccompat.client;

import com.mojang.logging.LogUtils;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;

import java.lang.reflect.Method;

/**
 * Temporarily enables Interactic Renewed's autoPickup option while the local
 * player is interacting with a Cinematic Interactions campfire station.
 * The user's original setting is restored when the campfire scene ends.
 *
 * Reflection keeps Interactic Renewed optional.
 */
public final class InteracticAutoPickupCampfireCompat {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String MOD_ID = "interactic";

    private static volatile boolean lookupAttempted;
    private static Method getConfigMethod;
    private static Method autoPickupGetter;
    private static Method autoPickupSetter;

    private static boolean overrideActive;
    private static boolean originalAutoPickup;

    private InteracticAutoPickupCampfireCompat() {
    }

    /**
     * Call once per client tick with true only while the local campfire scene is active.
     */
    public static void tick(boolean campfireSceneActive) {
        if (!ModList.get().isLoaded(MOD_ID)) {
            return;
        }

        resolveApi();
        if (getConfigMethod == null || autoPickupGetter == null || autoPickupSetter == null) {
            return;
        }

        try {
            Object config = getConfigMethod.invoke(null);
            if (config == null) {
                return;
            }

            boolean currentValue = Boolean.TRUE.equals(autoPickupGetter.invoke(config));
            if (campfireSceneActive) {
                if (!overrideActive) {
                    originalAutoPickup = currentValue;
                    overrideActive = true;
                }

                if (!currentValue) {
                    autoPickupSetter.invoke(config, true);
                    LOGGER.info("[CinematicCompat] Temporarily enabled Interactic autoPickup during the campfire interaction.");
                }
                return;
            }

            if (overrideActive) {
                if (currentValue != originalAutoPickup) {
                    autoPickupSetter.invoke(config, originalAutoPickup);
                }
                overrideActive = false;
                LOGGER.info("[CinematicCompat] Restored Interactic autoPickup to its pre-campfire setting: {}.", originalAutoPickup);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            LOGGER.warn("[CinematicCompat] Could not temporarily control Interactic autoPickup for the campfire interaction.", exception);
        }
    }

    private static void resolveApi() {
        if (lookupAttempted) {
            return;
        }

        synchronized (InteracticAutoPickupCampfireCompat.class) {
            if (lookupAttempted) {
                return;
            }

            try {
                ClassLoader loader = InteracticAutoPickupCampfireCompat.class.getClassLoader();
                Class<?> initClass = Class.forName("interactic.InteracticInit", false, loader);
                getConfigMethod = initClass.getMethod("getConfig");

                Class<?> configClass = Class.forName("interactic.util.InteracticConfig", false, loader);
                autoPickupGetter = configClass.getMethod("autoPickup");
                autoPickupSetter = configClass.getMethod("autoPickup", boolean.class);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
                LOGGER.warn("[CinematicCompat] Interactic Renewed is present, but its autoPickup API could not be resolved.", exception);
            } finally {
                lookupAttempted = true;
            }
        }
    }
}
