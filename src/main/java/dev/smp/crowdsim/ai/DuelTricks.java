package dev.smp.crowdsim.ai;

public final class DuelTricks {
    public static final int COMBO_PEARL_AT = 4, FEINT_COOLDOWN = 25;    public static final float ESCAPE_MIN_HEALTH = 7.0f, WEB_LOW_HEALTH = 12.0f;    public static final double WEB_RANGE = 4.5, WEB_PANIC_RANGE = 8.0;
    private DuelTricks() {}

    public static boolean comboEscape(int hitsTaken, float health) {        return hitsTaken >= COMBO_PEARL_AT && health > ESCAPE_MIN_HEALTH;
    }

    public static int feintTicks(int seed) { return 3 + Math.floorMod(seed, 4); }
    public static boolean feintDue(int roll, int cooldown, double apart, double reach) {        return cooldown <= 0 && apart > reach - 0.3 && apart <= reach + 1.0 && Math.floorMod(roll, 7) == 0;
    }

    public static boolean webDue(float health, double apart, int cooldown) {        if (cooldown > 0) return false;
        return apart <= WEB_RANGE || health <= WEB_LOW_HEALTH && apart <= WEB_PANIC_RANGE;
    }

    public static int webCooldown(int seed) { return 600 + Math.floorMod(seed * 0x9E3779B1, 301); }}
