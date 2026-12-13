package dev.smp.crowdsim.director;

public final class DirectorValues {
    private DirectorValues() { }

    public static int step(int value, int by, int minimum, int maximum) {        return Math.max(minimum, Math.min(maximum, value + by));
    }

    public static double step(double value, double by, double minimum, double maximum) {
        return Math.max(minimum, Math.min(maximum, Math.round((value + by) * 100.0) / 100.0));
    }
}
