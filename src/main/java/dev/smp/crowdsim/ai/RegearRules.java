package dev.smp.crowdsim.ai;

public final class RegearRules {
    public static final int NONE = 0, SUPPLY = 1, HEALING = 3, CRITICAL = 4;    public static final int MAX_PER_LIFE = 4;    public static final int COOLDOWN_TICKS = 100;    public static final double CLEAR_DIST = 16.0;    public static final double ABORT_DIST = 10.0;
    private RegearRules() {}

    public static int tier(float health, boolean outOfHealing, boolean outOfSpares) {        if (outOfHealing && health < 8.0f) return CRITICAL;
        if (outOfHealing && health < 14.0f) return HEALING;
        if (outOfSpares) return SUPPLY;
        return NONE;
    }

    public static boolean mayStart(int tier, double apart, int cooldown, int doneThisLife) {        if (tier == NONE || cooldown > 0 || doneThisLife >= MAX_PER_LIFE) return false;
        return tier >= HEALING || apart >= CLEAR_DIST;
    }

    public static boolean clearToOpen(double apart) { return apart >= CLEAR_DIST; }
    public static boolean interrupted(double apart) { return apart < ABORT_DIST; }}
