package dev.smp.crowdsim.ai;

public final class PearlFlight {
    private PearlFlight() {}

    public static double[] velocity(double[] from, double[] to, int ticks) {        double drag = 1.0, travelled = 0.0, gravityVelocity = 0.0, fallen = 0.0;
        for (int i = 0; i < ticks; i++) {
            travelled += drag;
            fallen += gravityVelocity;
            drag *= 0.99;
            gravityVelocity = gravityVelocity * 0.99 - 0.03;
        }
        return new double[] {(to[0] - from[0]) / travelled, (to[1] - from[1] - fallen) / travelled,
                (to[2] - from[2]) / travelled};
    }
}
