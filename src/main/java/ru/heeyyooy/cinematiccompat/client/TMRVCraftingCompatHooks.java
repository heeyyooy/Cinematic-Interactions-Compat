package ru.heeyyooy.cinematiccompat.client;

import com.mojang.logging.LogUtils;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * TMRV exposes the JEI API while routing recipes to EMI. Its category lookup can omit the vanilla crafting
 * category in some EMI workstation configurations, so restore that one category for the vanilla crafting table.
 */
public final class TMRVCraftingCompatHooks {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static boolean warned;

    private TMRVCraftingCompatHooks() {
    }

    /**
     * Adds JEI's vanilla crafting category to Cinematic Interactions' station category list when TMRV is present.
     * All reflection is deliberate: this addon must remain loadable without EMI, TMRV, or JEI.
     */
    public static List<?> includeCraftingCategory(Object jeiViewer, ItemStack station, List<?> categories) {
        if (jeiViewer == null || station == null || categories == null
                || !station.is(Items.CRAFTING_TABLE)
                || !ModList.get().isLoaded("emi")
                || !ModList.get().isLoaded("toomanyrecipeviewers")) {
            return categories;
        }

        try {
            ClassLoader loader = jeiViewer.getClass().getClassLoader();

            Field runtimeField = findField(jeiViewer.getClass(), "jei");
            if (runtimeField == null || !runtimeField.trySetAccessible()) {
                throw new NoSuchFieldException("JeiRecipeViewer.jei");
            }
            Object runtime = runtimeField.get(jeiViewer);
            if (runtime == null) {
                return categories;
            }

            Method getRecipeManager = runtime.getClass().getMethod("getRecipeManager");
            Object recipeManager = getRecipeManager.invoke(runtime);
            if (recipeManager == null) {
                return categories;
            }

            Class<?> recipeTypesClass = Class.forName("mezz.jei.api.constants.RecipeTypes", false, loader);
            Object craftingType = recipeTypesClass.getField("CRAFTING").get(null);
            Class<?> recipeTypeClass = Class.forName("mezz.jei.api.recipe.RecipeType", false, loader);
            Method getRecipeCategory = recipeManager.getClass().getMethod("getRecipeCategory", recipeTypeClass);
            Object craftingCategory = getRecipeCategory.invoke(recipeManager, craftingType);
            if (craftingCategory == null || containsCategory(categories, craftingCategory)) {
                return categories;
            }

            List<Object> expanded = new ArrayList<>(categories);
            expanded.add(craftingCategory);
            LOGGER.debug("[CinematicCompat] Added JEI crafting category fallback for EMI/TMRV crafting-table recipes.");
            return expanded;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            if (!warned) {
                warned = true;
                LOGGER.warn("[CinematicCompat] Could not add the vanilla crafting category to the EMI/TMRV field guide. "
                        + "The normal Cinematic Interactions recipe viewer remains untouched.", exception);
            }
            return categories;
        }
    }

    private static boolean containsCategory(List<?> categories, Object category) {
        for (Object existing : categories) {
            if (existing == category || sameRecipeType(existing, category)) {
                return true;
            }
        }
        return false;
    }

    private static boolean sameRecipeType(Object first, Object second) {
        if (first == null || second == null) return false;
        try {
            Object firstType = first.getClass().getMethod("getRecipeType").invoke(first);
            Object secondType = second.getClass().getMethod("getRecipeType").invoke(second);
            Object firstUid = firstType.getClass().getMethod("getUid").invoke(firstType);
            Object secondUid = secondType.getClass().getMethod("getUid").invoke(secondType);
            return firstUid != null && firstUid.equals(secondUid);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            return false;
        }
    }

    private static Field findField(Class<?> type, String name) {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            try {
                return current.getDeclaredField(name);
            } catch (NoSuchFieldException ignored) {
                // Continue up the hierarchy.
            }
        }
        return null;
    }
}
