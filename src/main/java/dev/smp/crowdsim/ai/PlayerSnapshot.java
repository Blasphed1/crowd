package dev.smp.crowdsim.ai;

public final class PlayerSnapshot {
    public static final byte USING_NOTHING = 0, USING_FOOD = 1, USING_BOW = 2;
    public final int capacity;
    public final double[] x;
    public final double[] y;
    public final double[] z;
    public final int[] entityId;
    public final int[] worldIndex;
    public final boolean[] targetable;
    public final boolean[] blocking;

    public final boolean[] nullAlly;

    public final byte[] using;

    public final float[] yaw;

    public final float[] charge;

    public final float[] health;

    public final boolean[] elyMacer;
    public final boolean[] elyMacerDiving;
    public final boolean[] wearingElytra;
    public final boolean[] gliding;
    public final boolean[] poppedRecently;
    public final boolean[] touchingCobweb;
    public final boolean[] allInCobweb;
    public final float[] webExposedX;
    public final float[] webExposedZ;
    public int count;

    public PlayerSnapshot(int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be positive");
        }
        this.capacity = capacity;
        x = new double[capacity];
        y = new double[capacity];
        z = new double[capacity];
        entityId = new int[capacity];
        worldIndex = new int[capacity];
        targetable = new boolean[capacity];
        blocking = new boolean[capacity];
        nullAlly = new boolean[capacity];
        using = new byte[capacity];
        yaw = new float[capacity];
        charge = new float[capacity];
        health = new float[capacity];
        elyMacer = new boolean[capacity];
        elyMacerDiving = new boolean[capacity];
        wearingElytra = new boolean[capacity];
        gliding = new boolean[capacity];
        poppedRecently = new boolean[capacity];
        touchingCobweb = new boolean[capacity];
        allInCobweb = new boolean[capacity];
        webExposedX = new float[capacity];
        webExposedZ = new float[capacity];
    }

    public void clear() {
        count = 0;
    }

    public void add(int entityId, int worldIndex, double x, double y, double z) {
        add(entityId, worldIndex, x, y, z, true);
    }

    public void add(int entityId, int worldIndex, double x, double y, double z, boolean targetable) {
        add(entityId, worldIndex, x, y, z, targetable, false);
    }

    public void add(int entityId, int worldIndex, double x, double y, double z,
                    boolean targetable, boolean blocking) {        if (count == capacity) {
            return;
        }
        int slot = count++;
        this.entityId[slot] = entityId;
        this.worldIndex[slot] = worldIndex;
        this.targetable[slot] = targetable;
        this.nullAlly[slot] = false;
        this.blocking[slot] = blocking;
        this.using[slot] = USING_NOTHING;
        this.yaw[slot] = 0.0f;
        this.charge[slot] = 0.0f;
        this.health[slot] = 20.0f;
        this.elyMacer[slot] = false;
        this.elyMacerDiving[slot] = false;
        this.wearingElytra[slot] = false;
        this.gliding[slot] = false;
        this.poppedRecently[slot] = false;
        this.touchingCobweb[slot] = false;
        this.allInCobweb[slot] = false;
        this.webExposedX[slot] = 0.0f;
        this.webExposedZ[slot] = 0.0f;
        this.x[slot] = x;
        this.y[slot] = y;
        this.z[slot] = z;
    }

    public boolean fair(int player, byte rank) { return targetable[player] && (rank == 0 || !nullAlly[player]); }
    public boolean isBlocking(int entityId) {
        for (int player = 0; player < count; player++)
            if (this.entityId[player] == entityId) return blocking[player];
        return false;
    }

    public float healthOf(int entityId) {
        for (int player = 0; player < count; player++)
            if (this.entityId[player] == entityId) return health[player];
        return 20.0f;
    }

    public boolean isPoppedRecently(int entityId) {
        for (int player = 0; player < count; player++)
            if (this.entityId[player] == entityId) return poppedRecently[player];
        return false;
    }

    public void consumePopped(int entityId) {
        for (int player = 0; player < count; player++)
            if (this.entityId[player] == entityId) poppedRecently[player] = false;
    }
}
