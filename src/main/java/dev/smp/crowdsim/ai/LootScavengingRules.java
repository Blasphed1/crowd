package dev.smp.crowdsim.ai;

public final class LootScavengingRules {
    private LootScavengingRules() { }
    public static boolean hasGreed(int trait) { return (trait & 0xff) >= 200; }
    public static boolean reached(double distanceSquared) { return distanceSquared <= 2.25; }
}
