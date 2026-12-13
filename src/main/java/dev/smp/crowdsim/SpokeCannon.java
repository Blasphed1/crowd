package dev.smp.crowdsim;

final class SpokeCannon {
    private SpokeCannon() {}

    static boolean shouldFire(long now, long readyAt, double distance, boolean hasTarget, boolean alive,
                              boolean watching, double minRange, double maxRange) {
        return alive && hasTarget && !watching && now >= readyAt && distance >= minRange && distance <= maxRange;
    }

    static long firstReady(long now, int delayTicks) { return now + delayTicks; }

    static long nextReady(long now, int cooldownTicks) { return now + cooldownTicks; }
}
