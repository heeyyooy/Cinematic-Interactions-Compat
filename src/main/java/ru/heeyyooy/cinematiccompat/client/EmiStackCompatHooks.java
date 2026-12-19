package ru.heeyyooy.cinematiccompat.client;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

/**
 * Small optional-EMI bridge used by the item-stack serializer mixin.
 */
public final class EmiStackCompatHooks {
    private EmiStackCompatHooks() {
    }

    public static boolean isRegisteredItem(ResourceLocation id) {
        return id != null && BuiltInRegistries.ITEM.getOptional(id).isPresent();
    }

    /** Supplies EMI's EMPTY stack without linking EMI classes at addon class-load time. */
    public static Object emptyEmiStack() {
        try {
            Class<?> emiStack = Class.forName("dev.emi.emi.api.stack.EmiStack", true,
                    EmiStackCompatHooks.class.getClassLoader());
            return emiStack.getField("EMPTY").get(null);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            throw new IllegalStateException("Could not access EmiStack.EMPTY", exception);
        }
    }
}
