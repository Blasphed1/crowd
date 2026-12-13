package dev.smp.crowdsim.net;

public final class PacketByteEstimator {
    public static final int SPAWN_BYTES = 160;
    public static final int MOVE_AND_HEAD_BYTES = 24;
    public static final int REMOVE_BYTES = 24;
    public static final int ANIMATE_BYTES = 6;
    public static final int POSE_BYTES = 8;
    public static final int EQUIPMENT_BYTES = 16;
    public static final int ITEM_USE_BYTES = 8;

    private PacketByteEstimator() { }

    public static long budgetForVisibleCap(int visibleCap) {
        return budgetForVisibleCap(visibleCap, 1.0);
    }

    public static long budgetForVisibleCap(int visibleCap, double multiplier) {
        long perActor = SPAWN_BYTES + 20L * (MOVE_AND_HEAD_BYTES + ANIMATE_BYTES + POSE_BYTES
                + EQUIPMENT_BYTES / 8L + ITEM_USE_BYTES);
        return Math.max(PacketBudget.MIN_BYTES_PER_SECOND, (long) (visibleCap * perActor * multiplier));
    }
}
