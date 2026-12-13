package dev.smp.crowdsim.state;

public final class GenomeTraits {
    public static final int AGGRESSION = 0;
    public static final int AIM_STYLE = 1;
    public static final int STRAFE_BIAS = 2;
    public static final int SOCIABILITY = 3;
    public static final int FIDGET_ENERGY = 4;
    public static final int LOOT_GREED = 5;
    public static final int MORALE = 6;
    public static final int SQUAD_DISCIPLINE = 7;

    public static final int SPACING_REACH = 0;
    public static final int AXE_SWAP = 1;
    public static final int SHIELD_BAIT = 2;
    public static final int HEAL_JUDGMENT = 3;
    public static final int TOTEM_RESTOCK = 4;
    public static final int SPRINT_CRIT = 5;
    public static final int TARGET_TRACKING = 6;
    public static final int UTILITY_EXECUTION = 7;

    private GenomeTraits() { }

    public static long personalityGenome(long seed) { return mix64(seed + 0x9e3779b97f4a7c15L); }
    public static long combatSkillGenome(long seed) { return mix64(seed + 0x3c6ef372fe94f82aL); }

    public static int trait(long genome, int index) {
        if (index < 0 || index > 7) throw new IllegalArgumentException("trait index must be 0..7");
        return (int) (genome >>> (index << 3)) & 0xff;
    }

    public static long withTrait(long genome, int index, int value) {
        if (index < 0 || index > 7 || value < 0 || value > 255)
            throw new IllegalArgumentException("trait index/value outside packed byte range");
        int shift = index << 3;
        return genome & ~(0xffL << shift) | ((long) value << shift);
    }

    public static double preferredReach(int skill) { return 2.6 + (skill & 0xff) * (0.25 / 255.0); }
    public static int axeSwapTicks(int skill) { return 25 - (skill & 0xff) * 22 / 255; }
    public static float healThreshold(int skill) { return 6.0f + (skill & 0xff) * (8.0f / 255.0f); }
    public static int totemRestockTicks(int skill) { return 25 - (skill & 0xff) * 22 / 255; }
    public static float aimOmega(int personality) { return 14.0f + (personality & 0xff) * (8.0f / 255.0f); }
    public static double socialRadius(int personality) { return 2.0 + (personality & 0xff) * (6.0 / 255.0); }
    public static int fidgetChance(int personality) { return 1 + (personality & 0xff) * 31 / 255; }

    private static long mix64(long value) {
        value = (value ^ (value >>> 30)) * 0xbf58476d1ce4e5b9L;
        value = (value ^ (value >>> 27)) * 0x94d049bb133111ebL;
        return value ^ (value >>> 31);
    }
}
