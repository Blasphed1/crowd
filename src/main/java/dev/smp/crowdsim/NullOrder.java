package dev.smp.crowdsim;

record NullOrder(Kind kind, double x, double z, float yaw, int size, int player) {
    enum Kind { FREE, HOLD, FORMATION, ATTACK, RING, KNEEL }

    static NullOrder free() { return new NullOrder(Kind.FREE, 0, 0, 0, 0, -1); }
    static NullOrder hold() { return new NullOrder(Kind.HOLD, 0, 0, 0, 0, -1); }
    static NullOrder formUp(double x, double z, float yaw, int size) {
        return new NullOrder(Kind.FORMATION, x, z, yaw, size, -1);
    }
    static NullOrder attack(int player) { return new NullOrder(Kind.ATTACK, 0, 0, 0, 0, player); }

    static NullOrder ring(int player, int size) { return new NullOrder(Kind.RING, 0, 0, 0, size, player); }

    static NullOrder kneel(int player) { return new NullOrder(Kind.KNEEL, 0, 0, 0, 0, player); }

    boolean atAttention() { return kind == Kind.HOLD || kind == Kind.FORMATION || kind == Kind.RING
            || kind == Kind.KNEEL; }
}
