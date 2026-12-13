package dev.smp.crowdsim.ai;

public record SpokeOrder(Kind kind, int player) {
    public enum Kind { FREE, WATCH, HUNT, DUEL }
    public static SpokeOrder free() { return new SpokeOrder(Kind.FREE, -1); }    public static SpokeOrder watch() { return new SpokeOrder(Kind.WATCH, -1); }    public static SpokeOrder hunt(int player) { return new SpokeOrder(Kind.HUNT, player); }    public static SpokeOrder duel(int player) { return new SpokeOrder(Kind.DUEL, player); }}
