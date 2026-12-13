package dev.smp.crowdsim.ai;

public final class TargetScore {
    private TargetScore() {}

    public static final double SWITCH_MARGIN = 6.0;    private static final double VERTICAL = 0.8, VERTICAL_CAP = 20.0;
    private static final float WEAK_BELOW = 14.0f;
    private static final double WEAK_PER_HEALTH = 1.2, WEAK_CAP = 14.0;
    private static final double PER_WATCHER = 0.12, CROWD_CAP = 12.0;

    public static double cost(double horizontal, double dy, float health, int watching, boolean current, boolean smart) {        double cost = horizontal - (current ? SWITCH_MARGIN : 0.0);
        if (!smart) return cost;
        cost += Math.min(VERTICAL_CAP, Math.abs(dy) * VERTICAL);
        if (health < WEAK_BELOW) cost -= Math.min(WEAK_CAP, (WEAK_BELOW - health) * WEAK_PER_HEALTH);
        int others = Math.max(0, watching - (current ? 1 : 0));
        cost += Math.min(CROWD_CAP, others * PER_WATCHER);
        return cost;
    }
}
