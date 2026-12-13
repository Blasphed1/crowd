package dev.smp.crowdsim.world;

public final class TemporaryBlockRollbackQueue {
    private final int[] world = new int[4096];
    private final int[] x = new int[4096], y = new int[4096], z = new int[4096];
    private final int[] restoreTick = new int[4096];
    private final short[] originalType = new short[4096], placedType = new short[4096];
    private int head, size;

    public void schedule(int worldIndex, int x, int y, int z, short originalType, short placedType,
                         int nowTick, int delayTicks) {        if (delayTicks < 1) throw new IllegalArgumentException("delayTicks must be positive");
        if (size == world.length) { head = (head + 1) & (world.length - 1); size--; }
        int slot = (head + size) & (world.length - 1);
        this.world[slot] = worldIndex; this.x[slot] = x; this.y[slot] = y; this.z[slot] = z;
        this.originalType[slot] = originalType; this.placedType[slot] = placedType;
        int deadline = nowTick + delayTicks;
        int position = size;
        while (position > 0) {
            int previous = (head + position - 1) & (world.length - 1);
            if (restoreTick[previous] <= deadline) break;
            int destination = (head + position) & (world.length - 1);
            copy(previous, destination);
            position--;
        }
        slot = (head + position) & (world.length - 1);
        this.world[slot] = worldIndex; this.x[slot] = x; this.y[slot] = y; this.z[slot] = z;
        this.originalType[slot] = originalType; this.placedType[slot] = placedType;
        restoreTick[slot] = deadline; size++;
    }

    public boolean pollDue(int nowTick, Entry out) {
        if (size == 0 || restoreTick[head] > nowTick) return false;
        out.worldIndex = world[head]; out.x = x[head]; out.y = y[head]; out.z = z[head];
        out.originalType = originalType[head]; out.placedType = placedType[head];
        head = (head + 1) & (world.length - 1); size--;
        return true;
    }

    public int size() { return size; }

    private void copy(int from, int to) {
        world[to] = world[from]; x[to] = x[from]; y[to] = y[from]; z[to] = z[from];
        originalType[to] = originalType[from]; placedType[to] = placedType[from]; restoreTick[to] = restoreTick[from];
    }

    public static final class Entry {
        public int worldIndex, x, y, z;
        public short originalType, placedType;
    }
}
