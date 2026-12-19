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

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Removes stale item references from EMI's persistent data before EMI deserializes it.
 *
 * EMI stores lookup history, favorites and hidden stacks in emi.json. When a mod is removed,
 * entries for its items can remain in that file. EMI then attempts to resolve those missing
 * registry ids during reload and logs a NoSuchElementException for every stale entry.
 *
 * Only references to items that are no longer registered are removed. Valid entries and all
 * unrelated EMI data are preserved.
 */
public final class EmiPersistentDataCompatHooks {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new Gson().newBuilder().setPrettyPrinting().create();

    private EmiPersistentDataCompatHooks() {
    }

    /**
     * Called immediately before EmiPersistentData.load() reads emi.json.
     * This runs after Minecraft registries and EMI's recipe registry are available.
     */
    public static void sanitizePersistentData() {
        Path file = Path.of("emi.json").toAbsolutePath();
        if (!Files.isRegularFile(file)) {
            return;
        }

        Path temporaryFile = null;
        try {
            JsonElement parsed;
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                parsed = JsonParser.parseReader(reader);
            }
            if (parsed == null || !parsed.isJsonObject()) {
                return;
            }

            JsonObject root = parsed.getAsJsonObject();
            int[] removedReferences = {0};
            boolean changed = sanitizeFavorites(root, removedReferences);
            changed |= sanitizeStackArray(root, "lookup_history", removedReferences);
            changed |= sanitizeStackArray(root, "hidden_stacks", removedReferences);

            if (!changed) {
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

            LOGGER.info("[CinematicCompat] Removed {} stale item reference(s) from EMI persistent data.",
                    removedReferences[0]);
        } catch (Exception exception) {
            // Never prevent EMI from loading its original data if cleanup is not possible.
            LOGGER.warn("[CinematicCompat] Could not clean stale item references from emi.json.", exception);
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

    private static boolean sanitizeFavorites(JsonObject root, int[] removedReferences) {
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
            if (stack != null && !sanitizeIngredient(stack, removedReferences)) {
                favorites.remove(i);
                changed = true;
            }
        }
        return changed;
    }

    private static boolean sanitizeStackArray(JsonObject root, String key, int[] removedReferences) {
        JsonElement element = root.get(key);
        if (element == null || !element.isJsonArray()) {
            return false;
        }

        JsonArray stacks = element.getAsJsonArray();
        boolean changed = false;
        for (int i = stacks.size() - 1; i >= 0; i--) {
            if (!sanitizeIngredient(stacks.get(i), removedReferences)) {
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
    private static boolean sanitizeIngredient(JsonElement element, int[] removedReferences) {
        if (element == null || element.isJsonNull()) {
            return true;
        }

        if (element.isJsonPrimitive()) {
            if (!element.getAsJsonPrimitive().isString()) {
                return true;
            }
            return sanitizeSerializedString(element.getAsString(), removedReferences);
        }

        if (element.isJsonArray()) {
            return sanitizeArray(element.getAsJsonArray(), removedReferences);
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
            if (idElement == null || !idElement.isJsonPrimitive()
                    || !isRegisteredItem(idElement.getAsString())) {
                removedReferences[0]++;
                return false;
            }
        }

        if ("list".equals(type)) {
            JsonElement ingredients = object.get("ingredients");
            if (ingredients == null || !ingredients.isJsonArray()
                    || !sanitizeArray(ingredients.getAsJsonArray(), removedReferences)) {
                removedReferences[0]++;
                return false;
            }
        }

        // A missing remainder should not invalidate the item that contains it.
        JsonElement remainder = object.get("remainder");
        if (remainder != null && !sanitizeIngredient(remainder, removedReferences)) {
            object.remove("remainder");
        }
        return true;
    }

    private static boolean sanitizeArray(JsonArray array, int[] removedReferences) {
        for (int i = array.size() - 1; i >= 0; i--) {
            if (!sanitizeIngredient(array.get(i), removedReferences)) {
                array.remove(i);
            }
        }
        return !array.isEmpty();
    }

    private static boolean sanitizeSerializedString(String serialized, int[] removedReferences) {
        String itemPrefix = "item:";
        if (!serialized.startsWith(itemPrefix)) {
            return true;
        }

        String id = serialized.substring(itemPrefix.length());
        int componentStart = id.indexOf('{');
        if (componentStart >= 0) {
            id = id.substring(0, componentStart);
        }

        if (!isRegisteredItem(id)) {
            removedReferences[0]++;
            return false;
        }
        return true;
    }

    private static boolean isRegisteredItem(String value) {
        ResourceLocation id = ResourceLocation.tryParse(value);
        return id != null && BuiltInRegistries.ITEM.getOptional(id).isPresent();
    }
}
