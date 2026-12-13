package dev.smp.crowdsim.ai;

public final class UtilityPlacementRules {
    private static final double WEB_REACH_SQUARED = 16.0;

    private static final int PLAYER_WEB_GAP = 200;

    public static boolean shouldWebPlayer(double distanceSquared, int used, int carried, long tick, long lastWebbed) {        return distanceSquared <= WEB_REACH_SQUARED && used < carried && tick - lastWebbed >= PLAYER_WEB_GAP;
    }

    public static final boolean APPLY_FLUID_PHYSICS = true;
    private UtilityPlacementRules() { }
    public static boolean shouldPlaceCobweb(boolean active, boolean hasCobweb, boolean targetClose,
                                             boolean destinationAir, long tick, long lastPlacedTick) {        return active && hasCobweb && targetClose && destinationAir && tick - lastPlacedTick >= 80;
    }

    public static boolean shouldPlaceWater(boolean pvpActor, float verticalVelocity, boolean hasWaterBucket,
                                           boolean destinationAir, boolean solidDirectlyBelow,                                           double distanceAboveGround) {
        return pvpActor && verticalVelocity < -0.35f && hasWaterBucket && destinationAir
                && solidDirectlyBelow && Double.isFinite(distanceAboveGround)
                && distanceAboveGround >= 0.0

                && distanceAboveGround <= Math.max(1.5, -verticalVelocity * 1.5);
    }

    public static boolean fallWouldHurt(float fallenSoFar, double stillToFall) {
        return fallenSoFar + Math.max(0.0, stillToFall) > 3.0;
    }

    public static int waterPlacementY(int solidBlockY) {
        return solidBlockY + 1;
    }
}
