package dev.smp.crowdsim.state;

public final class RuntimeCapacity {
    public static final int DEFAULT = 10_240;
    public static final int MAXIMUM = 1_000_000;

    private static final long BYTES_PER_NPC = 1_800;

    private static final long SERVER_BYTES = 1L << 30;

    private RuntimeCapacity() { }

    public static int parse(Object raw, int fallback) {
        if (fallback < 1 || fallback > MAXIMUM) {
            throw new IllegalArgumentException("default max-npcs must be 1.." + MAXIMUM);
        }
        if (raw == null) return fallback;
        if (!(raw instanceof Byte || raw instanceof Short || raw instanceof Integer || raw instanceof Long)) {
            throw invalid(raw);
        }
        long value = ((Number) raw).longValue();
        if (value < 1 || value > MAXIMUM) throw invalid(raw);
        return (int) value;
    }

    public static int fit(int requested, long maxHeapBytes) {
        long room = Math.max(DEFAULT, (maxHeapBytes - SERVER_BYTES) / 2 / BYTES_PER_NPC);
        return (int) Math.min(requested, room);
    }

    private static IllegalArgumentException invalid(Object raw) {
        return new IllegalArgumentException("npc-cap value '" + raw + "' must be an integer from 1.." + MAXIMUM);
    }
}
