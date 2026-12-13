package dev.smp.crowdsim.scene;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class Take {
    private Take() { }

    public record Frame(double x, double y, double z, float yaw, float pitch, boolean crouching, boolean sprinting, boolean swing, String held, boolean gliding) { }
    public static List<String> write(List<Frame> frames) {        List<String> lines = new ArrayList<>(frames.size());
        for (Frame f : frames)
            lines.add(String.format(Locale.ROOT, "%s %s %s %s %s %d %s", f.x(), f.y(), f.z(), f.yaw(), f.pitch(),
                    (f.crouching() ? 1 : 0) | (f.sprinting() ? 2 : 0) | (f.swing() ? 4 : 0) | (f.gliding() ? 8 : 0), f.held()));
        return lines;
    }

    public static List<Frame> read(List<String> lines) {        List<Frame> frames = new ArrayList<>(lines.size());
        for (String line : lines) {
            String[] part = line.split(" ");
            if (part.length != 7) throw new IllegalArgumentException("not a frame: " + line);

            int flags = Integer.parseInt(part[5]);
            frames.add(new Frame(Double.parseDouble(part[0]), Double.parseDouble(part[1]),
                    Double.parseDouble(part[2]), Float.parseFloat(part[3]), Float.parseFloat(part[4]),
                    (flags & 1) != 0, (flags & 2) != 0, (flags & 4) != 0, part[6], (flags & 8) != 0));
        }
        return frames;
    }
}
