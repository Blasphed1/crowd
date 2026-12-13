package dev.smp.crowdsim.ai;

public final class Formation {
    public static final double SPACING = 1.6;
    private Formation() { }

    public static final double RING_RADIUS = 7.0;
    private static int fits(double radius) { return (int) (Math.PI * 2.0 * radius / SPACING); }

    public static double[] ring(int index, int size, double x, double z) {        size = Math.max(size, index + 1);
        double radius = RING_RADIUS;
        int before = 0, ring = 0;
        while (index >= before + fits(radius)) {
            before += fits(radius);
            radius += SPACING;
            ring++;
        }
        int here = Math.min(fits(radius), size - before);

        double angle = Math.PI * 2.0 * (index - before + (ring & 1) * 0.5) / here;
        return new double[] {x + Math.cos(angle) * radius, z + Math.sin(angle) * radius};
    }

    public static double[] spot(int index, int size, double x, double z, float yaw) {        int width = Math.max(1, (int) Math.ceil(Math.sqrt(Math.max(size, index + 1) * 2.5)));
        int row = index / width;
        int inRow = Math.max(1, Math.min(width, Math.max(size, index + 1) - row * width));
        double across = (index % width - (inRow - 1) / 2.0) * SPACING;
        double back = (row + 1) * SPACING;
        double radians = Math.toRadians(yaw);
        double forwardX = -Math.sin(radians), forwardZ = Math.cos(radians);
        return new double[] {x - forwardX * back - forwardZ * across, z - forwardZ * back + forwardX * across};
    }
}
