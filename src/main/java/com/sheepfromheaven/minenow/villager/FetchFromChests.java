package com.sheepfromheaven.minenow.villager;

import com.google.common.collect.ImmutableMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A working villager that lacks what its job runs on, its tool or a supply, while one of its chests (home or workshop)
 * holds it, walks there and takes it ({@link Unloading#chestWithWhatItNeeds}). Jobs only look at what is on the
 * villager, and unloading is the only other time it opens a chest, so goods that ended up in a chest stayed there.
 * It waits for the job and errand behaviours to finish what they are doing, like {@link SeekShelter}.
 */
public class FetchFromChests extends Behavior<Villager> {
    private static final double REACH = 2.0;
    private static final int GIVE_UP_AFTER_TICKS = 600;
    private static final int RECHECK = 40;

    private @Nullable BlockPos chest;
    private long since;
    private long nextStart;

    public FetchFromChests() {
        super(ImmutableMap.of(
                MemoryModuleType.JOB_SITE, MemoryStatus.VALUE_PRESENT,
                MemoryModuleType.WALK_TARGET, MemoryStatus.REGISTERED
        ), GIVE_UP_AFTER_TICKS + 20);
    }

    @Override
    protected boolean checkExtraStartConditions(ServerLevel level, Villager body) {
        if (level.getGameTime() < nextStart) return false;
        nextStart = level.getGameTime() + RECHECK;
        if (!working(body) || SeekShelter.busy(body)) return false;
        chest = Unloading.chestWithWhatItNeeds(level, body).orElse(null);
        return chest != null;
    }

    @Override
    protected void start(ServerLevel level, Villager body, long timestamp) {
        since = timestamp;
        walk(body);
    }

    @Override
    protected boolean canStillUse(ServerLevel level, Villager body, long timestamp) {
        return chest != null && working(body) && timestamp - since < GIVE_UP_AFTER_TICKS && !SeekShelter.busyApartFrom(body, "FetchFromChests");
    }

    @Override
    protected void tick(ServerLevel level, Villager body, long timestamp) {
        if (chest == null) return;
        if (body.distanceToSqr(Vec3.atBottomCenterOf(chest)) <= REACH * REACH && Math.abs(chest.getY() - body.getY()) <= 1.5) {
            Unloading.fetchFrom(level, body, chest);
            chest = null;
        } else if (!Walking.towards(body, chest)) {
            walk(body);
        }
    }

    @Override
    protected void stop(ServerLevel level, Villager body, long timestamp) {
        chest = null;
        body.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
    }

    private void walk(Villager body) {
        if (chest != null) body.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(chest, 0.5F, 1));
    }

    private static boolean working(Villager body) {
        return !body.isBaby() && !body.isTrading() && !body.isSleeping() && body.getBrain().isActive(Activity.WORK);
    }
}
