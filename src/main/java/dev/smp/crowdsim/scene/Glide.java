package dev.smp.crowdsim.scene;

import java.util.ArrayList;
import java.util.List;

public final class Glide {
    private Glide() { }

    public static List<Take.Frame> path(double fromX, double fromY, double fromZ, double toX, double toY, double toZ) {        double dx = toX - fromX, dz = toZ - fromZ, drop = fromY - toY;

        int ticks = (int) Math.max(30, Math.ceil(Math.hypot(Math.hypot(dx, dz), drop)));
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        List<Take.Frame> path = new ArrayList<>(ticks + 1);
        for (int i = 0; i <= ticks; i++) {
            double t = i / (double) ticks, left = 1.0 - t;
            double along = 1.0 - Math.pow(left, 1.4), high = Math.pow(left, 2.6);
            double flat = Math.hypot(dx, dz) * 1.4 * Math.pow(left, 0.4), falling = drop * 2.6 * Math.pow(left, 1.6);
            float pitch = (float) Math.toDegrees(Math.atan2(falling, Math.max(0.01, flat)));
            boolean flying = i < ticks;
            path.add(new Take.Frame(fromX + dx * along, toY + drop * high, fromZ + dz * along, yaw,
                    flying ? pitch : 0.0f, false, false, false, "air", flying));
        }
        return path;
    }
}
