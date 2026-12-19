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
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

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
    private static final AtomicLong EMI_RELOAD_REVISION = new AtomicLong();
    /** Non-zero while EMI synchronously creates its temporary inventory and recipe screens. */
    private static int emiScreenOpeningDepth;

    private TMRVCraftingCompatHooks() {
    }

    /**
     * Called at the end of EMI's reload worker. EMI temporarily replaces its recipe manager
     * with an empty manager while rebuilding plugins, categories and recipes. The field guide
     * must refresh after the worker finishes, not when the workstation scene first opens.
     */
    public static void onEmiReloadWorkerFinished() {
        if (!ModList.get().isLoaded("emi")) {
            return;
        }

        try {
            ClassLoader loader = TMRVCraftingCompatHooks.class.getClassLoader();
            Class<?> reloadManager = Class.forName(
                    "dev.emi.emi.runtime.EmiReloadManager", false, loader);
            Object loaded = invokeStatic(reloadManager, "isLoaded");
            if (!Boolean.TRUE.equals(loaded)) {
                return;
            }

            long revision = EMI_RELOAD_REVISION.incrementAndGet();
            LOGGER.info("[CinematicCompat] EMI recipe reload completed; field guide revision {}.", revision);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            LOGGER.debug("[CinematicCompat] Could not verify EMI reload completion.", exception);
        }
    }

    /** Monotonic counter read by the field-guide tick hook. */
    public static long emiReloadRevision() {
        return EMI_RELOAD_REVISION.get();
    }

    private static boolean isTMRVInstalled() {
        return ModList.get().isLoaded("emi") && ModList.get().isLoaded("toomanyrecipeviewers");
    }

    /**
     * Returns null when EMI/TMRV is absent or its API is unavailable. An empty list is a valid result:
     * it means EMI was queried successfully and this station has no registered recipes.
     */
    public static List<ItemStack> stationOutputs(Object jeiViewer, ItemStack station) {
        LOGGER.info("[CinematicCompat] Field guide stationOutputs hook reached for '{}' (EMI loaded: {}, TMRV loaded: {}).",
                station == null || station.isEmpty() ? "<empty>" : station.getHoverName().getString(),
                ModList.get().isLoaded("emi"), ModList.get().isLoaded("toomanyrecipeviewers"));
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
     * Merges the native EMI output lookup with the original viewer result.
     *
     * Keeping the original result is important: JEI/TMRV can expose modded recipe categories
     * that do not publish an EMI workstation ingredient. The EMI bridge must augment, not
     * replace, those recipes.
     */
    public static List<ItemStack> mergeStationOutputs(List<ItemStack> original, List<ItemStack> emiOutputs) {
        if (emiOutputs == null || emiOutputs.isEmpty()) {
            return original;
        }

        List<ItemStack> merged = new ArrayList<>();
        if (original != null) {
            for (ItemStack stack : original) {
                if (stack != null && !stack.isEmpty()) {
                    addUnique(merged, stack);
                }
            }
        }
        for (ItemStack stack : emiOutputs) {
            if (stack != null && !stack.isEmpty()) {
                addUnique(merged, stack);
            }
        }

        merged.sort(Comparator.comparing(stack -> stack.getHoverName().getString()));
        return List.copyOf(merged);
    }

    /**
     * Merges native EMI cards with the original TMRV/JEI cards. Recipe ids are globally
     * unique, so they also let us avoid showing the same recipe twice when both APIs expose it.
     */
    public static List<?> mergeStationRecipeCards(List<?> original, List<?> emiCards) {
        if (emiCards == null || emiCards.isEmpty()) {
            return original;
        }

        List<Object> merged = new ArrayList<>();
        Set<ResourceLocation> recipeIds = new HashSet<>();
        if (original != null) {
            for (Object recipe : original) {
                if (recipe == null) continue;
                merged.add(recipe);
                ResourceLocation id = stationRecipeId(recipe);
                if (id != null) recipeIds.add(id);
            }
        }

        for (Object recipe : emiCards) {
            if (recipe == null) continue;
            ResourceLocation id = stationRecipeId(recipe);
            if (id != null) {
                if (!recipeIds.add(id)) continue;
            } else if (merged.contains(recipe)) {
                continue;
            }
            merged.add(recipe);
        }

        return List.copyOf(merged);
    }

    private static ResourceLocation stationRecipeId(Object recipe) {
        try {
            Object id = invoke(recipe, "recipeId");
            return id instanceof ResourceLocation location ? location : null;
        } catch (ReflectiveOperationException | RuntimeException exception) {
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
            LOGGER.info("[CinematicCompat] EMI field guide produced {} recipe card(s) for output '{}' at station '{}'.",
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
            Object previousScreen = Minecraft.getInstance().screen;

            LOGGER.info("[CinematicCompat] Opening EMI {} page for '{}'.",
                    uses ? "uses" : "recipes", stack.getHoverName().getString());
            invokeEmi(emiApi, uses ? "displayUses" : "displayRecipes", emiStack);

            Object currentScreen = Minecraft.getInstance().screen;
            boolean opened = currentScreen != null && currentScreen != previousScreen;
            LOGGER.info("[CinematicCompat] EMI {} request finished; page opened: {} ({} -> {}).",
                    uses ? "uses" : "recipes", opened,
                    previousScreen == null ? "null" : previousScreen.getClass().getName(),
                    currentScreen == null ? "null" : currentScreen.getClass().getName());

            if (!opened) {
                // EMI does not change screens when the selected item has no matching pages.
                // Let the original TMRV/JEI adapter handle the request instead of swallowing the click.
                return false;
            }

            restoreParentScreen(loader, previousScreen);
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            warnOnce("Could not open the native EMI recipe page from the field guide.", exception);
            return false;
        }
    }

    /**
     * EMI creates an InventoryScreen when its API is called over a non-container screen.
     * Replace that temporary history entry with the Cinematic Interactions screen so closing
     * the EMI recipe page returns to the still-running workstation scene.
     */
    private static void restoreParentScreen(ClassLoader loader, Object previousScreen) {
        if (previousScreen == null) return;
        try {
            Class<?> history = Class.forName("dev.emi.emi.runtime.EmiHistory", true, loader);
            invokeStatic(history, "clear");
            invokeStatic(history, "push", previousScreen);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            LOGGER.debug("[CinematicCompat] Could not restore the previous screen in EMI history.", exception);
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
        int matchedCategories = 0;
        for (Object category : iterable) {
            boolean matches = false;

            // Prefer a stable category-id mapping for vanilla workstations. This avoids depending on the
            // workstation lookup bridge when asking for the standard crafting table.
            try {
                matches = matchesVanillaStationCategory(station, category);
            } catch (ReflectiveOperationException | RuntimeException exception) {
                LOGGER.debug("[CinematicCompat] Could not inspect EMI category id.", exception);
            }

            // Modded workstations are resolved through EMI's native workstation list.
            if (!matches) {
                try {
                    matches = usesStation(manager, category, station);
                } catch (ReflectiveOperationException | RuntimeException exception) {
                    LOGGER.debug("[CinematicCompat] Could not inspect EMI workstations for one category.", exception);
                }
            }
            if (!matches) continue;

            matchedCategories++;
            try {
                Object entries = invoke(manager, "getRecipes", category);
                if (entries instanceof Iterable<?> recipeIterable) {
                    for (Object recipe : recipeIterable) {
                        recipes.add(new RecipeRef(category, recipe));
                    }
                }
            } catch (ReflectiveOperationException | RuntimeException exception) {
                LOGGER.warn("[CinematicCompat] Could not read recipes for matched EMI category.", exception);
            }
        }

        LOGGER.info("[CinematicCompat] EMI matched {} category(s) and returned {} recipe(s) for station '{}'.",
                matchedCategories, recipes.size(), station.getHoverName().getString());
        return recipes;
    }

    private static boolean matchesVanillaStationCategory(ItemStack station, Object category)
            throws ReflectiveOperationException {
        String categoryId = String.valueOf(invoke(category, "getId"));

        if (station.is(Items.CRAFTING_TABLE)) return categoryId.equals("minecraft:crafting");
        if (station.is(Items.FURNACE)) return categoryId.equals("minecraft:smelting");
        if (station.is(Items.BLAST_FURNACE)) return categoryId.equals("minecraft:blasting");
        if (station.is(Items.SMOKER)) return categoryId.equals("minecraft:smoking");
        if (station.is(Items.CAMPFIRE) || station.is(Items.SOUL_CAMPFIRE)) {
            return categoryId.equals("minecraft:campfire_cooking");
        }
        if (station.is(Items.STONECUTTER)) return categoryId.equals("minecraft:stonecutting");
        if (station.is(Items.SMITHING_TABLE)) return categoryId.equals("minecraft:smithing");
        if (station.is(Items.ANVIL) || station.is(Items.CHIPPED_ANVIL) || station.is(Items.DAMAGED_ANVIL)) {
            return categoryId.equals("emi:anvil_repairing");
        }
        if (station.is(Items.BREWING_STAND)) return categoryId.equals("minecraft:brewing");
        if (station.is(Items.GRINDSTONE)) return categoryId.equals("emi:grinding");
        if (station.is(Items.COMPOSTER)) return categoryId.equals("emi:composting");
        return false;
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
                    if (!workstationStack.isEmpty() && ItemStack.isSameItem(workstationStack, station)) {
                        return true;
                    }
                }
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
        Object previousScreen = Minecraft.getInstance().screen;
        LOGGER.info("[CinematicCompat] Opening EMI recipe '{}' from the field guide.", recipeId(recipe));
        invokeEmi(emiApi, "displayRecipe", recipe);
        Object currentScreen = Minecraft.getInstance().screen;
        boolean opened = currentScreen != null && currentScreen != previousScreen;
        LOGGER.info("[CinematicCompat] EMI recipe request finished; page opened: {} ({} -> {}).",
                opened,
                previousScreen == null ? "null" : previousScreen.getClass().getName(),
                currentScreen == null ? "null" : currentScreen.getClass().getName());
        if (opened) {
            restoreParentScreen(loader, previousScreen);
        }
    }

    /**
     * Spatial GUI must leave EMI's recipe viewer in the ordinary GUI coordinate space
     * only while a Cinematic Interactions scene is active.
     *
     * The opening-depth flag covers EMI's synchronous transition through its temporary
     * InventoryScreen. The active-screen check remains true after that transition has
     * completed, because Spatial GUI also overrides mouse coordinates and GUI scaling
     * when it sees an otherwise hookable current screen. Requiring an active scene keeps
     * normal EMI recipe screens opened from the player's inventory under Spatial GUI.
     */
    public static boolean isEmiScreenOpening() {
        if (!CinematicCompatClientHooks.isSceneActive()) {
            return false;
        }

        if (emiScreenOpeningDepth > 0) {
            return true;
        }

        Object screen = Minecraft.getInstance().screen;
        if (screen == null) {
            return false;
        }

        String className = screen.getClass().getName();
        return className.startsWith("dev.emi.emi.screen.RecipeScreen")
                || className.startsWith("dev.emi.emi.screen.BoMScreen")
                || className.startsWith("dev.emi.emi.screen.EmiScreen");
    }

    private static Object invokeEmi(Class<?> type, String name, Object... args) throws ReflectiveOperationException {
        emiScreenOpeningDepth++;
        try {
            return invokeStatic(type, name, args);
        } finally {
            emiScreenOpeningDepth--;
        }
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
