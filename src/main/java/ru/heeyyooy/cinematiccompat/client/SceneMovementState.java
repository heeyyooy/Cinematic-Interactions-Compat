package ru.heeyyooy.cinematiccompat.client;

/**
 * Shared state for movement-assistance compatibility during a Cinematic Interactions scene.
 */
public final class SceneMovementState {
    private static volatile boolean sceneActive;

    private SceneMovementState() {
    }

    public static void setSceneActive(boolean active) {
        sceneActive = active;
    }

    public static boolean isSceneActive() {
        return sceneActive;
    }
}
