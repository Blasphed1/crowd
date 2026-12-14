package dev.smp.crowdsim.combat;

import dev.smp.crowdsim.state.CrowdState;
import dev.smp.crowdsim.state.GenomeTraits;
public final class CombatGenomeRules {
    private CombatGenomeRules() { }

    public static double preferredReach(CrowdState state, int actor) {
        return GenomeTraits.preferredReach(GenomeTraits.trait(state.combatSkillGenome[actor], GenomeTraits.SPACING_REACH));
    }

    public static int axeSwapSlot(CrowdState state, int actor, boolean opponentBlocking, int axeSlot) {
        if (state.shieldObservedTicks[actor] < 0) {
            if (state.shieldObservedTicks[actor] < -1000) {
                if (!opponentBlocking) state.shieldObservedTicks[actor] = 0;
                return -1;
            }
            state.shieldObservedTicks[actor]++;
            return -1;
        }
        if (!opponentBlocking || axeSlot < 0 || axeSlot >= CrowdState.HOTBAR_SIZE) {
            state.shieldObservedTicks[actor] = 0;
            return -1;
        }
        if (state.shieldObservedTicks[actor] == 0) {
            long h = (state.entityId[actor] * 0x9E3779B97F4A7C15L)
                    ^ ((state.swings[actor] & 0xffL) * 0xBF58476D1CE4E5B9L)
                    ^ ((state.shieldHabit[actor] & 0xffL) * 131L);
            h ^= (h >>> 30);
            // 40% of observed shields trigger an axe shield-stun swap; the remaining 60% flank/pressure.
            if (Math.floorMod(h, 10) >= 4) {
                state.shieldObservedTicks[actor] = -2000;
                return -1;
            }
        }
        if (state.shieldObservedTicks[actor] < Integer.MAX_VALUE) state.shieldObservedTicks[actor]++;
        int skill = GenomeTraits.trait(state.combatSkillGenome[actor], GenomeTraits.AXE_SWAP);
        int wait = Math.max(1, GenomeTraits.axeSwapTicks(skill));
        return state.shieldObservedTicks[actor] >= wait ? axeSlot : -1;
    }

    public static boolean shouldHeal(CrowdState state, int actor) {
        int skill = GenomeTraits.trait(state.combatSkillGenome[actor], GenomeTraits.HEAL_JUDGMENT);
        return (state.flags[actor] & (CrowdState.ACTIVE | CrowdState.DEAD)) == CrowdState.ACTIVE
                && state.health[actor] <= GenomeTraits.healThreshold(skill);
    }

    public static boolean isFallingStrike(CrowdState state, int actor) {
        return CombatHitRules.isCritical(1.0f, (state.flags[actor] & CrowdState.GROUNDED) != 0,
                state.fallDistance[actor], false, false, false, state.blindnessTicks[actor] > 0,
                (state.flags[actor] & CrowdState.SPRINTING) != 0);
    }

    public static boolean isChargedSwing(CrowdState state, int actor) {
        return swingCharge(state, actor) > 0.9f;
    }

    private static float swingCharge(CrowdState state, int actor) {
        int drawnFor = -state.quickDraw[actor];

        return drawnFor <= 0 ? 1.0f
                : Math.min(1.0f, (drawnFor - 0.5f) / Math.max(1, state.attackCooldownPeriod[actor]));
    }

    public static float swingDamage(CrowdState state, int actor) {
        int weapon = actor * CrowdState.HOTBAR_SIZE + (state.hotbarSlot[actor] & 0xff);
        float base = state.loadoutId[actor] >= 0
                ? state.weaponDamageByHotbar[weapon]
                : (state.attackDamage[actor] > 0.0f ? state.attackDamage[actor] : 1.0f);
        float strengthBonus = state.strengthTicks[actor] > 0 ? 3.0f * (state.strengthAmplifier[actor] + 1) : 0.0f;
        float weaknessPenalty = state.weaknessTicks[actor] > 0 ? 4.0f * (state.weaknessAmplifier[actor] + 1) : 0.0f;
        float raw = Math.max(0.0f, base + strengthBonus - weaknessPenalty);
        float charge = swingCharge(state, actor);
        boolean smash = (state.damageEvents[actor] & NpcDamage.EVENT_SMASH) != 0
                && state.loadoutId[actor] >= 0
                && state.weaponKindByHotbar[weapon] == dev.smp.crowdsim.kit.ItemKinds.MACE;
        if (smash) {
            float maceBonus = CombatHitRules.maceBonus(state.fallDistance[actor], state.densityByHotbar[weapon] & 0xff);
            return Math.max(0.0f, raw + maceBonus);
        }
        if (charge <= 0.9f) return raw * (0.2f + 0.8f * charge * charge);
        if (!isFallingStrike(state, actor)) return raw;
        float critExtra = (state.loadoutId[actor] >= 0 ? state.weaponCritBonusByHotbar[weapon] : base * 0.5f)
                + strengthBonus * 0.5f;
        return Math.max(0.0f, raw + critExtra);
    }

    public static void equipTotems(CrowdState state, int actor, boolean offhandTotem, int hotbarTotems) {        boolean drawn = !offhandTotem && hotbarTotems > 0;
        state.totemCharges[actor] = (byte) (offhandTotem || drawn ? 1 : 0);
        state.totemReserve[actor] = (byte) Math.min(Byte.MAX_VALUE, drawn ? hotbarTotems - 1 : hotbarTotems);
        state.totemRestockTimer[actor] = 0;
    }

    public static boolean popTotem(CrowdState state, int actor) {        if (state.totemCharges[actor] <= 0) return false;
        state.totemCharges[actor]--;
        state.health[actor] = 1.0f;
        state.flags[actor] &= ~CrowdState.DEAD;
        state.flags[actor] |= CrowdState.TOTEM_POP_PENDING | CrowdState.HURT;
        state.hurtTicks[actor] = 10;
        state.hurtInvulnTicks[actor] = 10;
        if (state.totemReserve[actor] > 0) {
            int skill = GenomeTraits.trait(state.combatSkillGenome[actor], GenomeTraits.TOTEM_RESTOCK);
            state.totemRestockTimer[actor] = GenomeTraits.totemRestockTicks(skill);
        }
        return true;
    }

    public static void advanceTotemRestock(CrowdState state, int actor) {
        if (state.totemRestockTimer[actor] <= 0) return;
        state.totemRestockTimer[actor]--;
        if (state.totemRestockTimer[actor] == 0 && state.totemReserve[actor] > 0) {
            state.totemCharges[actor]++;
            state.totemReserve[actor]--;
        }
    }
}
