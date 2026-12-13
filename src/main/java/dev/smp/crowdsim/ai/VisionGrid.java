package dev.smp.crowdsim.ai;

import dev.smp.crowdsim.state.CrowdState;
public final class VisionGrid {
    public static final double CELL = 8.0;
    private final int[] head, cellX, cellZ, epochs, next;
    private final int mask;
    private int epoch;

    public VisionGrid(int capacity) {        int buckets = Integer.highestOneBit(Math.max(4_096, capacity) - 1) << 2;
        mask = buckets - 1;
        head = new int[buckets];
        cellX = new int[buckets];
        cellZ = new int[buckets];
        epochs = new int[buckets];
        next = new int[capacity];
    }

    public static int cell(double coordinate) {        return (int) Math.floor(coordinate / CELL);
    }

    public void build(CrowdState state, int activeCount) {        if (++epoch == 0) {
            java.util.Arrays.fill(epochs, 0);
            epoch = 1;
        }
        for (int actor = 0; actor < activeCount; actor++) {
            if ((state.flags[actor] & (CrowdState.ACTIVE | CrowdState.DEAD)) != CrowdState.ACTIVE) continue;
            int x = cell(state.x[actor]), z = worldKeyed(state.worldIndex[actor], cell(state.z[actor]));
            int slot = bucket(x, z);
            if (epochs[slot] != epoch) {
                epochs[slot] = epoch;
                cellX[slot] = x;
                cellZ[slot] = z;
                head[slot] = -1;
            }
            next[actor] = head[slot];
            head[slot] = actor;
        }
    }

    public static int worldKeyed(int worldIndex, int cellZ) {        return cellZ + worldIndex * 8_000_009;
    }

    public int first(int x, int z) {        int slot = bucket(x, z);
        return epochs[slot] == epoch ? head[slot] : -1;
    }

    public int next(int actor) {        return next[actor];
    }

    private int bucket(int x, int z) {
        long mixed = (((long) x << 32) ^ (z & 0xffff_ffffL)) * 0x9E3779B97F4A7C15L;
        int slot = (int) (mixed >>> 32) & mask;
        while (epochs[slot] == epoch && (cellX[slot] != x || cellZ[slot] != z)) slot = (slot + 1) & mask;
        return slot;
    }
}
