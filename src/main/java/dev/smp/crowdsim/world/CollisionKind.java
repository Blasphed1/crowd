package dev.smp.crowdsim.world;

public enum CollisionKind {
    EMPTY(0),
    SOLID(1),
    FLUID(2),
    HAZARD(3);

    private final int bits;

    CollisionKind(int bits) {        this.bits = bits;
    }

    public int bits() {
        return bits;
    }

    public static CollisionKind fromBits(int bits) {
        return switch (bits & 3) {
            case 0 -> EMPTY;
            case 1 -> SOLID;
            case 2 -> FLUID;
            default -> HAZARD;
        };
    }
}
