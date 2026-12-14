package dev.smp.crowdsim.ai;

public final class ChaseSpread {
    public static final double FULL_AT = 17.0, NONE_AT = 7.0, SPACING = 2.2, RANK_GAP = 2.5;    public static final int PER_RANK = 12, RANKS = 4;
    private ChaseSpread() {}

    public static double weight(double distance) {        return Math.max(0.0, Math.min(1.0, (distance - NONE_AT) / (FULL_AT - NONE_AT)));
    }

    public static double[] offset(int id, double dirX, double dirZ, double distance) {
        double w = weight(distance);
        if (w <= 0.0) return new double[] {0.0, 0.0};
        int h = id * 0x9E3779B1;
        h ^= (h >>> 15);
        int slot = Math.floorMod(h, PER_RANK * RANKS);
        double lateralJitter = (((h >>> 8) & 0xff) / 255.0 - 0.5) * 1.8;
        double depthJitter = (((h >>> 16) & 0xff) / 255.0 - 0.5) * 2.0;
        double lane = (slot % PER_RANK) - (PER_RANK - 1) / 2.0 + lateralJitter;
        double rank = (slot / PER_RANK) + depthJitter;
        double side = lane * SPACING * w;
        double back = Math.max(0.0, rank) * RANK_GAP * w;
        return new double[] {dirX * back - dirZ * side, dirZ * back + dirX * side};
    }
}
