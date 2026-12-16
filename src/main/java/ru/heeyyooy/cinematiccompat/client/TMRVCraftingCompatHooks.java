package ru.heeyyooy.cinematiccompat.client;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Native EMI bridge for Cinematic Interactions' field guide.
 *
 * TMRV's JEI API can expose EMI ingredients and search results, but its recipe lookup converts EMI recipes back to
 * JEI recipe objects. Recipes created natively by EMI have no JEI recipe object, so the JEI lookup returns null.
 * This bridge queries EMI's recipe manager directly and supplies small in-book recipe cards through CI's
 * RecipeViewer.StationRecipe interface. No EMI/TMRV types are linked at class load time.
 */
public final class TMRVCraftingCompatHooks {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int MAX_OUTPUTS = 4000;
    private static final int RECIPE_WIDTH = 116;
    private static final int RECIPE_HEIGHT = 64;
    private static boolean warned;

    private TMRVCraftingCompatHooks() {
    }

    private static boolean isTMRVInstalled() {
        return ModList.get().isLoaded("emi") && ModList.get().isLoaded("toomanyrecipeviewers");
    }

    /**
     * Returns null when EMI/TMRV is absent or its API is unavailable. An empty list is a valid result:
     * it means EMI was queried successfully and this station has no registered recipes.
     */
    public static List<ItemStack> stationOutputs(Object jeiViewer, ItemStack station) {
        if (station == null || station.isEmpty() || !isTMRVInstalled()) {
            return null;
        }
        try {
            List<ItemStack> outputs = new ArrayList<>();
            for (RecipeRef ref : stationRecipes(station)) {
                Object recipeOutputs = invoke(ref.recipe(), "getOutputs");
                if (!(recipeOutputs instanceof Iterable<?> iterable)) continue;
                for (Object emiStack : iterable) {
                    ItemStack stack = itemStack(emiStack);
                    if (stack.isEmpty()) continue;
                    addUnique(outputs, stack);
                    if (outputs.size() >= MAX_OUTPUTS) break;
                }
                if (outputs.size() >= MAX_OUTPUTS) break;
            }
            outputs.sort(Comparator.comparing(stack -> stack.getHoverName().getString()));
            LOGGER.debug("[CinematicCompat] EMI field guide found {} output item(s) for {}.",
                    outputs.size(), station.getHoverName().getString());
            return List.copyOf(outputs);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            warnOnce("Could not read station outputs from the EMI recipe manager.", exception);
            return null;
        }
    }

    /**
     * Supplies native EMI recipes as Cinematic Interactions StationRecipe objects, so the book can draw them itself.
     * The old JEI/TMRV path remains available as a fallback if reflection or an EMI method is unavailable.
     */
    public static List<?> stationRecipeCards(Object jeiViewer, ItemStack station, ItemStack output) {
        if (station == null || station.isEmpty() || output == null || output.isEmpty() || !isTMRVInstalled()) {
            return null;
        }
        try {
            ClassLoader loader = jeiViewer != null ? jeiViewer.getClass().getClassLoader()
                    : TMRVCraftingCompatHooks.class.getClassLoader();
            Class<?> stationRecipeType = Class.forName(
                    "dev.dyslexic.cinematic.client.guide.RecipeViewer$StationRecipe", false, loader);

            List<Object> cards = new ArrayList<>();
            for (RecipeRef ref : stationRecipes(station)) {
                if (!hasOutput(ref.recipe(), output)) continue;
                cards.add(createRecipeCard(stationRecipeType, loader, ref));
            }
            LOGGER.debug("[CinematicCompat] EMI field guide found {} recipe card(s) for {} at {}.",
                    cards.size(), output.getHoverName().getString(), station.getHoverName().getString());
            return List.copyOf(cards);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            warnOnce("Could not create native EMI recipe cards for the field guide.", exception);
            return null;
        }
    }

    /** Opens the requested EMI page instead of TMRV's JEI lookup, which cannot return native EMI recipe objects. */
    public static boolean showEmiPage(Object jeiViewer, ItemStack stack, boolean uses) {
        if (stack == null || stack.isEmpty() || !isTMRVInstalled()) return false;
        try {
            ClassLoader loader = jeiViewer != null ? jeiViewer.getClass().getClassLoader()
                    : TMRVCraftingCompatHooks.class.getClassLoader();
            Class<?> emiApi = Class.forName("dev.emi.emi.api.EmiApi", true, loader);
            Class<?> emiStackType = Class.forName("dev.emi.emi.api.stack.EmiStack", true, loader);
            Object emiStack = invokeStatic(emiStackType, "of", stack);
            invokeStatic(emiApi, uses ? "displayUses" : "displayRecipes", emiStack);
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            warnOnce("Could not open the native EMI recipe page from the field guide.", exception);
            return false;
        }
    }

