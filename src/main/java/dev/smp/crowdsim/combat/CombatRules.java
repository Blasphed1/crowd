package dev.smp.crowdsim.combat;

import dev.smp.crowdsim.state.CrowdState;
public final class CombatRules {
    public static final short TEAM_A = 0;
    public static final short TEAM_B = 1;

    private CombatRules() {
    }

    public static void assignTeam(CrowdState state, int actor, int spawnSequence) {
        state.team[actor] = (short) ((spawnSequence & 1) == 0 ? TEAM_A : TEAM_B);
        state.flags[actor] |= CrowdState.PVP;
    }

    public static boolean canAttack(CrowdState state, int attacker, int target) {
        return attacker != target
                && (state.flags[attacker] & (CrowdState.ACTIVE | CrowdState.PVP | CrowdState.DEAD))
                    == (CrowdState.ACTIVE | CrowdState.PVP)
                && (state.flags[target] & (CrowdState.ACTIVE | CrowdState.PVP | CrowdState.DEAD))
                    == (CrowdState.ACTIVE | CrowdState.PVP)
                && state.team[attacker] != state.team[target];
    }

    public static int meleeHit(CrowdState state, int target, DamageKind kind, float damage, int attackerSlot,
                               double attackerX, double attackerZ, float attackerYaw, float extraKnockback,                               int breachLevel) {
        int outcome = NpcDamage.hurt(state, target, kind, damage, attackerSlot, true,
                attackerX, attackerZ, breachLevel);
        if (NpcDamage.landed(outcome)) {
            if (NpcDamage.knocksBack(outcome)) KnockbackRules.hit(state, target, 0.4,
                    attackerX - state.x[target], attackerZ - state.z[target]);
            if (extraKnockback > 0.0f) {

                if (!NpcDamage.knocksBack(outcome)) KnockbackRules.rest(state, target, extraKnockback);
                double yaw = Math.toRadians(attackerYaw);
                KnockbackRules.knockback(state, target, extraKnockback, Math.sin(yaw), -Math.cos(yaw));
            }
        }
        return outcome;
    }
}
