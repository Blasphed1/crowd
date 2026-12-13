package dev.smp.crowdsim;

import dev.smp.crowdsim.ai.ActorSpatialGrid;
import dev.smp.crowdsim.world.BitPackedChunkCache;
import dev.smp.crowdsim.world.CollisionKind;
import dev.smp.crowdsim.world.CollisionWorldCache;
import dev.smp.crowdsim.state.CrowdArena;
import dev.smp.crowdsim.state.CrowdState;
import dev.smp.crowdsim.ai.HumanMovementKernel;
import dev.smp.crowdsim.ai.PlayerSnapshot;
import dev.smp.crowdsim.state.RuntimeCapacity;
import dev.smp.crowdsim.net.ViewerScheduler;
import dev.smp.crowdsim.net.ViewerState;
import com.sun.management.ThreadMXBean;
import java.lang.management.ManagementFactory;
import java.util.Arrays;

public final class CrowdStressHarness {
    private static final int DEFAULT_ACTORS = 10_240;
    private static final int VIEWER_COUNT = 20;
    private static final int WARMUP_TICKS = 2_000;
    private static final int MEASURED_TICKS = 10_000;
    private static final long MAX_P999_NANOS = 3_000_000L;

    private CrowdStressHarness() {
    }

    public static void main(String[] args) {
        int actorsCount = parseActors(args);
        int combatActors = Math.max(1, actorsCount / 5);
        int actors = actorsCount;
        CrowdArena arena = new CrowdArena(actors);
        HumanMovementKernel kernel = new HumanMovementKernel(actors);
        ActorSpatialGrid viewerGrid = new ActorSpatialGrid(actors);
        CollisionWorldCache collision = flatWorld(actors);
        CollisionWorldCache[] worlds = {collision};
        ViewerState[] viewers = new ViewerState[VIEWER_COUNT];
        ViewerScheduler[] schedulers = new ViewerScheduler[VIEWER_COUNT];
        PlayerSnapshot players = new PlayerSnapshot(VIEWER_COUNT);
        for (int i = 0; i < viewers.length; i++) {
            viewers[i] = new ViewerState(actors);
            viewers[i].x = 20 + (i % 5) * 10;
            viewers[i].z = 20 + (i / 5) * 10;
            viewers[i].y = 65;
            viewers[i].lookZ = 1;
            schedulers[i] = new ViewerScheduler(actors);
            players.add(10_000 + i, 0, viewers[i].x, viewers[i].y, viewers[i].z);
        }
        arena.current().mortal = arena.next().mortal = false;
        seed(arena.current(), actors, combatActors);
        long tick = 0;
        for (int i = 0; i < WARMUP_TICKS; i++) {
            kernel.step(arena.current(), arena.next(), actors, 0.05f, tick++, worlds, players, players.count);
            arena.swap();
            viewerGrid.rebuild(arena.current(), actors);
            for (int viewer = 0; viewer < viewers.length; viewer++) schedulers[viewer].update(viewers[viewer], arena.current(), actors, viewerGrid, tick);
        }
        long[] durations = new long[MEASURED_TICKS];
        ThreadMXBean allocationBean = allocationBean();
        long threadId = Thread.currentThread().threadId();
        if (allocationBean != null) {
            allocationBean.getThreadAllocatedBytes(threadId);
            allocationBean.getThreadAllocatedBytes(threadId);
        }
        long allocatedBefore = allocationBean == null ? -1L : allocationBean.getThreadAllocatedBytes(threadId);
        for (int i = 0; i < MEASURED_TICKS; i++) {
            kernel.step(arena.current(), arena.next(), actors, 0.05f, tick++, worlds, players, players.count);
            arena.swap();
            viewerGrid.rebuild(arena.current(), actors);
            for (int viewer = 0; viewer < viewers.length; viewer++) schedulers[viewer].update(viewers[viewer], arena.current(), actors, viewerGrid, tick);
        }
        long allocatedAfter = allocationBean == null ? -1L : allocationBean.getThreadAllocatedBytes(threadId);
        long allocated = allocationBean == null ? -1L : allocatedAfter - allocatedBefore;

        for (int i = 0; i < MEASURED_TICKS; i++) {
            long start = System.nanoTime();
            kernel.step(arena.current(), arena.next(), actors, 0.05f, tick++, worlds, players, players.count);
            arena.swap();
            viewerGrid.rebuild(arena.current(), actors);
            for (int viewer = 0; viewer < viewers.length; viewer++) schedulers[viewer].update(viewers[viewer], arena.current(), actors, viewerGrid, tick);
            durations[i] = System.nanoTime() - start;
        }
        Arrays.sort(durations);
        long p50 = percentile(durations, 0.50);
        long p99 = percentile(durations, 0.99);
        long p999 = percentile(durations, 0.999);
        long max = durations[durations.length - 1];

        long maxViewerBytes = 0, maxViewerBudget = 0;
        int minVisible = Integer.MAX_VALUE, maxVisible = 0;
        for (ViewerState viewer : viewers) {
            maxViewerBytes = Math.max(maxViewerBytes, viewer.estimatedBytesPerSecond);
            maxViewerBudget = Math.max(maxViewerBudget, viewer.budget.maxBytesPerSecond());
            minVisible = Math.min(minVisible, viewer.visibleCount);
            maxVisible = Math.max(maxVisible, viewer.visibleCount);
        }
        System.out.printf("actors=%d viewers=%d ticks=%d workload=terrain+pvp+weapon-cooldowns+separation+player-snapshots+scheduler p50=%.3fms p99=%.3fms p99.9=%.3fms max=%.3fms allocated=%s maxViewer=%.2fKiB/s budget=%.2fKiB/s visible=%d..%d%n",
                actors, viewers.length, MEASURED_TICKS, millis(p50), millis(p99), millis(p999), millis(max),
                allocated < 0 ? "UNKNOWN" : allocated + " bytes total", maxViewerBytes / 1024.0,
                maxViewerBudget / 1024.0, minVisible, maxVisible);
        boolean overBudget = false;
        for (ViewerState viewer : viewers) {
            if (viewer.estimatedBytesPerSecond > viewer.budget.maxBytesPerSecond()) overBudget = true;
        }
        if (p999 >= MAX_P999_NANOS || allocated != 0 || overBudget) {
            System.exit(2);
        }
    }

