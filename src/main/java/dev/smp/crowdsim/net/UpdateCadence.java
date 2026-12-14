package dev.smp.crowdsim.net;

public final class UpdateCadence {
    private UpdateCadence() {}

    public static int ticks(double distanceSquared, boolean inCone) {
        if (distanceSquared <= 24.0 * 24.0) return 1;
        if (distanceSquared <= 48.0 * 48.0) return inCone ? 1 : 2;
        if (distanceSquared <= 80.0 * 80.0) return inCone ? 2 : 3;
        return 4;
    }
}
