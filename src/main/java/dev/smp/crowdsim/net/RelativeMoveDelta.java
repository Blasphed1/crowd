package dev.smp.crowdsim.net;

public final class RelativeMoveDelta {
    private static final double POSITION_SCALE = 4_096.0;

    private RelativeMoveDelta() { }

    public static int encode(double position, double[] lastSentPositions, int slot) {
        int delta = (int) Math.floor((position - lastSentPositions[slot]) * POSITION_SCALE);
        if (delta != 0) {
            lastSentPositions[slot] += delta / POSITION_SCALE;
        }
        return delta;
    }
}
