package dev.smp.crowdsim.ai;

import java.util.ArrayList;
import java.util.List;

public final class RingPlan {

    public static final int PER_PLACE = 24;    public static final double PACK = 4.0;    public static final int MIN_PLACES = 48;    private static final double SPACING = PACK * 2.0;

    public record Segment(double x, double z, int count) { }
    private RingPlan() { }

    public static List<Segment> segments(double centerX, double centerZ, double radius, int count) {
        int places = Math.max((count + PER_PLACE - 1) / PER_PLACE, Math.min(count, MIN_PLACES));
        List<Segment> out = new ArrayList<>(places);
        int left = count, made = 0;
        for (int row = 0; made < places; row++) {
            double r = radius + row * SPACING;
            int fit = Math.max(1, (int) Math.floor(2.0 * Math.PI * r / SPACING));
            int here = Math.min(fit, places - made);
            for (int i = 0; i < here; i++) {
                double angle = 2.0 * Math.PI * i / here;
                int share = Math.min(PER_PLACE, Math.max(1, (int) Math.ceil(left / (double) (places - made))));
                out.add(new Segment(centerX + Math.cos(angle) * r, centerZ + Math.sin(angle) * r, share));
                left -= share;
                made++;
            }
        }
        return out;
    }
}
