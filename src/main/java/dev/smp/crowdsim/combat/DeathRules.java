package dev.smp.crowdsim.combat;

public final class DeathRules {
    private DeathRules() { }

    public static boolean bodyGone(int deathTicks, int respawnDelayTicks) {
        return deathTicks <= Math.max(0, respawnDelayTicks) + 1;
    }

    public static double[] scatter(float speedRoll, float angleRoll) {
        double speed = speedRoll * 0.5, angle = angleRoll * Math.PI * 2.0;
        return new double[]{-Math.sin(angle) * speed, 0.2, Math.cos(angle) * speed};
    }
}
