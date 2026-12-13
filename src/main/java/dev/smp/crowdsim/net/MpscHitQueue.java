package dev.smp.crowdsim.net;

import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicLongArray;

public final class MpscHitQueue {
    public static final byte REASON_ACCEPTED = 0;
    public static final byte REASON_UNKNOWN_ID = 1;
    public static final byte REASON_NOT_VISIBLE = 2;
    public static final byte REASON_QUEUE_FULL = 3;
    private final int capacity, mask;
    private final AtomicLongArray sequences;
    private final int[] playerIds, npcSlots, targetEntityIds;
    private final byte[] reasons;
    private final boolean[] diagnosticOnly;
    private final AtomicLong producer = new AtomicLong();
    private long consumer;

    public MpscHitQueue(int capacityPowerOfTwo) {
        if (capacityPowerOfTwo < 2 || Integer.bitCount(capacityPowerOfTwo) != 1) throw new IllegalArgumentException("capacity must be a power of two >= 2");
        capacity = capacityPowerOfTwo; mask = capacity - 1;
        sequences = new AtomicLongArray(capacity); playerIds = new int[capacity]; npcSlots = new int[capacity];
        targetEntityIds = new int[capacity]; reasons = new byte[capacity]; diagnosticOnly = new boolean[capacity];
        for (int i = 0; i < capacity; i++) sequences.set(i, i);
    }

    public boolean offer(int playerId, int npcSlot) {
        return offer(playerId, npcSlot, -1);
    }

    public boolean offer(int playerId, int npcSlot, int targetEntityId) {
        return offer(playerId, npcSlot, targetEntityId, REASON_ACCEPTED, false);
    }

    public boolean offerDiagnostic(int playerId, int npcSlot, int targetEntityId, byte reason) {
        return offer(playerId, npcSlot, targetEntityId, reason, true);
    }

    private boolean offer(int playerId, int npcSlot, int targetEntityId, byte reason, boolean diagnostic) {
        long position;
        int index;
        while (true) {
            position = producer.get();
            index = (int) position & mask;
            long sequence = sequences.get(index);
            long difference = sequence - position;
            if (difference == 0) {
                if (producer.compareAndSet(position, position + 1)) break;
            } else if (difference < 0) return false;
            else Thread.onSpinWait();
        }
        playerIds[index] = playerId; npcSlots[index] = npcSlot; targetEntityIds[index] = targetEntityId;
        reasons[index] = reason; diagnosticOnly[index] = diagnostic;
        sequences.set(index, position + 1);
        return true;
    }

    public boolean poll(Hit out) {
        long position = consumer;
        int index = (int) position & mask;
        if (sequences.get(index) != position + 1) return false;
        out.playerId = playerIds[index]; out.npcSlot = npcSlots[index]; out.targetEntityId = targetEntityIds[index];
        out.reason = reasons[index]; out.diagnosticOnly = diagnosticOnly[index];
        sequences.set(index, position + capacity);
        consumer = position + 1;
        return true;
    }

    public static final class Hit { public int playerId, npcSlot, targetEntityId; public byte reason; public boolean diagnosticOnly; }
}
