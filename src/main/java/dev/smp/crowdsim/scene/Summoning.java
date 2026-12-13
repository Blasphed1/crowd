package dev.smp.crowdsim.scene;

public final class Summoning {
    public static final int MIN_FLIGHT = 12, MAX_FLIGHT = 50;    private static final double GOLDEN_ANGLE = 2.399963229728653;
    private static final double BLOCKS_PER_TICK = 1.4;

    private Summoning() { }

    public static double[][] spots(double x, double z, int count, double radius) {        double[][] spots = new double[count][2];
        for (int i = 0; i < count; i++) {
            double radial = count <= 1 ? 0.0 : radius * Math.sqrt(i / (double) (count - 1));
            spots[i][0] = x + Math.cos(i * GOLDEN_ANGLE) * radial;
            spots[i][1] = z + Math.sin(i * GOLDEN_ANGLE) * radial;
        }
        return spots;
    }

    public static int flightTicks(double distance) {        return Math.max(MIN_FLIGHT, Math.min(MAX_FLIGHT, (int) Math.round(distance / BLOCKS_PER_TICK)));
    }

    public static double[] launch(double fromX, double fromY, double fromZ, double toX, double toY, double toZ, int ticks) {        double drag = 1.0, travelled = 0.0, fall = 0.0, fallen = 0.0;
        for (int i = 0; i < ticks; i++) {
            drag *= 0.99;
            travelled += drag;
            fall = (fall + 0.03) * 0.99;
            fallen += fall;
        }
        return new double[] {(toX - fromX) / travelled, (toY - fromY + fallen) / travelled, (toZ - fromZ) / travelled};
    }
}
