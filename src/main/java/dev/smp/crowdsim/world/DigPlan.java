package dev.smp.crowdsim.world;

public final class DigPlan {
    private DigPlan() {}

    public interface Solid { boolean at(int x, int y, int z); }
    public static final double LEVEL = 1.5;
    public static int[] next(Solid solid, int x, int y, int z, double toX, double toY, double toZ) {
        if (Math.abs(toX) < 1.0 && Math.abs(toZ) < 1.0) {
            if (toY >= LEVEL) return solid.at(x, y + 2, z) ? new int[] {x, y + 2, z} : null;
            if (toY <= -LEVEL) return solid.at(x, y - 1, z) ? new int[] {x, y - 1, z} : null;
            return null;
        }
        boolean xFirst = Math.abs(toX) >= Math.abs(toZ);
        for (int pass = 0; pass < 2; pass++) {
            boolean alongX = (pass == 0) == xFirst;
            double along = alongX ? toX : toZ;
            if (Math.abs(along) < 0.5) continue;
            int sx = alongX ? (along > 0 ? 1 : -1) : 0, sz = alongX ? 0 : (along > 0 ? 1 : -1);
            int ax = x + sx, az = z + sz;
            int[][] cells;
            if (toY >= LEVEL) cells = new int[][] {{x, y + 2, z}, {ax, y + 1, az}, {ax, y + 2, az}};
            else if (toY <= -LEVEL) cells = new int[][] {{ax, y, az}, {ax, y + 1, az}, {ax, y - 1, az}};
            else cells = new int[][] {{ax, y, az}, {ax, y + 1, az}};
            for (int[] cell : cells) if (solid.at(cell[0], cell[1], cell[2])) return cell;
        }
        return null;
    }
}
