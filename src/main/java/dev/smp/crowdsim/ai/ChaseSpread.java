package dev.smp.crowdsim.ai;

public final class ChaseSpread {
    public static final double FULL_AT = 17.0, NONE_AT = 7.0, SPACING = 2.2, RANK_GAP = 2.5;    public static final int PER_RANK = 12, RANKS = 4;
    private ChaseSpread() {}

    public static double weight(double distance) {        return Math.max(0.0, Math.min(1.0, (distance - NONE_AT) / (FULL_AT - NONE_AT)));
    }

    public static double[] offset(int id, double dirX, double dirZ, double distance) {        double w = weight(distance);
        if (w <= 0.0) return new double[] {0.0, 0.0};
        int slot = Math.floorMod(id * 0x9E3779B1, PER_RANK * RANKS);
        double lane = (slot % PER_RANK) - (PER_RANK - 1) / 2.0;
        double rank = slot / PER_RANK;
        double side = lane * SPACING * w, back = rank * RANK_GAP * w;
        return new double[] {dirX * back - dirZ * side, dirZ * back + dirX * side};
    }
}
