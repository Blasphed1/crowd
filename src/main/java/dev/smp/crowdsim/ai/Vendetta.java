package dev.smp.crowdsim.ai;

import dev.smp.crowdsim.state.CrowdState;
import dev.smp.crowdsim.state.Profiles;
public final class Vendetta {
    private static final double REACH = 32.0;

    private static final int REMEMBERED = 600;

    private Vendetta() { }

    public static int rouse(CrowdState state, int activeCount, int dead) {        int killer = state.provokerPlayer[dead];
        if (state.rank[dead] == 0 || killer < 0 || state.calmTicks[dead] <= 0) return 0;
        int roused = 0;
        for (int slot = 0; slot < activeCount; slot++) {

            if (slot == dead || state.rank[slot] == 0 || state.rank[slot] == Profiles.Rank.SPOKE.ordinal() + 1 || state.worldIndex[slot] != state.worldIndex[dead]
                    || (state.flags[slot] & (CrowdState.ACTIVE | CrowdState.DEAD)) != CrowdState.ACTIVE) continue;
            double dx = state.x[slot] - state.x[dead], dz = state.z[slot] - state.z[dead];
            if (dx * dx + dz * dz > REACH * REACH) continue;
            state.provokerPlayer[slot] = killer;
            state.calmTicks[slot] = REMEMBERED;
            roused++;
        }
        return roused;
    }
}
