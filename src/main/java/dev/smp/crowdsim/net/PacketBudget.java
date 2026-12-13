package dev.smp.crowdsim.net;

import java.util.Arrays;

public final class PacketBudget {
    public static final long MIN_BYTES_PER_SECOND = 150L * 1024L;
    private static final int WINDOW_TICKS = 20;
    private final long[] bytesByTick = new long[WINDOW_TICKS];
    private long lastTick = Long.MIN_VALUE;
    private int cursor;
    private long totalBytes;
    private long maxBytesPerSecond = MIN_BYTES_PER_SECOND;

    public void setMaxBytesPerSecond(long maxBytesPerSecond) {
        if (maxBytesPerSecond < MIN_BYTES_PER_SECOND) {
            throw new IllegalArgumentException("byte ceiling cannot be below the minimum viewer budget");
        }
        this.maxBytesPerSecond = maxBytesPerSecond;
    }

    public long maxBytesPerSecond() { return maxBytesPerSecond; }

    public void advance(long tick) {
        if (lastTick == Long.MIN_VALUE) {
            lastTick = tick;
            cursor = (int) Math.floorMod(tick, WINDOW_TICKS);
            return;
        }
        long elapsed = tick - lastTick;
        if (elapsed <= 0) return;
        if (elapsed >= WINDOW_TICKS) {
            Arrays.fill(bytesByTick, 0L);
            totalBytes = 0;
            cursor = (int) Math.floorMod(tick, WINDOW_TICKS);
        } else {
            for (long i = 0; i < elapsed; i++) {
                cursor = (cursor + 1) % WINDOW_TICKS;
                totalBytes -= bytesByTick[cursor];
                bytesByTick[cursor] = 0;
            }
        }
        lastTick = tick;
    }

    public boolean canSpend(long tick, int bytes) {
        advance(tick);
        return totalBytes + bytes <= maxBytesPerSecond
                && bytesByTick[cursor] + bytes <= maxBytesPerSecond / WINDOW_TICKS;
    }

    public void spend(long tick, int bytes) {
        advance(tick);
        bytesByTick[cursor] += bytes;
        totalBytes += bytes;
    }

    public long estimatedBytesPerSecond() {
        return totalBytes;
    }
}
