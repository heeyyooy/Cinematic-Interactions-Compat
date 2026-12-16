package ru.heeyyooy.cinematiccompat.client;

import net.minecraft.client.gui.screens.Screen;

import java.lang.reflect.Field;

/**
 * Runtime bridge to the private mouse-capture state used by Cinematic Interactions' ALT free-look.
 * Reflection keeps Spatial GUI an optional dependency and avoids linking its classes directly.
 */
public final class CinematicInputCompatHooks {
    private static final String SCENE_SCREEN_CLASS = "dev.dyslexic.cinematic.client.SceneScreen";
    private static final Field FREE_LOOK_GRABBED_FIELD = findFreeLookGrabbedField();

    private CinematicInputCompatHooks() {
    }

    /** Spatial GUI must not turn Cinematic Interactions' scene overlay into a 3D container screen. */
    public static boolean isCinematicSceneScreen(Screen screen) {
        return screen != null && SCENE_SCREEN_CLASS.equals(screen.getClass().getName());
    }

    /** True only while Cinematic Interactions has captured the OS mouse for its orbit camera. */
    public static boolean isFreeLookMouseGrabbed() {
        if (FREE_LOOK_GRABBED_FIELD == null) {
            return false;
        }
        try {
            return FREE_LOOK_GRABBED_FIELD.getBoolean(null);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            return false;
        }
    }

    private static Field findFreeLookGrabbedField() {
        try {
            ClassLoader loader = CinematicInputCompatHooks.class.getClassLoader();
            Class<?> freeLookClass = Class.forName(
                    "dev.dyslexic.cinematic.client.FreeLook", false, loader);
            Field grabbed = freeLookClass.getDeclaredField("grabbed");
            return grabbed.trySetAccessible() ? grabbed : null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            return null;
        }
    }
}
