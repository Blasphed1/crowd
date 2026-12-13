package dev.smp.crowdsim;

final class Footing {
    private static final double LOOK_AHEAD = 1.2;
    static final int SAFE_DROP = 4;

    static final int CHASE_DROP = 12;
    private static final double[] DETOURS = {0.0, Math.PI / 3, -Math.PI / 3, Math.PI * 0.6, -Math.PI * 0.6};
    private static final double[] COVER_TURNS = {0.0, Math.PI / 4, -Math.PI / 4, Math.PI / 2, -Math.PI / 2,
            Math.PI * 0.75, -Math.PI * 0.75};
    private static final double COVER_DISTANCE = 3.5;

    private Footing() { }

    static boolean safe(CollisionWorldCache world, double x, double y, double z, double dirX, double dirZ,
                        double ahead, boolean wade) {
        return safe(world, x, y, z, dirX, dirZ, ahead, wade, SAFE_DROP);
    }

    static boolean safe(CollisionWorldCache world, double x, double y, double z, double dirX, double dirZ,
                        double ahead, boolean wade, int maxDrop) {
        int blockX = (int) Math.floor(x + dirX * ahead), blockZ = (int) Math.floor(z + dirZ * ahead);
        int feet = (int) Math.floor(y + 0.1);
        if (world.chunk(blockX >> 4, blockZ >> 4) == null) return false;
        if (world.isSolid(blockX, feet, blockZ)) return true;
        boolean wading = world.isFluid((int) Math.floor(x), feet, (int) Math.floor(z));
        for (int depth = 0; depth <= maxDrop; depth++) {
            CollisionKind kind = world.getBlock(blockX, feet - depth, blockZ);
            if (kind == CollisionKind.HAZARD) return false;

            if (kind == CollisionKind.FLUID) {
                return wading || wade && world.getBlock(blockX, feet - depth - 1, blockZ) == CollisionKind.SOLID;
            }
            if (kind == CollisionKind.SOLID) return true;
        }
        return false;
    }

    static double detour(CollisionWorldCache world, double x, double y, double z, double dirX, double dirZ,
                         boolean wade) {
        return detour(world, x, y, z, dirX, dirZ, wade, SAFE_DROP);
    }

    static double detour(CollisionWorldCache world, double x, double y, double z, double dirX, double dirZ,
                         boolean wade, int maxDrop) {
        for (double turn : DETOURS) {
            double cos = Math.cos(turn), sin = Math.sin(turn);
            if (safe(world, x, y, z, dirX * cos - dirZ * sin, dirX * sin + dirZ * cos, LOOK_AHEAD, wade, maxDrop)) {
                return turn;
            }
        }
        return Double.NaN;
    }

    static float coverHeading(CollisionWorldCache world, double x, double y, double z,
                              double threatX, double threatY, double threatZ) {
        double away = Math.atan2(z - threatZ, x - threatX);
        for (double turn : COVER_TURNS) {
            double heading = away + turn, dirX = Math.cos(heading), dirZ = Math.sin(heading);
            double spotX = x + dirX * COVER_DISTANCE, spotZ = z + dirZ * COVER_DISTANCE;
            if (!safe(world, x, y, z, dirX, dirZ, LOOK_AHEAD, false)
                    || !safe(world, x, y, z, dirX, dirZ, COVER_DISTANCE, false)
                    || !world.clearLine(x, y + 0.5, z, spotX, y + 0.5, spotZ)
                    || Perception.canSee(world, threatX, threatY, threatZ, spotX, y, spotZ)) continue;
            return (float) heading;
        }
        return Float.NaN;
    }
}
