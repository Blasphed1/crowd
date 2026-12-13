package dev.smp.crowdsim.world;

public final class TemporaryWaterRegistry {
    private final int[] world;
    private final int[] actor;
    private final int[] x;
    private final int[] y;
    private final int[] z;
    private final short[] originalType;
    private final boolean[] active;
    private int cursor;

    public TemporaryWaterRegistry(int capacity) {
        if (capacity <= 0) throw new IllegalArgumentException("capacity must be positive");
        world = new int[capacity];
        actor = new int[capacity];
        x = new int[capacity];
        y = new int[capacity];
        z = new int[capacity];
        originalType = new short[capacity];
        active = new boolean[capacity];
    }

    public boolean trackSource(int worldIndex, int actorSlot, int blockX, int blockY, int blockZ,
                               short originalBlockType) {
        return track(worldIndex, actorSlot, blockX, blockY, blockZ, originalBlockType);
    }

    public boolean trackFlow(int worldIndex, int fromX, int fromY, int fromZ,
                             int toX, int toY, int toZ, short originalBlockType) {        for (int i = 0; i < active.length; i++) {
            if (active[i] && world[i] == worldIndex && x[i] == fromX && y[i] == fromY && z[i] == fromZ) {
                return track(worldIndex, actor[i], toX, toY, toZ, originalBlockType);
            }
        }
        return false;
    }

    public boolean pollActorCell(int actorSlot, Cell out) {
        for (int n = 0; n < active.length; n++) {
            int i = (cursor + n) % active.length;
            if (active[i] && actor[i] == actorSlot) {
                out.worldIndex = world[i]; out.actorSlot = actor[i];
                out.x = x[i]; out.y = y[i]; out.z = z[i]; out.originalType = originalType[i];
                active[i] = false;
                cursor = (i + 1) % active.length;
                return true;
            }
        }
        return false;
    }

    public int capacity() { return active.length; }

    private boolean track(int worldIndex, int actorSlot, int blockX, int blockY, int blockZ,
                          short originalBlockType) {
        for (int i = 0; i < active.length; i++) {
            if (active[i] && world[i] == worldIndex && x[i] == blockX && y[i] == blockY && z[i] == blockZ) {
                return actor[i] == actorSlot;
            }
        }
        for (int n = 0; n < active.length; n++) {
            int i = (cursor + n) % active.length;
            if (!active[i]) {
                active[i] = true;
                world[i] = worldIndex; actor[i] = actorSlot;
                x[i] = blockX; y[i] = blockY; z[i] = blockZ;
                originalType[i] = originalBlockType;
                cursor = (i + 1) % active.length;
                return true;
            }
        }
        return false;
    }

    public static final class Cell {
        public int worldIndex, actorSlot, x, y, z;
        public short originalType;
    }
}
