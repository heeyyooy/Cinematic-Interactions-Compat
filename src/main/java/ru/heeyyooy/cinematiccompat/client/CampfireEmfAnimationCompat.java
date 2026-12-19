package ru.heeyyooy.cinematiccompat.client;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;

import java.lang.reflect.Method;
import java.util.function.Function;

/**
 * Lets Cinematic Interactions' campfire sitting pose take priority over player CEM animations.
 *
 * Cinematic Interactions publishes an AtStation(CAMPFIRE) state for each seated player. EMF's
 * pause-condition API is used to suspend only that player's custom entity-model animations while
 * the campfire scene is active. PlayerAnimator and the normal station pose remain untouched.
 *
 * EMF is optional, so all EMF access is reflective and the addon still loads without it.
 */
public final class CampfireEmfAnimationCompat {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static volatile boolean registrationAttempted;
    private static volatile boolean stationLookupAttempted;
    private static Method atStationMethod;

    private CampfireEmfAnimationCompat() {
    }

    /** Register once during client setup, after all mods have been discovered. */
    public static void register() {
        if (registrationAttempted || !ModList.get().isLoaded("entity_model_features")) {
            return;
        }
        registrationAttempted = true;

        try {
            ClassLoader loader = CampfireEmfAnimationCompat.class.getClassLoader();
            Class<?> api = Class.forName(
                    "traben.entity_model_features.EMFAnimationApi", false, loader);
            Method registerPauseCondition = api.getMethod("registerPauseCondition", Function.class);

            Function<Object, Boolean> condition = CampfireEmfAnimationCompat::shouldPausePlayerAnimation;
            Object accepted = registerPauseCondition.invoke(null, condition);
            if (Boolean.TRUE.equals(accepted)) {
                LOGGER.info("[CinematicCompat] Registered EMF campfire sitting-pose compatibility.");
            } else {
                LOGGER.warn("[CinematicCompat] EMF did not accept the campfire animation pause condition.");
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            LOGGER.warn(
                    "[CinematicCompat] Could not register EMF campfire animation compatibility; "
                            + "player CEM animations will keep their default behavior.",
                    exception
            );
        }
    }

    private static boolean shouldPausePlayerAnimation(Object emfEntity) {
        if (!(emfEntity instanceof Player player)) {
            return false;
        }

        // This payload covers both the local player and other players rendered by this client.
        if (isCampfireStation(player.getId())) {
            return true;
        }

        // The local Scene starts before its server acknowledgement is received.
        return player == Minecraft.getInstance().player
                && CinematicCompatClientHooks.isCampfireSceneActive();
    }

    private static boolean isCampfireStation(int entityId) {
        if (!resolveStationLookup()) {
            return false;
        }

        try {
            Object kind = atStationMethod.invoke(null, entityId);
            return kind != null && "CAMPFIRE".equals(kind.toString());
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            return false;
        }
    }

    private static boolean resolveStationLookup() {
        if (stationLookupAttempted) {
            return atStationMethod != null;
        }

        synchronized (CampfireEmfAnimationCompat.class) {
            if (stationLookupAttempted) {
                return atStationMethod != null;
            }

            try {
                ClassLoader loader = CampfireEmfAnimationCompat.class.getClassLoader();
                Class<?> payloads = Class.forName(
                        "dev.dyslexic.cinematic.client.ClientPayloads", false, loader);
                atStationMethod = payloads.getMethod("atStation", int.class);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
                LOGGER.warn(
                        "[CinematicCompat] Could not read Cinematic Interactions' player station state; "
                                + "the local campfire scene fallback will still be used.",
                        exception
                );
            } finally {
                stationLookupAttempted = true;
            }
        }

        return atStationMethod != null;
    }
}
