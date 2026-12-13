package dev.smp.crowdsim.state;

public final class NpcRoleRules {
    public static final byte WANDERER = 0, SENTRY = 1, SCOUT = 2, TRADER = 3, BUILDER = 4,
            CAPTAIN = 5, FIGHTER = 6;
    public static final int ROLE_COUNT = 7;

    private NpcRoleRules() { }

    public static byte assign(long personality, boolean pvp, int slot) {
        if (pvp) return slot % 24 < 2 ? CAPTAIN : FIGHTER;
        int sociability = GenomeTraits.trait(personality, GenomeTraits.SOCIABILITY);
        int fidget = GenomeTraits.trait(personality, GenomeTraits.FIDGET_ENERGY);
        int morale = GenomeTraits.trait(personality, GenomeTraits.MORALE);
        int greed = GenomeTraits.trait(personality, GenomeTraits.LOOT_GREED);
        if (sociability > 220) return TRADER;
        if (fidget > 210 && morale > 170) return SCOUT;
        if (morale < 55) return SENTRY;
        if (greed > 190) return BUILDER;
        return WANDERER;
    }

    public static int squadLeaderSlot(int actorSlot, int team) {
        return (actorSlot / 24) * 24 + (team & 1);
    }
}
