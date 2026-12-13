package dev.smp.crowdsim.combat;

public final class VirtualDamageRules {
    private static final float MAX_ARMOR = 20.0f;
    private static final float ARMOR_RATIO = 0.2f;
    private static final float ARMOR_DIVIDER = 25.0f;
    private static final float MAX_PROTECTION = 20.0f;

    private VirtualDamageRules() { }

    public static float afterArmor(float damage, float armor, float toughness) {
        float armorFactor = 2.0f + toughness / 4.0f;
        float effectiveArmor = Math.min(MAX_ARMOR,
                Math.max(armor * ARMOR_RATIO, armor - damage / armorFactor));
        return damage * (1.0f - effectiveArmor / ARMOR_DIVIDER);
    }

    public static float afterProtection(float damage, float protectionEpf) {
        float protection = Math.max(0.0f, Math.min(MAX_PROTECTION, protectionEpf));
        return damage * (1.0f - protection / ARMOR_DIVIDER);
    }
}
