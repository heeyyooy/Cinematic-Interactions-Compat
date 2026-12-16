package ru.heeyyooy.cinematiccompat.client;

import com.mojang.logging.LogUtils;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Compatibility bridge for TMRV's JEI API shim over EMI.
 *
 * TMRV's IRecipeLookup returns no results for an empty focus group. Cinematic Interactions' field guide asks
 * for station outputs with an empty focus, so its initial result list is empty even when EMI has recipes.
 * Querying with the block as a CATALYST focus restores the intended JEI semantics.
 */
public final class TMRVCraftingCompatHooks {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int MAX_OUTPUTS = 4000;
    private static boolean warned;

    private TMRVCraftingCompatHooks() {
    }

    private static boolean isTMRVInstalled() {
        return ModList.get().isLoaded("emi") && ModList.get().isLoaded("toomanyrecipeviewers");
    }

    /**
     * Adds JEI's vanilla crafting category if the catalyst lookup omitted it for the vanilla crafting table.
     * Reflection keeps all EMI/TMRV/JEI classes optional.
     */
    public static List<?> includeCraftingCategory(Object jeiViewer, ItemStack station, List<?> categories) {
        if (jeiViewer == null || station == null || categories == null
                || !station.is(Items.CRAFTING_TABLE) || !isTMRVInstalled()) {
            return categories;
        }

        try {
            ClassLoader loader = jeiViewer.getClass().getClassLoader();
            Object recipeManager = recipeManager(jeiViewer, loader);
            Class<?> recipeTypesClass = Class.forName("mezz.jei.api.constants.RecipeTypes", false, loader);
            Object craftingType = recipeTypesClass.getField("CRAFTING").get(null);
            Object category = invoke(recipeManager, "getRecipeCategory", craftingType);
            if (category == null || containsCategory(categories, category)) {
                return categories;
            }

            List<Object> expanded = new ArrayList<>(categories);
            expanded.add(category);
            LOGGER.debug("[CinematicCompat] Added JEI crafting category fallback for EMI/TMRV.");
            return expanded;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            warnOnce("Could not add the vanilla crafting category to the EMI/TMRV field guide.", exception);
            return categories;
        }
    }

    /**
     * Rebuilds the field guide's output list using a non-empty catalyst focus. Returns null when TMRV is not installed
     * or when its runtime API is unavailable, allowing Cinematic Interactions to use its original JEI path.
     */
    public static List<ItemStack> stationOutputs(Object jeiViewer, ItemStack station) {
        if (jeiViewer == null || station == null || station.isEmpty() || !isTMRVInstalled()) {
            return null;
        }

        try {
            ClassLoader loader = jeiViewer.getClass().getClassLoader();
            Object runtime = jeiRuntime(jeiViewer);
            Object recipeManager = recipeManager(jeiViewer, loader);
            Object catalystFocus = createCatalystFocus(runtime, station, loader);
            List<?> categories = stationCategories(jeiViewer, station);

            List<ItemStack> outputs = new ArrayList<>();
            for (Object category : categories) {
                if (outputs.size() >= MAX_OUTPUTS) break;
                Object recipeType = invoke(category, "getRecipeType");
                Object lookup = invoke(recipeManager, "createRecipeLookup", recipeType);
                invoke(lookup, "limitFocus", List.of(catalystFocus));

                Object streamObject = invoke(lookup, "get");
                if (!(streamObject instanceof Stream<?> stream)) continue;

                try (stream) {
                    var iterator = stream.iterator();
                    while (iterator.hasNext()) {
                        collectOutputs(recipeManager, category, iterator.next(), outputs, loader);
                    }
                }
            }

            outputs.sort(Comparator.comparing(stack -> stack.getHoverName().getString()));
            return List.copyOf(outputs);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            warnOnce("Could not query EMI/TMRV station recipes with a catalyst focus.", exception);
            return null;
        }
    }

    private static void collectOutputs(
            Object recipeManager, Object category, Object recipe, List<ItemStack> outputs, ClassLoader loader)
            throws ReflectiveOperationException {
        if (outputs.size() >= MAX_OUTPUTS) return;

        Object ingredients = invoke(recipeManager, "getRecipeIngredients", category, recipe);
        Class<?> roleClass = Class.forName("mezz.jei.api.recipe.RecipeIngredientRole", false, loader);
        Object outputRole = enumValue(roleClass, "OUTPUT");
        Object outputIngredients = invoke(ingredients, "getIngredients", outputRole);
        if (!(outputIngredients instanceof Iterable<?> iterable)) return;

        for (Object ingredient : iterable) {
            if (outputs.size() >= MAX_OUTPUTS) break;
            Object stackValue = invoke(ingredient, "getItemStack");
            if (!(stackValue instanceof Optional<?> optional) || optional.isEmpty()
                    || !(optional.get() instanceof ItemStack stack) || stack.isEmpty()) {
                continue;
            }

            boolean duplicate = outputs.stream().anyMatch(existing ->
                    ItemStack.isSameItemSameComponents(existing, stack));
            if (!duplicate) {
                outputs.add(stack.copyWithCount(1));
            }
        }
    }

