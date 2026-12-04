package ru.heeyyooy.cinematiccompat.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.item.WritableBookItem;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.OptionalInt;
import java.util.function.Supplier;

/**
 * Supplies the target payload when Cinematic Interactions falls back to opening
 * the station's normal menu because a lectern scene cannot be played.
 */
@Pseudo
@Mixin(targets = "dev.dyslexic.cinematic.station.Sessions", remap = false)
public abstract class SessionsLecternDataMixin {
    @Redirect(
            method = "openWindow",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/level/ServerPlayer;openMenu(Lnet/minecraft/world/MenuProvider;)Ljava/util/OptionalInt;"
            ),
            remap = false
    )
    private static OptionalInt cinematiccompat$sendLecternTargetWhenNeeded(
            ServerPlayer menuPlayer,
            MenuProvider provider,
            ServerPlayer originalPlayer,
            BlockPos pos,
            @Coerce Object kind,
            int slot) {
        BlockEntity blockEntity = originalPlayer.level().getBlockEntity(pos);
        if (blockEntity instanceof LecternBlockEntity lectern
                && lectern.getBook().getItem() instanceof WritableBookItem
                && cinematiccompat$isAmendmentsLecternEditorEnabled()) {
            return menuPlayer.openMenu(provider, buffer -> {
                buffer.writeBoolean(true);
                buffer.writeBlockPos(pos);
            });
        }
        return menuPlayer.openMenu(provider);
    }

    private static boolean cinematiccompat$isAmendmentsLecternEditorEnabled() {
        try {
            Class<?> configs = Class.forName(
                    "net.mehvahdjukaar.amendments.configs.CommonConfigs",
                    true,
                    SessionsLecternDataMixin.class.getClassLoader());
            Object value = configs.getField("LECTERN_STUFF").get(null);
            return value instanceof Supplier<?> supplier && Boolean.TRUE.equals(supplier.get());
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
            return false;
        }
    }
}
