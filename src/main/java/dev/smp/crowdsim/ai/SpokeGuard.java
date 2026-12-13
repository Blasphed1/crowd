package dev.smp.crowdsim.ai;

import dev.smp.crowdsim.state.CrowdState;
import dev.smp.crowdsim.state.Profiles;
public final class SpokeGuard {
    private static final double REACH = 60.0;
    private static final int MOST = 32;

    private SpokeGuard() { }

    private static boolean alive(CrowdState state, int slot) {
        return (state.flags[slot] & (CrowdState.ACTIVE | CrowdState.DEAD)) == CrowdState.ACTIVE;
    }

    private static boolean isSpoke(CrowdState state, int slot) {
        return alive(state, slot) && state.rank[slot] == Profiles.Rank.SPOKE.ordinal() + 1;
    }

    public static void assign(CrowdState state, int activeCount, int wanted) {        int[] have = new int[activeCount];
        for (int slot = 0; slot < activeCount; slot++) {
            int spoke = state.guarding[slot] - 1;
            if (spoke < 0) continue;
            if (wanted <= 0 || spoke >= activeCount || !isSpoke(state, spoke)) state.guarding[slot] = 0;
            else if (alive(state, slot)) have[spoke]++;
        }
        if (wanted <= 0) return;
        int[] best = new int[MOST];
        double[] away = new double[MOST];
        for (int spoke = 0; spoke < activeCount; spoke++) {
            if (!isSpoke(state, spoke)) continue;
            int need = Math.min(MOST, wanted - have[spoke]);
            if (need <= 0) continue;
            int found = 0;
            for (int slot = 0; slot < activeCount; slot++) {
                if (state.guarding[slot] != 0 || state.rank[slot] < 1 || state.rank[slot] > 2 || !alive(state, slot)
                        || state.worldIndex[slot] != state.worldIndex[spoke]) continue;
                double dx = state.x[slot] - state.x[spoke], dz = state.z[slot] - state.z[spoke];
                double squared = dx * dx + dz * dz;
                if (squared > REACH * REACH) continue;

                int at = found;
                while (at > 0 && away[at - 1] > squared) at--;
                if (at >= need) continue;
                int last = Math.min(found, need - 1);
                for (int i = last; i > at; i--) { best[i] = best[i - 1]; away[i] = away[i - 1]; }
                best[at] = slot;
                away[at] = squared;
                found = Math.min(need, found + 1);
            }
            for (int i = 0; i < found; i++) state.guarding[best[i]] = spoke + 1;
        }
    }
}
