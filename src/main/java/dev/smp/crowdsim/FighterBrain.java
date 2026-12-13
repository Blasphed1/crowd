package dev.smp.crowdsim;

final class FighterBrain {

    static final int AXE_DRAW_TICKS = 5;

    private static final int SHIELD_RELEASE_TICKS = 3;
    private static final int FACING_DEGREES = 60;

    private FighterBrain() { }

    static int meleeSlot(CrowdState state, int actor) {
        int base = actor * CrowdState.HOTBAR_SIZE;
        int best = 0;
        float bestRate = 0.0f;
        for (int slot = 0; slot < CrowdState.HOTBAR_SIZE; slot++) {
            byte kind = state.weaponKindByHotbar[base + slot];
            if (kind != ItemKinds.OTHER && kind != ItemKinds.AXE && kind != ItemKinds.TRIDENT
                    && kind != ItemKinds.MACE) continue;
            float rate = state.weaponDamageByHotbar[base + slot]
                    / Math.max(1, state.weaponCooldownByHotbar[base + slot]);
            if (rate > bestRate) {
                best = slot;
                bestRate = rate;
            }
        }
        return best;
    }

    static boolean canBlock(CrowdState state, int actor) {
        return state.hasShield[actor] != 0 && state.shieldDisabledTicks[actor] == 0
                && state.attackCooldown[actor] > SHIELD_RELEASE_TICKS;
    }

    static boolean raisesShield(CrowdState state, int actor, double distance, double reach, long tick) {
        if (state.hasShield[actor] == 0 || state.shieldDisabledTicks[actor] > 0
                || state.attackCooldown[actor] <= SHIELD_RELEASE_TICKS || distance > reach + 0.5) return false;
        long window = (tick + state.entityId[actor] * 7L) / 24L;
        long roll = (window * 0x9E3779B97F4A7C15L + state.entityId[actor] * 0xC2B2AE3D27D4EB4FL) >>> 56;
        int eagerness = (state.habits[actor] & Habits.TURTLE) != 0 ? 120 : 0;
        return roll < 48 + eagerness
                + GenomeTraits.trait(state.combatSkillGenome[actor], GenomeTraits.SHIELD_BAIT) / 4;
    }

    static boolean facing(float yaw, float targetYaw) {
        return Math.abs(CrowdState.wrapDegrees(targetYaw - yaw)) <= FACING_DEGREES;
    }
}
