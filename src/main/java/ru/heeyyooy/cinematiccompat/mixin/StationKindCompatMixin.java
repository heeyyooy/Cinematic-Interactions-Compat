package ru.heeyyooy.cinematiccompat.mixin;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CrafterBlock;
import net.minecraft.world.level.block.ChiseledBookShelfBlock;
import net.minecraft.world.level.block.CraftingTableBlock;
import net.minecraft.world.level.block.EnchantingTableBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Adds modded workstation blocks to Cinematic Interactions' own station classifier.
 * The target mod is referenced by name so the original mod JAR is not bundled or
 * needed as a compile-time library. The hard dependency is declared in mods.toml.
 */
@Pseudo
@Mixin(targets = "dev.dyslexic.cinematic.station.StationKind", remap = false)
public abstract class StationKindCompatMixin {
    @Inject(method = "of", at = @At("RETURN"), cancellable = true, remap = false)
    private static void cinematiccompat$recognizeModdedWorkstations(
            BlockState state, CallbackInfoReturnable<Object> cir) {
        // These blocks inherit CraftingTableBlock but are not ordinary 3x3 workstations.
        // Leave their original right-click behavior and menus entirely to the owning game/mod.
        if (cinematiccompat$isExcludedWorkstation(state)) {
            cir.setReturnValue(null);
            return;
        }

        if (cir.getReturnValue() != null) {
            return;
        }

        String kind = cinematiccompat$classify(state);
        if (kind != null) {
            cir.setReturnValue(cinematiccompat$stationKind(kind));
        }
    }

    private static Object cinematiccompat$stationKind(String name) {
        try {
            Class<?> type = Class.forName(
                    "dev.dyslexic.cinematic.station.StationKind",
                    false,
                    StationKindCompatMixin.class.getClassLoader());
            @SuppressWarnings({"rawtypes", "unchecked"})
            Object value = Enum.valueOf((Class<? extends Enum>) type.asSubclass(Enum.class), name);
            return value;
        } catch (ReflectiveOperationException | IllegalArgumentException exception) {
            throw new IllegalStateException("Cinematic Interactions station kind is unavailable: " + name, exception);
        }
    }

    private static boolean cinematiccompat$isExcludedWorkstation(BlockState state) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        String namespace = id.getNamespace();
        String path = id.getPath();

        // Runes 1.3.2's altar extends CraftingTableBlock, but opens its own
        // RuneCraftingScreenHandler (a custom ForgingScreenHandler), not the vanilla
        // 3x3 crafting menu that Cinematic Interactions' TABLE scene operates on.
        if (namespace.equals("runes") && path.equals("crafting_altar")) {
            return true;
        }

        // The vanilla Fletching Table also extends CraftingTableBlock, despite
        // having no crafting menu. Do not start a TABLE scene for it.
        return path.equals("fletching_table");
    }

    private static String cinematiccompat$classify(BlockState state) {
        var block = state.getBlock();

        // Carved Wood's CWCrafterBlock extends CrafterBlock and its custom
        // block entity extends CrafterBlockEntity, so the native CRAFTER
        // scene can operate on it unchanged.
        if (block instanceof CrafterBlock
                && state.hasProperty(BlockStateProperties.ORIENTATION)) {
            return "CRAFTER";
        }
        // Carved Wood's normal and soul campfires subclass CampfireBlock.
        // Class-based recognition avoids relying on an optional tag entry.
        if (block instanceof CampfireBlock) {
            return "CAMPFIRE";
        }
        if (block instanceof CraftingTableBlock) {
            return "TABLE";
        }
        if (block instanceof AbstractFurnaceBlock && state.hasProperty(AbstractFurnaceBlock.FACING)) {
            return "FURNACE";
        }
        if (block instanceof EnchantingTableBlock) {
            return "ENCHANTING";
        }
        if (block instanceof AnvilBlock && state.hasProperty(AnvilBlock.FACING)) {
            return "ANVIL";
        }
        if (block instanceof LecternBlock
                && state.hasProperty(LecternBlock.HAS_BOOK)
                && state.hasProperty(HorizontalDirectionalBlock.FACING)) {
            return "LECTERN";
        }
        if (block instanceof ChiseledBookShelfBlock
                && state.hasProperty(HorizontalDirectionalBlock.FACING)) {
            return "CHISELED_BOOKSHELF";
        }

        // Goety's DarkAnvilBlock extends FallingBlock instead of AnvilBlock.
        // Its three damage stages share the horizontal FACING property and
        // its DarkAnvilMenu extends AnvilMenu, so the native ANVIL scene can
        // handle all stages without replacing Goety's own menu or mechanics.
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
        String namespace = id.getNamespace();
        String path = id.getPath();

        if (namespace.equals("goety")
                && (path.equals("dark_anvil")
                || path.equals("chipped_dark_anvil")
                || path.equals("damaged_dark_anvil"))
                && state.hasProperty(HorizontalDirectionalBlock.FACING)) {
            return "ANVIL";
        }

        // Every Compat variants may use wrapper blocks rather than vanilla subclasses.
        if (namespace.equals("everycomp") || namespace.equals("carved_wood")) {
            if (path.contains("crafting_table")) {
                return "TABLE";
            }
            if (path.contains("lectern")
                    && state.hasProperty(LecternBlock.HAS_BOOK)
                    && state.hasProperty(HorizontalDirectionalBlock.FACING)) {
                return "LECTERN";
            }
            if (path.contains("chiseled_bookshelf")
                    && state.hasProperty(HorizontalDirectionalBlock.FACING)) {
                return "CHISELED_BOOKSHELF";
            }
        }

        if (namespace.equals("quark") && path.contains("furnace")
                && state.hasProperty(AbstractFurnaceBlock.FACING)) {
            return "FURNACE";
        }
        if (namespace.equals("easyanvils") && path.contains("anvil")
                && state.hasProperty(AnvilBlock.FACING)) {
            return "ANVIL";
        }
        if (namespace.equals("easymagic")
                && (path.contains("enchanting_table") || path.contains("enchantment_table"))) {
            return "ENCHANTING";
        }
        if (namespace.equals("caverns_and_chasms") && path.contains("bejeweled_anvil")
                && state.hasProperty(AnvilBlock.FACING)) {
            return "ANVIL";
        }
        return null;
    }
}
