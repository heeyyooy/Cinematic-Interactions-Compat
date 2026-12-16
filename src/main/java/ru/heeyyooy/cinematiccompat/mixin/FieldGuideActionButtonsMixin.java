package ru.heeyyooy.cinematiccompat.mixin;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.lang.reflect.Field;
import java.util.List;

/**
 * Gives right-page recipe buttons priority over the left-page pagination hitbox.
 * Cinematic Interactions checks the pagination row before checking recipe buttons and does not
 * constrain that row to the left page. The first right-page button can therefore turn the book
 * instead of opening the recipe viewer.
 */
@Pseudo
@Mixin(targets = "dev.dyslexic.cinematic.client.FieldGuide", remap = false)
public abstract class FieldGuideActionButtonsMixin {
    private static final Logger LOGGER = LogUtils.getLogger();

    @Shadow(remap = false)
    private boolean inBook(double mouseX, double mouseY) {
        throw new AssertionError();
    }

    @Shadow(remap = false)
    private double lx(double mouseX) {
        throw new AssertionError();
    }

    @Shadow(remap = false)
    private double ly(double mouseY) {
        throw new AssertionError();
    }

    @Shadow(remap = false)
    private String tabName() {
        throw new AssertionError();
    }

    @Shadow(remap = false)
    private List<?> recipeButtons() {
        throw new AssertionError();
    }

    @Inject(method = "click(DDI)Z", at = @At("HEAD"), cancellable = true, remap = false)
    private void cinematiccompat$handleRecipeButtonsBeforePagination(
            double mouseX, double mouseY, int button, CallbackInfoReturnable<Boolean> cir) {
        if (button != 0 || !inBook(mouseX, mouseY) || !"RECIPES".equals(tabName())) {
            return;
        }

        int mx = (int) lx(mouseX);
        int my = (int) ly(mouseY);
        for (Object recipeButton : recipeButtons()) {
            try {
                int x = readInt(recipeButton, "x");
                int y = readInt(recipeButton, "y");
                int width = readInt(recipeButton, "w");
                if (mx < x || mx >= x + width || my < y || my >= y + 12) {
                    continue;
                }

                Object action = readField(recipeButton, "action");
                if (!(action instanceof Runnable runnable)) {
                    throw new IllegalStateException("Field guide button action is not a Runnable");
                }

                LOGGER.info("[CinematicCompat] Handling field guide '{}' button before page navigation.",
                        readField(recipeButton, "key"));
                runnable.run();
                cir.setReturnValue(true);
                return;
            } catch (ReflectiveOperationException | RuntimeException exception) {
                LOGGER.warn("[CinematicCompat] Could not dispatch a field guide recipe button.", exception);
                return;
            }
        }
    }

    private static int readInt(Object target, String name) throws ReflectiveOperationException {
        return readField(target, name, int.class).getInt(target);
    }

    private static Object readField(Object target, String name) throws ReflectiveOperationException {
        return readField(target, name, Object.class).get(target);
    }

    private static Field readField(Object target, String name, Class<?> ignored) throws ReflectiveOperationException {
        Field field = target.getClass().getDeclaredField(name);
        if (!field.canAccess(target) && !field.trySetAccessible()) {
            throw new IllegalAccessException("Cannot access field " + target.getClass().getName() + "." + name);
        }
        return field;
    }
}