    private record RecipeRef(Object category, Object recipe) {
    }

    private static List<RecipeRef> stationRecipes(ItemStack station) throws ReflectiveOperationException {
        ClassLoader loader = TMRVCraftingCompatHooks.class.getClassLoader();
        Class<?> emiApi = Class.forName("dev.emi.emi.api.EmiApi", true, loader);
        Object manager = invokeStatic(emiApi, "getRecipeManager");
        Object categories = invoke(manager, "getCategories");
        if (!(categories instanceof Iterable<?> iterable)) {
            throw new IllegalStateException("EMI recipe manager returned no category collection");
        }

        List<RecipeRef> recipes = new ArrayList<>();
        for (Object category : iterable) {
            if (!usesStation(manager, category, station)) continue;
            Object entries = invoke(manager, "getRecipes", category);
            if (!(entries instanceof Iterable<?> recipeIterable)) continue;
            for (Object recipe : recipeIterable) {
                recipes.add(new RecipeRef(category, recipe));
            }
        }
        return recipes;
    }

    private static boolean usesStation(Object manager, Object category, ItemStack station)
            throws ReflectiveOperationException {
        Object workstations = invoke(manager, "getWorkstations", category);
        if (workstations instanceof Iterable<?> iterable) {
            for (Object workstation : iterable) {
                Object stacks = invoke(workstation, "getEmiStacks");
                if (!(stacks instanceof Iterable<?> stackIterable)) continue;
                for (Object emiStack : stackIterable) {
                    ItemStack workstationStack = itemStack(emiStack);
                    if (!workstationStack.isEmpty()
                            && ItemStack.isSameItemSameComponents(workstationStack, station)) {
                        return true;
                    }
                }
            }
        }

        // Some EMI versions omit the vanilla crafting-table workstation from the workstation list while retaining
        // the canonical crafting category. Keep vanilla crafting recipes visible in that case.
        if (station.is(Items.CRAFTING_TABLE)) {
            Object id = invoke(category, "getId");
            if (id instanceof ResourceLocation location
                    && location.equals(ResourceLocation.withDefaultNamespace("crafting"))) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasOutput(Object recipe, ItemStack wanted) throws ReflectiveOperationException {
        Object outputs = invoke(recipe, "getOutputs");
        if (!(outputs instanceof Iterable<?> iterable)) return false;
        for (Object emiStack : iterable) {
            ItemStack actual = itemStack(emiStack);
            if (!actual.isEmpty() && ItemStack.isSameItemSameComponents(actual, wanted)) {
                return true;
            }
        }
        return false;
    }

    private static void addUnique(List<ItemStack> outputs, ItemStack stack) {
        for (ItemStack existing : outputs) {
            if (ItemStack.isSameItemSameComponents(existing, stack)) return;
        }
        outputs.add(stack.copyWithCount(1));
    }

    private static ItemStack itemStack(Object emiStack) throws ReflectiveOperationException {
        if (emiStack == null) return ItemStack.EMPTY;
        Object result = invoke(emiStack, "getItemStack");
        return result instanceof ItemStack stack ? stack : ItemStack.EMPTY;
    }

    private static Object createRecipeCard(Class<?> stationRecipeType, ClassLoader loader, RecipeRef ref) {
        InvocationHandler handler = (proxy, method, args) -> switch (method.getName()) {
            case "category" -> categoryName(ref.category());
            case "recipeId" -> recipeId(ref.recipe());
            case "inputs" -> recipeInputs(ref.recipe());
            case "width" -> RECIPE_WIDTH;
            case "height" -> RECIPE_HEIGHT;
            case "draw" -> {
                drawRecipe((GuiGraphics) args[0], (Integer) args[1], (Integer) args[2], ref.recipe());
                yield null;
            }
            case "open" -> {
                openRecipe(loader, ref.recipe());
                yield null;
            }
            case "toString" -> "EMI StationRecipe[" + recipeId(ref.recipe()) + "]";
            case "hashCode" -> System.identityHashCode(proxy);
            case "equals" -> proxy == args[0];
            default -> throw new UnsupportedOperationException("Unsupported StationRecipe method: " + method.getName());
        };
        return Proxy.newProxyInstance(loader, new Class<?>[]{stationRecipeType}, handler);
    }

    private static Component categoryName(Object category) {
        try {
            Object name = invoke(category, "getName");
            if (name instanceof Component component) return component;
            return Component.literal(String.valueOf(name));
        } catch (ReflectiveOperationException | RuntimeException exception) {
            return Component.literal("Crafting");
        }
    }

    private static ResourceLocation recipeId(Object recipe) {
        try {
            Object id = invoke(recipe, "getId");
            return id instanceof ResourceLocation location ? location : null;
        } catch (ReflectiveOperationException | RuntimeException exception) {
            return null;
        }
    }

    private static List<ItemStack> recipeInputs(Object recipe) {
        try {
            Object inputs = invoke(recipe, "getInputs");
            if (!(inputs instanceof Iterable<?> iterable)) return List.of();
            List<ItemStack> stacks = new ArrayList<>();
            for (Object ingredient : iterable) {
                Object choices = invoke(ingredient, "getEmiStacks");
                ItemStack first = ItemStack.EMPTY;
                if (choices instanceof Iterable<?> choicesIterable) {
                    for (Object choice : choicesIterable) {
                        first = itemStack(choice);
                        if (!first.isEmpty()) break;
                    }
                }
                stacks.add(first.isEmpty() ? ItemStack.EMPTY : first.copy());
            }
            return List.copyOf(stacks);
        } catch (ReflectiveOperationException | RuntimeException exception) {
            warnOnce("Could not read EMI recipe input ingredients.", exception);
            return List.of();
        }
    }

    private static void drawRecipe(GuiGraphics graphics, int x, int y, Object recipe) {
        List<ItemStack> inputs = recipeInputs(recipe);
        for (int slot = 0; slot < 9; slot++) {
            int sx = x + (slot % 3) * 18;
            int sy = y + (slot / 3) * 18;
            drawSlot(graphics, slot < inputs.size() ? inputs.get(slot) : ItemStack.EMPTY, sx, sy);
        }

        graphics.drawString(Minecraft.getInstance().font, "→", x + 61, y + 25, 0xFF493A2C, false);

        ItemStack output = ItemStack.EMPTY;
        try {
            Object values = invoke(recipe, "getOutputs");
            if (values instanceof Iterable<?> iterable) {
                for (Object value : iterable) {
                    output = itemStack(value);
                    if (!output.isEmpty()) break;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException exception) {
            warnOnce("Could not render the EMI recipe output stack.", exception);
        }
        drawSlot(graphics, output, x + 91, y + 22);
    }

    private static void drawSlot(GuiGraphics graphics, ItemStack stack, int x, int y) {
        graphics.fill(x, y, x + 18, y + 18, 0xFFB8AA90);
        graphics.fill(x + 1, y + 1, x + 17, y + 17, 0xFFEEE5D2);
        if (!stack.isEmpty()) {
            graphics.renderItem(stack, x + 1, y + 1);
            graphics.renderItemDecorations(Minecraft.getInstance().font, stack, x + 1, y + 1);
        }
    }

    private static void openRecipe(ClassLoader loader, Object recipe) throws ReflectiveOperationException {
        Class<?> emiApi = Class.forName("dev.emi.emi.api.EmiApi", true, loader);
        invokeStatic(emiApi, "displayRecipe", recipe);
    }

    private static Object invokeStatic(Class<?> type, String name, Object... args) throws ReflectiveOperationException {
        Method method = findMethod(type, name, args, true);
        if (method == null) throw new NoSuchMethodException(type.getName() + "." + name);
        if (!method.canAccess(null) && !method.trySetAccessible()) {
            throw new IllegalAccessException("Cannot access " + type.getName() + "." + name);
        }
        return method.invoke(null, args);
    }

    private static Object invoke(Object target, String name, Object... args) throws ReflectiveOperationException {
        if (target == null) throw new IllegalStateException("Cannot invoke " + name + " on null");
        Method method = findMethod(target.getClass(), name, args, false);
        if (method == null) throw new NoSuchMethodException(target.getClass().getName() + "." + name);
        if (!method.canAccess(target) && !method.trySetAccessible()) {
            throw new IllegalAccessException("Cannot access " + target.getClass().getName() + "." + name);
        }
        return method.invoke(target, args);
    }

    private static Method findMethod(Class<?> type, String name, Object[] args, boolean requireStatic) {
        for (Method method : type.getMethods()) {
            if (matches(method, name, args, requireStatic)) return method;
        }
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            for (Method method : current.getDeclaredMethods()) {
                if (matches(method, name, args, requireStatic) && method.trySetAccessible()) return method;
            }
        }
        return null;
    }

    private static boolean matches(Method method, String name, Object[] args, boolean requireStatic) {
        if (!method.getName().equals(name) || method.getParameterCount() != args.length) return false;
        if (requireStatic != Modifier.isStatic(method.getModifiers())) return false;
        Class<?>[] parameters = method.getParameterTypes();
        for (int i = 0; i < parameters.length; i++) {
            if (args[i] != null && !parameters[i].isAssignableFrom(args[i].getClass())) return false;
        }
        return true;
    }

    private static void warnOnce(String message, Throwable exception) {
        if (warned) return;
        warned = true;
        LOGGER.warn("[CinematicCompat] " + message, exception);
    }
}
