package dev.smp.crowdsim.combat;

public final class SpokeCannon {
    private SpokeCannon() {}

    public static boolean shouldFire(long now, long readyAt, double distance, boolean hasTarget, boolean alive, boolean watching, double minRange, double maxRange) {        return alive && hasTarget && !watching && now >= readyAt && distance >= minRange && distance <= maxRange;
    }

    public static long firstReady(long now, int delayTicks) { return now + delayTicks; }
    public static long nextReady(long now, int cooldownTicks) { return now + cooldownTicks; }}
