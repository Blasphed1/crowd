package dev.smp.crowdsim.combat;

public final class CombatHitRules {
    private CombatHitRules() { }

    public static float attackDamage(float attribute, float enchantBonus, float strength,
                                     boolean critical, float maceBonus) {        float charge = Math.max(0.0f, Math.min(1.0f, strength));
        float base = attribute * (0.2f + charge * charge * 0.8f) + maceBonus;
        if (critical) base *= 1.5f;
        return base + enchantBonus * charge;
    }

    public static float maceBonus(double fallDistance, int densityLevel) {
        if (!(fallDistance > 1.5)) return 0.0f;
        double bonus = fallDistance <= 3.0 ? 4.0 * fallDistance
                : fallDistance <= 8.0 ? 12.0 + 2.0 * (fallDistance - 3.0) : 22.0 + fallDistance - 8.0;
        return (float) (bonus + 0.5 * Math.max(0, densityLevel) * fallDistance);
    }

    public static boolean isSprintHit(boolean sprinting, float strength) {
        return sprinting && strength > 0.9f;
    }

    public static float extraKnockback(boolean sprintHit, int knockbackLevel) {
        return (sprintHit ? 0.5f : 0.0f) + Math.max(0, knockbackLevel) * 0.5f;
    }

    public static boolean isCritical(float attackStrength, boolean onGround, float fallDistance, boolean inWater,
                                     boolean climbing, boolean passenger, boolean blinded, boolean sprinting) {        return Float.isFinite(attackStrength) && attackStrength > 0.9f && !onGround
                && fallDistance > 0.0f && !inWater && !climbing && !passenger && !blinded && !sprinting;
    }

    public static double effectiveMeleeReach(double targetTowardsSpeed, boolean targetAirborne, long swingSeed) {
        double base = 2.6 + Math.floorMod(swingSeed * 0x9e3779b9L, 26L) * 0.01;
        double boost = targetTowardsSpeed > 0.16 || targetAirborne ? 0.15 : 0.0;
        return Math.min(3.0, base + boost);
    }

    public static boolean withinReach(double eyeX, double eyeY, double eyeZ,
                                      double npcX, double npcY, double npcZ, double reach) {        double dx = Math.max(Math.abs(eyeX - npcX) - 0.3, 0.0);
        double dy = Math.max(Math.max(npcY - eyeY, eyeY - (npcY + 1.8)), 0.0);
        double dz = Math.max(Math.abs(eyeZ - npcZ) - 0.3, 0.0);
        return dx * dx + dy * dy + dz * dz <= reach * reach;
    }
}
