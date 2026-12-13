package dev.smp.crowdsim.state;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public enum SkillTier {
    LT5(7, 8), HT5(6, 7), LT4(5, 6), HT4(5, 5), LT3(4, 4), HT3(3, 3), LT2(2, 2), HT2(2, 2), LT1(1, 1), HT1(1, 1),
    BEYOND(0, 0);

    public enum Discipline { SWORD, CRIT, BOW, PEARL, CART, HEALING, CRYSTAL, MACE }

    private static final SkillTier[] ALL = values();
    private final int reaction, hesitation;

    SkillTier(int reaction, int hesitation) {        this.reaction = reaction;
        this.hesitation = hesitation;
    }

    public double level() { return ordinal() / (double) (ALL.length - 1); }

    public int reactionTicks() { return reaction; }

    public int hesitationTicks() { return hesitation; }

    public long skillGenome(long seed) {
        long bits = mix(seed ^ 0x5851f42d4c957f2dL), genome = 0;
        for (int trait = 0; trait < 8; trait++) {
            int scatter = (int) ((bits >>> (trait * 8)) & 0xff) % 41 - 20;
            int value = Math.max(0, Math.min(255, (int) Math.round(25 + level() * 230) + scatter));
            genome = GenomeTraits.withTrait(genome, trait, value);
        }
        return genome;
    }

    public SkillTier in(Discipline discipline, long genome) {
        int roll = (int) Math.floorMod(mix(genome + discipline.ordinal() * 0x9E3779B97F4A7C15L), 5L);
        int shift = roll == 0 ? -1 : roll == 4 ? 1 : 0;
        return ALL[Math.max(0, Math.min(ALL.length - 1, ordinal() + shift))];
    }

    public void apply(CrowdState state, int slot, long seed) {        state.skillTier[slot] = (byte) (ordinal() + 1);
        state.combatSkillGenome[slot] = skillGenome(seed);
        state.reactionTicks[slot] = (short) reaction;
    }

    public static SkillTier of(CrowdState state, int slot) {        int stored = state.skillTier[slot];
        return stored == 0 ? null : ALL[stored - 1];
    }

    public static boolean knows(CrowdState state, int slot, Discipline discipline, SkillTier needed) {        SkillTier tier = of(state, slot);
        return tier == null || tier.in(discipline, state.combatSkillGenome[slot]).ordinal() >= needed.ordinal();
    }

    private static long mix(long value) {
        value = (value ^ (value >>> 30)) * 0xbf58476d1ce4e5b9L;
        value = (value ^ (value >>> 27)) * 0x94d049bb133111ebL;
        return value ^ (value >>> 31);
    }

    public static final class Mix {
        private final List<SkillTier> tiers = new ArrayList<>();
        private final List<Double> upTo = new ArrayList<>();
        private double total;

        public static Mix parse(String text) {
            Mix mix = new Mix();
            for (String part : text.split(",")) {
                String[] sides = part.trim().split(":");
                SkillTier tier;
                double weight;
                try {
                    tier = SkillTier.valueOf(sides[0].trim().toUpperCase(Locale.ROOT));
                    weight = sides.length > 1 ? Double.parseDouble(sides[1].trim()) : 1.0;
                } catch (IllegalArgumentException bad) {
                    throw new IllegalArgumentException("'" + part.trim() + "' is not a tier or tier:weight; tiers are "
                            + "lt5 ht5 lt4 ht4 lt3 ht3 lt2 ht2 lt1 ht1 beyond", bad);
                }
                if (sides.length > 2 || !(weight > 0.0) || !Double.isFinite(weight))
                    throw new IllegalArgumentException("'" + part.trim() + "' needs a weight above zero");
                mix.total += weight;
                mix.tiers.add(tier);
                mix.upTo.add(mix.total);
            }
            return mix;
        }

        public SkillTier pick(long seed) {
            double roll = (SkillTier.mix(seed + 0x2545F4914F6CDD1DL) >>> 11) * 0x1.0p-53 * total;
            for (int i = 0; i < tiers.size(); i++) if (roll < upTo.get(i)) return tiers.get(i);
            return tiers.get(tiers.size() - 1);
        }
    }
}
