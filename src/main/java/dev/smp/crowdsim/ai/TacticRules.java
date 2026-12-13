package dev.smp.crowdsim.ai;

import dev.smp.crowdsim.state.CrowdState;
import dev.smp.crowdsim.state.GenomeTraits;
public final class TacticRules {
    public static final byte ENGAGE = 0, PRESS = 1, RETREAT = 2;

    private static final int RETREAT_TICKS = 40;
    private static final int PRESS_TICKS = 10;
    private static final float RETREAT_HEALTH = 12.0f;
    private static final int OUTNUMBERED_BY = 3;
    private static final int FEARLESS_MORALE = 200;

    private static final double FLEEING_SPEED = 0.08;
    private static final double SIDEWAYS_SPEED = 0.03;
    private static final int STRAFE_MEMORY_LIMIT = 40;
    private static final int READ_SKILL = 64;

    private TacticRules() { }

    public static void choose(CrowdState in, CrowdState out, int actor, boolean targetBusy, double fleeingSpeed) {        int held = Math.max(0, in.tacticTicks[actor] - 1);
        byte tactic = held > 0 ? in.tactic[actor] : ENGAGE;
        boolean outnumbered = out.enemiesNear[actor] >= out.alliesNear[actor] + OUTNUMBERED_BY;
        if (outnumbered && out.health[actor] <= RETREAT_HEALTH
                && GenomeTraits.trait(in.personalityGenome[actor], GenomeTraits.MORALE) < FEARLESS_MORALE) {
            tactic = RETREAT;
            held = RETREAT_TICKS;
        } else if (tactic != RETREAT && (targetBusy || fleeingSpeed > FLEEING_SPEED)) {
            tactic = PRESS;
            held = PRESS_TICKS;
        }
        out.tactic[actor] = tactic;
        out.tacticTicks[actor] = held;
    }

    public static int readStrafe(CrowdState in, CrowdState out, int actor, double sideways) {        int memory = in.strafeMemory[actor];
        if (Math.abs(sideways) > SIDEWAYS_SPEED) {
            memory = Math.max(-STRAFE_MEMORY_LIMIT, Math.min(STRAFE_MEMORY_LIMIT,
                    memory + (sideways > 0.0 ? 1 : -1)));
        } else {
            memory -= Integer.signum(memory);
        }
        out.strafeMemory[actor] = (byte) memory;
        int tracking = GenomeTraits.trait(in.combatSkillGenome[actor], GenomeTraits.TARGET_TRACKING);
        int needed = 8 + (255 - tracking) / 10;
        return tracking >= READ_SKILL && Math.abs(memory) >= needed ? Integer.signum(memory) : 0;
    }
}
