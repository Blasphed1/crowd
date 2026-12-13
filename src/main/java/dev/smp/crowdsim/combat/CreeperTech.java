package dev.smp.crowdsim.combat;

public final class CreeperTech {
    public enum Move { NONE, CANNON, TNT_CANNON, DOUBLE_CANNON, DUNK, WEB, JUMP_PAD, CREEPER_THROW }
    public static final double MIN_RANGE = 3.5, MAX_RANGE = 28.0, WEB_RANGE = 5.0, JUMP_PAD_RANGE = 8.0;
    public static final float ESCAPE_HEALTH = 8.0f;    private static final double GRAVITY = 0.04, DRAG = 0.98;

    private CreeperTech() { }

    public static Move choose(double apart, double dy, float health, boolean closing, int roll) {        if (apart < MIN_RANGE || apart > MAX_RANGE) return Move.NONE;
        if (health <= ESCAPE_HEALTH && apart <= JUMP_PAD_RANGE) return Move.JUMP_PAD;
        if (closing && apart <= WEB_RANGE) return Move.WEB;
        if (apart <= 10.0 && dy <= -3.0) return Move.DUNK;
        if (dy >= 2.0 && apart >= 8.0 || apart > 16.0 && Math.floorMod(roll, 2) == 1) return Move.DOUBLE_CANNON;
        if (apart > 14.0) return Move.TNT_CANNON;
        if (apart < 4.5) return Move.NONE;

        return Math.floorMod(roll, 4) == 2 ? Move.CREEPER_THROW : Move.CANNON;
    }

    public static int busyTicks(Move move) {        return switch (move) {
            case WEB -> 14;
            case JUMP_PAD -> 12;
            case CREEPER_THROW -> 22;
            case DUNK -> 34;
            case DOUBLE_CANNON -> 44;
            case TNT_CANNON -> 26;
            default -> 30;
        };
    }

    public static int flightTicks(double apart, boolean lob) {        int ticks = (int) Math.round(lob ? 10.0 + apart * 0.9 : 8.0 + apart * 0.5);
        return Math.max(8, Math.min(40, ticks));
    }

    public static double[] lob(double dx, double dy, double dz, int ticks) {
        double along = 0.0, speed = 1.0;
        double riseFromOne = 0.0, fallAlone = 0.0, vy = 1.0, vyFall = 0.0;
        for (int t = 0; t < ticks; t++) {
            along += speed;
            speed *= DRAG;
            vy -= GRAVITY;
            riseFromOne += vy;
            vy *= DRAG;
            vyFall -= GRAVITY;
            fallAlone += vyFall;
            vyFall *= DRAG;
        }

        double perUnit = riseFromOne - fallAlone;
        return new double[] {dx / along, (dy - fallAlone) / perUnit, dz / along};
    }
}
