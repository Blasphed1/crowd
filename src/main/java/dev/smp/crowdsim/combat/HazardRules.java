package dev.smp.crowdsim.combat;

import java.util.Arrays;

public final class HazardRules {
    private HazardRules() { }

    public static float fallingBlockDamage(double fallDistance, float perBlock, int maximum) {
        int blocks = (int) Math.ceil(fallDistance - 1.0);
        return blocks <= 0 ? 0.0f : Math.min((int) Math.floor(blocks * perBlock), maximum);
    }

    public static float borderDamage(double toEdge, double buffer, double perBlock) {
        double past = toEdge + buffer;
        return past < 0.0 && perBlock > 0.0 ? Math.max(1, (int) Math.floor(-past * perBlock)) : 0.0f;
    }

    public static float thornsDamage(int level, float chanceRoll, float damageRoll) {
        return level > 0 && chanceRoll < 0.15f * level ? 1.0f + damageRoll * 4.0f : 0.0f;
    }

    public static final class CrushCounter {
        private final long[] keys;
        private final int[] counts;
        private final int mask;

        public CrushCounter(int actors) {
            int size = Integer.highestOneBit(Math.max(8, actors) * 2 - 1) << 1;
            keys = new long[size];
            counts = new int[size];
            mask = size - 1;
        }

        public void clear() { Arrays.fill(counts, 0); }

        public int add(double x, double y, double z) {
            long key = (long) Math.floor(x * 2.0) << 38 ^ (long) Math.floor(z * 2.0) << 12 ^ (long) Math.floor(y);
            int index = (int) (key * 0x9E3779B97F4A7C15L >>> 40) & mask;
            while (counts[index] != 0 && keys[index] != key) index = index + 1 & mask;
            keys[index] = key;
            return ++counts[index];
        }
    }
}