    private static List<?> stationCategories(Object jeiViewer, ItemStack station) throws ReflectiveOperationException {
        Method method = findDeclaredMethod(jeiViewer.getClass(), "stationCategories", ItemStack.class);
        if (method == null || !method.trySetAccessible()) {
            throw new NoSuchMethodException("JeiRecipeViewer.stationCategories(ItemStack)");
        }
        Object result = method.invoke(jeiViewer, station);
        return result instanceof List<?> list ? list : List.of();
    }

    private static Object jeiRuntime(Object jeiViewer) throws ReflectiveOperationException {
        Field field = findField(jeiViewer.getClass(), "jei");
        if (field == null || !field.trySetAccessible()) {
            throw new NoSuchFieldException("JeiRecipeViewer.jei");
        }
        Object runtime = field.get(jeiViewer);
        if (runtime == null) throw new IllegalStateException("JEI-compatible runtime is not ready");
        return runtime;
    }

    private static Object recipeManager(Object jeiViewer, ClassLoader loader) throws ReflectiveOperationException {
        Object runtime = jeiRuntime(jeiViewer);
        Class<?> runtimeInterface = Class.forName("mezz.jei.api.runtime.IJeiRuntime", false, loader);
        return runtimeInterface.getMethod("getRecipeManager").invoke(runtime);
    }

    private static Object createCatalystFocus(Object runtime, ItemStack station, ClassLoader loader)
            throws ReflectiveOperationException {
        Class<?> runtimeInterface = Class.forName("mezz.jei.api.runtime.IJeiRuntime", false, loader);
        Object helpers = runtimeInterface.getMethod("getJeiHelpers").invoke(runtime);

        Class<?> helpersInterface = Class.forName("mezz.jei.api.helpers.IJeiHelpers", false, loader);
        Object focusFactory = helpersInterface.getMethod("getFocusFactory").invoke(helpers);

        Class<?> roleClass = Class.forName("mezz.jei.api.recipe.RecipeIngredientRole", false, loader);
        Object catalystRole = enumValue(roleClass, "CATALYST");
        Class<?> vanillaTypesClass = Class.forName("mezz.jei.api.constants.VanillaTypes", false, loader);
        Object itemStackType = vanillaTypesClass.getField("ITEM_STACK").get(null);
        Class<?> focusFactoryInterface = Class.forName("mezz.jei.api.recipe.IFocusFactory", false, loader);

        Method createFocus = focusFactoryInterface.getMethod(
                "createFocus",
                roleClass,
                Class.forName("mezz.jei.api.ingredients.IIngredientType", false, loader),
                Object.class
        );
        return createFocus.invoke(focusFactory, catalystRole, itemStackType, station);
    }

    private static Object enumValue(Class<?> enumClass, String name) {
        @SuppressWarnings({"rawtypes", "unchecked"})
        Object value = Enum.valueOf((Class<? extends Enum>) enumClass.asSubclass(Enum.class), name);
        return value;
    }

    private static Object invoke(Object target, String name, Object... args) throws ReflectiveOperationException {
        if (target == null) throw new IllegalStateException("Cannot invoke " + name + " on null");
        Method method = findMethod(target.getClass(), name, args);
        if (method == null) throw new NoSuchMethodException(target.getClass().getName() + "." + name);
        if (!method.canAccess(target) && !method.trySetAccessible()) {
            throw new IllegalAccessException("Cannot access " + target.getClass().getName() + "." + name);
        }
        return method.invoke(target, args);
    }

    private static Method findMethod(Class<?> type, String name, Object... args) {
        for (Method method : type.getMethods()) {
            if (matches(method, name, args)) return method;
        }
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            for (Method method : current.getDeclaredMethods()) {
                if (matches(method, name, args) && method.trySetAccessible()) return method;
            }
        }
        return null;
    }

    private static boolean matches(Method method, String name, Object[] args) {
        if (!method.getName().equals(name) || method.getParameterCount() != args.length) return false;
        Class<?>[] parameters = method.getParameterTypes();
        for (int i = 0; i < parameters.length; i++) {
            if (args[i] != null && !parameters[i].isAssignableFrom(args[i].getClass())) return false;
        }
        return true;
    }

    private static Method findDeclaredMethod(Class<?> type, String name, Class<?>... parameters) {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            try {
                return current.getDeclaredMethod(name, parameters);
            } catch (NoSuchMethodException ignored) {
                // Continue up the hierarchy.
            }
        }
        return null;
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

    private static boolean containsCategory(List<?> categories, Object category) {
        for (Object existing : categories) {
            if (existing == category || sameRecipeType(existing, category)) return true;
        }
        return false;
    }

    private static boolean sameRecipeType(Object first, Object second) {
        if (first == null || second == null) return false;
        try {
            Object firstType = invoke(first, "getRecipeType");
            Object secondType = invoke(second, "getRecipeType");
            Object firstUid = invoke(firstType, "getUid");
            Object secondUid = invoke(secondType, "getUid");
            return firstUid != null && firstUid.equals(secondUid);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return false;
        }
    }

    private static void warnOnce(String message, Throwable exception) {
        if (warned) return;
        warned = true;
        LOGGER.warn("[CinematicCompat] " + message + " The original recipe lookup is left enabled.", exception);
    }
}
