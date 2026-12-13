package dev.smp.crowdsim.ai;

import dev.smp.crowdsim.state.CrowdState;
import dev.smp.crowdsim.state.RuntimeCapacity;
public final class ActorSpatialGrid {
    public static final int CELL_SIZE = 32;
    private final int[] bucketWorld;
    private final int[] bucketX;
    private final int[] bucketZ;
    private final int[] bucketHead;
    private final int[] bucketEpoch;
    private final int[] nextActor;
    private final int mask;
    private int epoch;

    public ActorSpatialGrid(int capacity) {
        if (capacity <= 0 || capacity > RuntimeCapacity.MAXIMUM)
            throw new IllegalArgumentException("capacity must be 1.." + RuntimeCapacity.MAXIMUM);
        int buckets = Integer.highestOneBit(capacity * 2 - 1) << 1;
        bucketWorld = new int[buckets];
        bucketX = new int[buckets];
        bucketZ = new int[buckets];
        bucketHead = new int[buckets];
        bucketEpoch = new int[buckets];
        nextActor = new int[capacity];
        mask = buckets - 1;
    }

    public void rebuild(CrowdState state, int activeCount) {
        if (activeCount < 0 || activeCount > nextActor.length || state.capacity != nextActor.length)
            throw new IllegalArgumentException("actor count does not match grid capacity");
        if (++epoch == 0) {
            java.util.Arrays.fill(bucketEpoch, 0);
            epoch = 1;
        }
        for (int actor = 0; actor < activeCount; actor++) {
            if ((state.flags[actor] & CrowdState.ACTIVE) == 0) {
                nextActor[actor] = -1;
                continue;
            }
            int cellX = cell(state.x[actor]);
            int cellZ = cell(state.z[actor]);
            int world = state.worldIndex[actor];
            int bucket = locate(world, cellX, cellZ);
            if (bucketEpoch[bucket] != epoch) {
                bucketEpoch[bucket] = epoch;
                bucketWorld[bucket] = world;
                bucketX[bucket] = cellX;
                bucketZ[bucket] = cellZ;
                bucketHead[bucket] = -1;
            }
            nextActor[actor] = bucketHead[bucket];
            bucketHead[bucket] = actor;
        }
    }

    public int firstInCell(int world, int cellX, int cellZ) {
        int bucket = locate(world, cellX, cellZ);
        return bucketEpoch[bucket] == epoch && bucketWorld[bucket] == world
                && bucketX[bucket] == cellX && bucketZ[bucket] == cellZ ? bucketHead[bucket] : -1;
    }

    public int nextInCell(int actor) { return nextActor[actor]; }
    public static int cell(double coordinate) { return (int) Math.floor(coordinate / CELL_SIZE); }

    private int locate(int world, int cellX, int cellZ) {
        int bucket = mix(world, cellX, cellZ) & mask;
        while (bucketEpoch[bucket] == epoch && (bucketWorld[bucket] != world
                || bucketX[bucket] != cellX || bucketZ[bucket] != cellZ)) {
            bucket = (bucket + 1) & mask;
        }
        return bucket;
    }

    private static int mix(int world, int x, int z) {
        int value = world * 0x9e3779b9 ^ x * 0x85ebca6b ^ z * 0xc2b2ae35;
        value ^= value >>> 16;
        value *= 0x7feb352d;
        value ^= value >>> 15;
        value *= 0x846ca68b;
        return value ^ (value >>> 16);
    }
}
