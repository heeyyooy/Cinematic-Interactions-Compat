package ru.heeyyooy.cinematiccompat.client;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

import java.io.File;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;

/**
 * Removes stale item references from EMI's persistent data before EMI deserializes it.
 *
 * The registry lookup mirrors EMI's ItemEmiStackSerializer: it queries EmiPort's item
 * registry and checks the Optional returned by getEntry(id). This ensures that the cleanup
 * uses the exact same registry lookup as the failing deserializer.
 */
public final class EmiPersistentDataCompatHooks {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new Gson().newBuilder().setPrettyPrinting().create();

    private EmiPersistentDataCompatHooks() {
    }

    /**
     * Called immediately before EmiPersistentData.load() reads emi.json.
     * This runs after EMI has registered its ingredient serializers.
     */
    public static void sanitizePersistentData() {
        Path file = emiPersistentDataFile();
        if (!Files.isRegularFile(file)) {
            LOGGER.info("[CinematicCompat] EMI persistent-data cleanup ran; emi.json was not found at {}.",
                    file);
            return;
        }

        Path temporaryFile = null;
        int[] removedReferences = {0};
        int[] checkedReferences = {0};
        try {
            JsonElement parsed;
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                parsed = JsonParser.parseReader(reader);
            }
            if (parsed == null || !parsed.isJsonObject()) {
                LOGGER.warn("[CinematicCompat] EMI persistent-data cleanup skipped: emi.json is not a JSON object.");
                return;
            }

            JsonObject root = parsed.getAsJsonObject();
            boolean changed = sanitizeFavorites(root, checkedReferences, removedReferences);
            changed |= sanitizeStackArray(root, "lookup_history", checkedReferences, removedReferences);
            changed |= sanitizeStackArray(root, "hidden_stacks", checkedReferences, removedReferences);

            if (!changed) {
                LOGGER.info("[CinematicCompat] Checked {} saved EMI item reference(s); none were missing. File: {}.",
                        checkedReferences[0], file);
                return;
            }

            temporaryFile = Files.createTempFile(file.getParent(), "emi-cinematiccompat-", ".tmp");
            try (Writer writer = Files.newBufferedWriter(temporaryFile, StandardCharsets.UTF_8)) {
                GSON.toJson(root, writer);
            }

            try {
                Files.move(temporaryFile, file,
                        StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporaryFile, file, StandardCopyOption.REPLACE_EXISTING);
            }
            temporaryFile = null;

            LOGGER.warn("[CinematicCompat] Removed {} missing item reference(s) from EMI persistent data "
                            + "after checking {} reference(s). File: {}.",
                    removedReferences[0], checkedReferences[0], file);
        } catch (Exception exception) {
            // Never prevent EMI from loading its original data if cleanup is not possible.
            LOGGER.error("[CinematicCompat] Could not clean stale item references from {}.", file, exception);
        } finally {
            if (temporaryFile != null) {
                try {
                    Files.deleteIfExists(temporaryFile);
                } catch (Exception ignored) {
                    // A leftover temporary file is harmless; the original emi.json remains intact.
                }
            }
        }
    }

    private static Path emiPersistentDataFile() {
        // Use the exact File instance EMI itself reads, rather than assuming a launcher working directory.
        try {
            Class<?> dataClass = Class.forName("dev.emi.emi.runtime.EmiPersistentData", false,
                    EmiPersistentDataCompatHooks.class.getClassLoader());
            Object file = dataClass.getField("FILE").get(null);
            if (file instanceof File emiFile) {
                return emiFile.toPath().toAbsolutePath();
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            // Fall back to the same relative file path used by EMI.
        }
        return Path.of("emi.json").toAbsolutePath();
    }

    private static boolean sanitizeFavorites(
            JsonObject root, int[] checkedReferences, int[] removedReferences) {
        JsonElement element = root.get("favorites");
        if (element == null || !element.isJsonArray()) {
            return false;
        }

        JsonArray favorites = element.getAsJsonArray();
        boolean changed = false;
        for (int i = favorites.size() - 1; i >= 0; i--) {
            JsonElement favorite = favorites.get(i);
            if (!favorite.isJsonObject()) {
                continue;
            }

            JsonElement stack = favorite.getAsJsonObject().get("stack");
            if (stack != null && !sanitizeIngredient(stack, checkedReferences, removedReferences)) {
                favorites.remove(i);
                changed = true;
            }
        }
        return changed;
    }

    private static boolean sanitizeStackArray(
            JsonObject root, String key, int[] checkedReferences, int[] removedReferences) {
        JsonElement element = root.get(key);
        if (element == null || !element.isJsonArray()) {
            return false;
        }

        JsonArray stacks = element.getAsJsonArray();
        boolean changed = false;
        for (int i = stacks.size() - 1; i >= 0; i--) {
            if (!sanitizeIngredient(stacks.get(i), checkedReferences, removedReferences)) {
                stacks.remove(i);
                changed = true;
            }
        }
        return changed;
    }

    /**
     * Returns false only when this serialized ingredient itself is no longer usable.
     * For list ingredients, valid members are retained while invalid members are removed.
     */
    private static boolean sanitizeIngredient(
            JsonElement element, int[] checkedReferences, int[] removedReferences) {
        if (element == null || element.isJsonNull()) {
            return true;
        }

        if (element.isJsonPrimitive()) {
            if (!element.getAsJsonPrimitive().isString()) {
                return true;
            }
            return sanitizeSerializedString(element.getAsString(), checkedReferences, removedReferences);
        }

        if (element.isJsonArray()) {
            return sanitizeArray(element.getAsJsonArray(), checkedReferences, removedReferences);
        }

        if (!element.isJsonObject()) {
            return true;
        }

        JsonObject object = element.getAsJsonObject();
        String type = object.has("type") && object.get("type").isJsonPrimitive()
                ? object.get("type").getAsString()
                : "";

        if ("item".equals(type) || "emi:item".equals(type)) {
            JsonElement idElement = object.has("id") ? object.get("id") : object.get("item");
            checkedReferences[0]++;
            if (idElement == null || !idElement.isJsonPrimitive()
                    || !isRegisteredItem(idElement.getAsString())) {
                removedReferences[0]++;
                return false;
            }
        }

        if ("list".equals(type)) {
            JsonElement ingredients = object.get("ingredients");
            if (ingredients == null || !ingredients.isJsonArray()
                    || !sanitizeArray(ingredients.getAsJsonArray(), checkedReferences, removedReferences)) {
                removedReferences[0]++;
                return false;
            }
        }

        // A missing remainder should not invalidate the item that contains it.
        JsonElement remainder = object.get("remainder");
        if (remainder != null && !sanitizeIngredient(remainder, checkedReferences, removedReferences)) {
            object.remove("remainder");
        }
        return true;
    }

    private static boolean sanitizeArray(
            JsonArray array, int[] checkedReferences, int[] removedReferences) {
        for (int i = array.size() - 1; i >= 0; i--) {
            if (!sanitizeIngredient(array.get(i), checkedReferences, removedReferences)) {
                array.remove(i);
            }
        }
        return !array.isEmpty();
    }

    private static boolean sanitizeSerializedString(
            String serialized, int[] checkedReferences, int[] removedReferences) {
        String itemPrefix = "item:";
        if (!serialized.startsWith(itemPrefix)) {
            return true;
        }

        String id = serialized.substring(itemPrefix.length());
        int componentStart = id.indexOf('{');
        if (componentStart >= 0) {
            id = id.substring(0, componentStart);
        }

        checkedReferences[0]++;
        if (!isRegisteredItem(id)) {
            removedReferences[0]++;
            return false;
        }
        return true;
    }

    public static boolean isRegisteredItem(ResourceLocation id) {
        return id != null && isRegisteredItem(id.toString());
    }

    private static boolean isRegisteredItem(String value) {
        ResourceLocation id = ResourceLocation.tryParse(value);
        if (id == null) {
            return false;
        }

        // Mirror ItemEmiStackSerializer.create() exactly when EMI is available.
        try {
            Class<?> emiPort = Class.forName("dev.emi.emi.EmiPort", false,
                    EmiPersistentDataCompatHooks.class.getClassLoader());
            Method getRegistry = emiPort.getMethod("getItemRegistry");
            if (Modifier.isStatic(getRegistry.getModifiers())) {
                Object registry = getRegistry.invoke(null);
                for (Method method : registry.getClass().getMethods()) {
                    if (method.getName().equals("getEntry")
                            && method.getParameterCount() == 1
                            && method.getParameterTypes()[0].isInstance(id)) {
                        Object result = method.invoke(registry, id);
                        if (result instanceof Optional<?> optional) {
                            return optional.isPresent();
                        }
                    }
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            // Use Minecraft's item registry when EMI's platform bridge is unavailable.
        }

        return BuiltInRegistries.ITEM.getOptional(id).isPresent();
    }

    /** Supplies EMI's EMPTY stack to optional-dependency mixins without linking EMI classes. */
    public static Object emptyEmiStack() {
        try {
            Class<?> emiStack = Class.forName("dev.emi.emi.api.stack.EmiStack", true,
                    EmiPersistentDataCompatHooks.class.getClassLoader());
            return emiStack.getField("EMPTY").get(null);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            throw new IllegalStateException("Could not access EmiStack.EMPTY", exception);
        }
    }
}
