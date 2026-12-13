package dev.smp.crowdsim.state;

public final class VirtualEntityIds {
    public static final int BASE = 1_500_000_000;
    private VirtualEntityIds() { }

    public static int encode(int epoch, int slot) {
        return encode(epoch, slot, RuntimeCapacity.DEFAULT);
    }

    public static int encode(int epoch, int slot, int capacity) {
        validateCapacity(capacity);
        if (epoch < 0 || slot < 0 || slot >= capacity) throw new IllegalArgumentException("invalid virtual entity identity");
        long id = BASE + (long) epoch * capacity + slot;
        if (id > Integer.MAX_VALUE) throw new IllegalStateException("virtual entity ID epoch exhausted");
        return (int) id;
    }

    public static int nextEpoch(int epoch, int capacity) {
        int epochs = (int) ((Integer.MAX_VALUE - (long) BASE) / capacity);
        return (epoch + 1) % Math.max(1, epochs);
    }

    public static int slot(int entityId) {
        return slot(entityId, RuntimeCapacity.DEFAULT);
    }

    public static int slot(int entityId, int capacity) {
        validateCapacity(capacity);
        long offset = (long) entityId - BASE;
        return offset < 0 ? -1 : (int) (offset % capacity);
    }

    private static void validateCapacity(int capacity) {
        if (capacity < 1 || capacity > RuntimeCapacity.MAXIMUM) {
            throw new IllegalArgumentException("capacity must be 1.." + RuntimeCapacity.MAXIMUM);
        }
    }
}
