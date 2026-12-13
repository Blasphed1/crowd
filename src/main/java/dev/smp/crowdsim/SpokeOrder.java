package dev.smp.crowdsim;

record SpokeOrder(Kind kind, int player) {
    enum Kind { FREE, WATCH, HUNT, DUEL }

    static SpokeOrder free() { return new SpokeOrder(Kind.FREE, -1); }
    static SpokeOrder watch() { return new SpokeOrder(Kind.WATCH, -1); }
    static SpokeOrder hunt(int player) { return new SpokeOrder(Kind.HUNT, player); }
    static SpokeOrder duel(int player) { return new SpokeOrder(Kind.DUEL, player); }
}
