package dev.smp.crowdsim.combat;

public final class WeaponStats {
    private WeaponStats() { }

    public static float sharpnessBonus(int level) {
        return level <= 0 ? 0.0f : 0.5f + 0.5f * level;
    }

    public static float damage(double attackDamageAttribute, int sharpnessLevel) {
        return (float) (attackDamageAttribute + sharpnessBonus(sharpnessLevel));
    }

    public static int cooldownTicks(double attackSpeedAttribute) {
        if (!Double.isFinite(attackSpeedAttribute) || attackSpeedAttribute <= 0.0) return 20;
        return Math.max(1, (int) Math.ceil(20.0 / attackSpeedAttribute));
    }
}
