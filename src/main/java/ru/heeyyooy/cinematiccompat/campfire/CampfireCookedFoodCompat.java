package ru.heeyyooy.cinematiccompat.campfire;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import org.slf4j.Logger;
import ru.heeyyooy.cinematiccompat.mixin.CampfireBlockEntityAccessor;

import java.lang.reflect.Method;

/**
 * Keeps completed campfire-cooking results in their original campfire slots
 * while a Cinematic Interactions CAMPFIRE session is active.
 *
 * CampfireStation already renders the block entity's four item slots and
 * CampfireActions.handle() already lets the player take a slot with an empty
 * cursor. We preserve that native interaction instead of spawning loose items.
 */
public final class CampfireCookedFoodCompat {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static volatile boolean lookupAttempted;
    private static volatile boolean lookupWarningLogged;
    private static volatile boolean preservationLogged;

    private static Method getSessionMethod;
    private static Method sessionPosMethod;
    private static Method sessionKindMethod;
    private static Method sessionDimensionMethod;

    private static final ThreadLocal<PendingCookedFood> PENDING = new ThreadLocal<>();

    private CampfireCookedFoodCompat() {
    }

    /**
     * Captures a cooking result before Minecraft/Cinematic Interactions drops it.
     *
     * @return true when the result should remain in the campfire instead of being dropped
     */
    public static boolean capture(
            Level level,
            BlockPos pos,
            CampfireBlockEntity campfire,
            int slot,
            ItemStack cookedStack
    ) {
        PENDING.remove();

        if (!(level instanceof ServerLevel serverLevel)
                || campfire == null
                || cookedStack == null
                || cookedStack.isEmpty()
                || !isCampfireSceneActive(serverLevel, pos)) {
            return false;
        }

        PENDING.set(new PendingCookedFood(campfire, slot, cookedStack.copy()));
        return true;
    }

    /**
     * Replaces the original EMPTY assignment immediately following the suppressed
     * drop with the cooked result. The cooking timer is cleared so the cooked item
     * remains available for the native campfire click-to-take action.
     *
     * The method returns the same old-value result as NonNullList.set().
     */
    public static Object keepCookedResult(
            NonNullList<ItemStack> items,
            int slot,
            Object replacement,
            CampfireBlockEntity campfire
    ) {
        PendingCookedFood pending = PENDING.get();
        if (pending == null) {
            return items.set(slot, (ItemStack) replacement);
        }

        if (pending.campfire() != campfire
                || (pending.slot() >= 0 && pending.slot() != slot)
                || !(replacement instanceof ItemStack requested)
                || !requested.isEmpty()
                || slot < 0
                || slot >= items.size()) {
            PENDING.remove();
            return items.set(slot, (ItemStack) replacement);
        }

        PENDING.remove();

        CampfireBlockEntityAccessor access = (CampfireBlockEntityAccessor) campfire;
        int[] cookingProgress = access.cinematiccompat$getCookingProgress();
        int[] cookingTime = access.cinematiccompat$getCookingTime();
        if (slot < cookingProgress.length) {
            cookingProgress[slot] = 0;
        }
        if (slot < cookingTime.length) {
            cookingTime[slot] = 0;
        }

        ItemStack cookedStack = pending.stack().copy();
        Object previous = items.set(slot, cookedStack);
        campfire.setChanged();

        if (!preservationLogged) {
            preservationLogged = true;
            LOGGER.info("[CinematicCompat] Completed campfire food now stays on the campfire during the CAMPFIRE scene and can be taken with a click.");
        }

        return previous;
    }

    private static boolean isCampfireSceneActive(ServerLevel level, BlockPos pos) {
        if (pos == null || !resolveSessionApi()) {
            return false;
        }

        try {
            for (ServerPlayer player : level.players()) {
                Object session = getSessionMethod.invoke(null, player);
                if (session == null) {
                    continue;
                }

                Object kind = sessionKindMethod.invoke(session);
                if (kind == null || !"CAMPFIRE".equals(kind.toString())) {
                    continue;
                }

                Object sessionPos = sessionPosMethod.invoke(session);
                Object dimension = sessionDimensionMethod.invoke(session);
                if (pos.equals(sessionPos) && level.dimension().equals(dimension)) {
                    return true;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            warnLookup(exception);
        }

        return false;
    }

    private static boolean resolveSessionApi() {
        if (lookupAttempted) {
            return getSessionMethod != null;
        }

        synchronized (CampfireCookedFoodCompat.class) {
            if (lookupAttempted) {
                return getSessionMethod != null;
            }

            try {
                ClassLoader loader = CampfireCookedFoodCompat.class.getClassLoader();
                Class<?> sessions = Class.forName(
                        "dev.dyslexic.cinematic.station.Sessions",
                        false,
                        loader
                );
                getSessionMethod = sessions.getMethod("get", ServerPlayer.class);

                Class<?> session = Class.forName(
                        "dev.dyslexic.cinematic.station.Sessions$Session",
                        false,
                        loader
                );
                sessionPosMethod = session.getMethod("pos");
                sessionKindMethod = session.getMethod("kind");
                sessionDimensionMethod = session.getMethod("dimension");
            } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
                warnLookup(exception);
            } finally {
                lookupAttempted = true;
            }
        }

        return getSessionMethod != null;
    }

    private static void warnLookup(Throwable exception) {
        if (lookupWarningLogged) {
            return;
        }
        lookupWarningLogged = true;
        LOGGER.warn("[CinematicCompat] Could not query the active Cinematic Interactions campfire session; completed food will use the default drop behavior.", exception);
    }

    private record PendingCookedFood(
            CampfireBlockEntity campfire,
            int slot,
            ItemStack stack
    ) {
    }
}
