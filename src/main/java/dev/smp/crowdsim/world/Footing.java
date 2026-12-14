package dev.smp.crowdsim.world;

import dev.smp.crowdsim.ai.Perception;
public final class Footing {
    private static final double LOOK_AHEAD = 1.2;
    public static final int SAFE_DROP = 4;
    public static final int CHASE_DROP = 12;
    private static final double[] DETOURS = {0.0, Math.PI / 6, -Math.PI / 6, Math.PI / 3, -Math.PI / 3,
            Math.PI * 0.55, -Math.PI * 0.55, Math.PI * 0.78, -Math.PI * 0.78};
    private static final double[] COVER_TURNS = {0.0, Math.PI / 4, -Math.PI / 4, Math.PI / 2, -Math.PI / 2,
            Math.PI * 0.75, -Math.PI * 0.75};
    private static final double COVER_DISTANCE = 3.5;

    private Footing() { }

    public static boolean safe(CollisionWorldCache world, double x, double y, double z, double dirX, double dirZ, double ahead, boolean wade) {
        return safe(world, x, y, z, dirX, dirZ, ahead, wade, SAFE_DROP);
    }

    public static boolean safe(CollisionWorldCache world, double x, double y, double z, double dirX, double dirZ, double ahead, boolean wade, int maxDrop) {
        int blockX = (int) Math.floor(x + dirX * ahead), blockZ = (int) Math.floor(z + dirZ * ahead);
        int feet = (int) Math.floor(y + 0.1);
        if (world.chunk(blockX >> 4, blockZ >> 4) == null) return false;
        if (dropsIntoVoid(world, blockX, feet, blockZ)) return false;
        if (world.getBlock(blockX, feet, blockZ) == CollisionKind.HAZARD) return false;
        if (world.isSolid(blockX, feet, blockZ)) {
            int curX = (int) Math.floor(x), curZ = (int) Math.floor(z);
            return !world.isSolid(blockX, feet + 1, blockZ)
                    && !world.isSolid(blockX, feet + 2, blockZ)
                    && !world.isSolid(curX, feet + 2, curZ);
        }
        if (world.isSolid(blockX, feet + 1, blockZ)) return false;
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

    public static boolean dropsIntoVoid(CollisionWorldCache world, int bx, int feetY, int bz) {
        if (world == null) return false;
        BitPackedChunkCache chunk = world.chunk(bx >> 4, bz >> 4);
        if (chunk == null) return false;
        int localX = bx & 15, localZ = bz & 15;
        int surface = chunk.heightAt(localX, localZ);
        if (surface < chunk.minY()) return true;
        if (surface < feetY) return false;
        int startY = Math.min(feetY, chunk.maxYExclusive() - 1);
        for (int y = startY; y >= chunk.minY(); y--) {
            if (chunk.get(localX, y, localZ) == CollisionKind.SOLID) return false;
        }
        return true;
    }

    public static boolean nearVoidEdge(CollisionWorldCache world, double x, double y, double z) {
        return nearTrapOrDropEdge(world, x, y, z, SAFE_DROP);
    }

    public static boolean nearTrapOrDropEdge(CollisionWorldCache world, double x, double y, double z, int maxSafeDrop) {
        if (world == null) return false;
        int feet = (int) Math.floor(y + 0.1);
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        if (dropsIntoVoid(world, bx, feet, bz)) return false;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                int nx = bx + dx, nz = bz + dz;
                double cx = Math.max(nx, Math.min(x, nx + 1.0));
                double cz = Math.max(nz, Math.min(z, nz + 1.0));
                double distSq = (cx - x) * (cx - x) + (cz - z) * (cz - z);
                if (distSq > 0.72 * 0.72) continue;
                if (dropsIntoVoid(world, nx, feet, nz)
                        || world.getBlock(nx, feet, nz) == CollisionKind.HAZARD
                        || world.getBlock(nx, feet - 1, nz) == CollisionKind.HAZARD) {
                    return true;
                }
            }
        }
        return false;
    }

    public static boolean isUnsafeTrapCell(CollisionWorldCache world, int bx, int feetY, int bz, int maxSafeDrop) {
        if (world == null) return false;
        if (world.chunk(bx >> 4, bz >> 4) == null) return true;
        if (dropsIntoVoid(world, bx, feetY, bz)) return true;
        if (world.getBlock(bx, feetY, bz) == CollisionKind.HAZARD
                || world.getBlock(bx, feetY - 1, bz) == CollisionKind.HAZARD) {
            return true;
        }
        if (world.isSolid(bx, feetY, bz) || world.isSolid(bx, feetY - 1, bz)) return false;
        for (int depth = 1; depth <= maxSafeDrop; depth++) {
            CollisionKind kind = world.getBlock(bx, feetY - depth, bz);
            if (kind == CollisionKind.HAZARD) return true;
            if (kind == CollisionKind.SOLID || kind == CollisionKind.FLUID) return false;
        }
        return true;
    }

    public static boolean isWallAhead(CollisionWorldCache world, double x, double y, double z, double dirX, double dirZ) {
        if (world == null) return false;
        int feet = (int) Math.floor(y + 0.1);
        int curX = (int) Math.floor(x), curZ = (int) Math.floor(z);
        int steppedFeet = feet;
        for (double dist = 0.65; dist <= 1.25; dist += 0.55) {
            int bx = (int) Math.floor(x + dirX * dist);
            int bz = (int) Math.floor(z + dirZ * dist);
            if (world.chunk(bx >> 4, bz >> 4) == null) return true;
            if (world.isSolid(bx, steppedFeet + 1, bz)) return true;
            if (world.isSolid(bx, steppedFeet, bz)) {
                if (world.isSolid(bx, steppedFeet + 2, bz) || world.isSolid(curX, steppedFeet + 2, curZ)) {
                    return true;
                }
                // Climbable 1-block step: check any further block ahead from the climbed level.
                steppedFeet++;
                curX = bx;
                curZ = bz;
            }
        }
        return false;
    }

    public static double detour(CollisionWorldCache world, double x, double y, double z, double dirX, double dirZ,                         boolean wade) {
        return detour(world, x, y, z, dirX, dirZ, wade, SAFE_DROP);
    }

    public static double detour(CollisionWorldCache world, double x, double y, double z, double dirX, double dirZ, boolean wade, int maxDrop) {
        for (double turn : DETOURS) {
            double cos = Math.cos(turn), sin = Math.sin(turn);
            double tx = dirX * cos - dirZ * sin, tz = dirX * sin + dirZ * cos;
            if (!safe(world, x, y, z, tx, tz, 0.7, wade, maxDrop)) continue;
            int nearX = (int) Math.floor(x + tx * 0.7), nearZ = (int) Math.floor(z + tz * 0.7);
            double nextY = world != null && world.isSolid(nearX, (int) Math.floor(y + 0.1), nearZ) ? y + 1.0 : y;
            if (safe(world, x, nextY, z, tx, tz, LOOK_AHEAD, wade, maxDrop)) {
                return turn;
            }
        }
        return Double.NaN;
    }

    public static float coverHeading(CollisionWorldCache world, double x, double y, double z, double threatX, double threatY, double threatZ) {        double away = Math.atan2(z - threatZ, x - threatX);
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
