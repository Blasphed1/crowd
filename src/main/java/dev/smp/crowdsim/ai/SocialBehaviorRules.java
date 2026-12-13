package dev.smp.crowdsim.ai;

import dev.smp.crowdsim.state.CrowdState;
public final class SocialBehaviorRules {
    private SocialBehaviorRules() { }

    public static void advance(CrowdState state, int actor) {
        if (state.socialTicks[actor] > 0) state.socialTicks[actor]--;
        if (state.socialTicks[actor] == 0) state.flags[actor] &= ~(CrowdState.SOCIAL_HUDDLE | CrowdState.PEACE_GREETING);
    }

    public static void huddle(CrowdState state, int actor, int durationTicks) {
        state.flags[actor] |= CrowdState.SOCIAL_HUDDLE;
        state.flags[actor] &= ~CrowdState.PEACE_GREETING;
        state.socialTicks[actor] = (short) Math.max(1, Math.min(Short.MAX_VALUE, durationTicks));
    }

    public static void greet(CrowdState state, int actor, int durationTicks) {
        state.flags[actor] |= CrowdState.PEACE_GREETING | CrowdState.CROUCHING;
        state.flags[actor] &= ~CrowdState.SOCIAL_HUDDLE;
        state.socialTicks[actor] = (short) Math.max(1, Math.min(Short.MAX_VALUE, durationTicks));
    }
}
