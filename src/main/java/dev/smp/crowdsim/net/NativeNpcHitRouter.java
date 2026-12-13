package dev.smp.crowdsim.net;

import dev.smp.crowdsim.state.CrowdState;
import dev.smp.crowdsim.state.VirtualEntityIds;
public final class NativeNpcHitRouter {
    private NativeNpcHitRouter() { }

    public static int activeSlot(boolean attack, CrowdState state, int entityId, int capacity) {
        if (!attack) return -1;
        int slot = VirtualEntityIds.slot(entityId, capacity);

        if (slot < 0 || slot >= state.capacity
                || state.entityId[slot] != entityId
                || (state.flags[slot] & (CrowdState.ACTIVE | CrowdState.DEAD)) != CrowdState.ACTIVE) return -1;
        return slot;
    }
}
