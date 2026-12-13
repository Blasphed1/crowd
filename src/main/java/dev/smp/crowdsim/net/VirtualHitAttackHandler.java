package dev.smp.crowdsim.net;

import dev.smp.crowdsim.state.VirtualEntityIds;
import java.util.function.IntUnaryOperator;

public final class VirtualHitAttackHandler {
    private final java.util.function.IntSupplier playerIdSource;
    private final ViewerState viewer;
    private final MpscHitQueue queue;
    private final IntUnaryOperator slotLookup;
    private final HitDebugState debug;
    private int targetEntityId;
    private boolean consumed;

    public VirtualHitAttackHandler(int playerId, ViewerState viewer, MpscHitQueue queue,
                                   IntUnaryOperator slotLookup, HitDebugState debug) {        this(() -> playerId, viewer, queue, slotLookup, debug);
    }

    public VirtualHitAttackHandler(java.util.function.IntSupplier playerIdSource, ViewerState viewer, MpscHitQueue queue,
                                   IntUnaryOperator slotLookup, HitDebugState debug) {        this.playerIdSource = playerIdSource;
        this.viewer = viewer;
        this.queue = queue;
        this.slotLookup = slotLookup;
        this.debug = debug;
    }

    public void prepare(int entityId) {
        targetEntityId = entityId;
        consumed = false;
    }

    public boolean consumed() { return consumed; }

    public void onAttack() {
        int playerId = playerIdSource.getAsInt();
        int slot = slotLookup.applyAsInt(targetEntityId);
        if (slot < 0) {
            if (debug.enabled && targetEntityId >= VirtualEntityIds.BASE) {
                queue.offerDiagnostic(playerId, -1, targetEntityId, MpscHitQueue.REASON_UNKNOWN_ID);
            }
            return;
        }
        if (viewer == null || !viewer.isVisibleEntityId(targetEntityId)) {
            if (debug.enabled) queue.offerDiagnostic(playerId, slot, targetEntityId, MpscHitQueue.REASON_NOT_VISIBLE);
            return;
        }

        if (!queue.offer(playerId, slot, targetEntityId) && debug.enabled) {
            queue.offerDiagnostic(playerId, slot, targetEntityId, MpscHitQueue.REASON_QUEUE_FULL);
        }
    }
}