    private static void seed(CrowdState state, int actors, int combatActors) {
        for (int actor = 0; actor < actors; actor++) {
            int gridX = actor & 63;
            int gridZ = actor >>> 6;
            int seed = mix(actor + 1);
            double jitterX = ((seed & 0xffff) / 65_535.0) * 0.4 - 0.2;
            double jitterZ = (((seed >>> 16) & 0xffff) / 65_535.0) * 0.4 - 0.2;
            state.flags[actor] = CrowdState.ACTIVE | (actor < combatActors ? CrowdState.PVP : CrowdState.WANDER);
            state.team[actor] = (short) (actor & 1);
            state.entityId[actor] = actor + 1;
            state.worldIndex[actor] = 0;
            state.y[actor] = 64.0;
            state.randomState[actor] = seed;
            state.x[actor] = gridX * 1.35 + jitterX;
            state.z[actor] = gridZ * 1.35 + jitterZ;
            state.wanderOriginX[actor] = state.x[actor];
            state.wanderOriginZ[actor] = state.z[actor];
            state.wanderRadius[actor] = 6.0;
            state.targetX[actor] = state.x[actor] + jitterX * 2.5;
            state.targetZ[actor] = state.z[actor] + jitterZ * 2.5;
            state.desiredYaw[actor] = ((seed & 0xffff) / 65_535.0f) * 360.0f - 180.0f;
            state.desiredPitch[actor] = ((seed >>> 16) / 65_535.0f) * 70.0f - 35.0f;
            state.reactionTicks[actor] = (short) (actor & 3);
            state.health[actor] = 20.0f;
            state.attackDamage[actor] = 4.0f;
            state.armorPoints[actor] = 12.0f;
            state.armorToughness[actor] = 2.0f;
            state.protectionEpf[actor] = 4.0f;
            state.attackCooldownPeriod[actor] = 12;
            state.weaponDamageByHotbar[actor * CrowdState.HOTBAR_SIZE] = 7.0f;
        }
    }

    private static CollisionWorldCache flatWorld(int actors) {
        CollisionWorldCache cache = new CollisionWorldCache();
        int maxChunkX = 4;
        int maxChunkZ = (int) Math.ceil((((actors + 63) / 64) * 1.35) / 16.0) + 2;
        for (int chunkX = -1; chunkX <= maxChunkX; chunkX++) {
            for (int chunkZ = -1; chunkZ <= maxChunkZ; chunkZ++) {
                BitPackedChunkCache.Builder builder = new BitPackedChunkCache.Builder(0, 128);
                for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) builder.set(x, 63, z, CollisionKind.SOLID);
                cache.putChunk(chunkX, chunkZ, builder.build());
            }
        }
        return cache;
    }

    private static int parseActors(String[] args) {
        int actors = DEFAULT_ACTORS;
        for (String arg : args) {
            if (arg.startsWith("--actors=")) actors = Integer.parseInt(arg.substring("--actors=".length()));
        }
        if (actors < 1 || actors > RuntimeCapacity.MAXIMUM) {
            throw new IllegalArgumentException("--actors must be between 1 and " + RuntimeCapacity.MAXIMUM);
        }
        return actors;
    }

    private static ThreadMXBean allocationBean() {
        java.lang.management.ThreadMXBean bean = ManagementFactory.getThreadMXBean();
        if (bean instanceof ThreadMXBean extended && extended.isThreadAllocatedMemorySupported()) {
            if (!extended.isThreadAllocatedMemoryEnabled()) {
                extended.setThreadAllocatedMemoryEnabled(true);
            }
            return extended;
        }
        return null;
    }

    private static long percentile(long[] sorted, double percentile) {
        return sorted[Math.min(sorted.length - 1, (int) Math.ceil(percentile * sorted.length) - 1)];
    }

    private static double millis(long nanos) {
        return nanos / 1_000_000.0;
    }

    private static int mix(int value) {
        value ^= value >>> 16;
        value *= 0x7feb352d;
        value ^= value >>> 15;
        value *= 0x846ca68b;
        return value ^ (value >>> 16);
    }

}
