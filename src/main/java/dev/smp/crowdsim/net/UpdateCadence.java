package dev.smp.crowdsim.net;

public final class UpdateCadence {
    private UpdateCadence() {}

    public static int ticks(double distanceSquared, boolean inCone) {        if (distanceSquared <= 16.0 * 16.0) return 1;
        if (distanceSquared <= 32.0 * 32.0) return inCone ? 1 : 2;
        if (distanceSquared <= 64.0 * 64.0) return 4;
        return 10;
    }
}
