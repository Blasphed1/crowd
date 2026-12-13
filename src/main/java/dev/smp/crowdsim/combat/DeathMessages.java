package dev.smp.crowdsim.combat;

import net.kyori.adventure.text.Component;

public final class DeathMessages {
    private static final double SIGNIFICANT_FALL = 5.0;

    private DeathMessages() { }

    private static boolean namesKiller(DamageKind kind) {
        return switch (kind) {
            case PLAYER_ATTACK, MACE_SMASH, ARROW, TRIDENT, FIREBALL, WIND_CHARGE, INDIRECT_MAGIC, SPEAR, MOB_ATTACK,
                    MOB_PROJECTILE, THORNS, WITHER_SKULL, SONIC_BOOM -> true;
            default -> false;
        };
    }

    private static boolean hasItemForm(DamageKind kind) {
        return switch (kind) {
            case PLAYER_ATTACK, MACE_SMASH, ARROW, TRIDENT, FIREBALL, WIND_CHARGE, INDIRECT_MAGIC, SPEAR,
                    MOB_ATTACK, MOB_PROJECTILE, THORNS, WITHER_SKULL, SONIC_BOOM, EXPLOSION, FIREWORKS -> true;
            default -> false;
        };
    }

    public static Component of(DamageKind kind, Component victim, Component killer, Component credit,
                               Component weapon, double fallDistance) {        if (kind == DamageKind.BAD_RESPAWN_POINT) {
            return Component.translatable("death.attack.badRespawnPoint.message", victim, Component.text("[")
                    .append(Component.translatable("death.attack.badRespawnPoint.link")).append(Component.text("]")));
        }
        if (kind == DamageKind.FALL && fallDistance > SIGNIFICANT_FALL) {
            Component attacker = killer != null ? killer : credit;
            return attacker == null ? Component.translatable("death.fell.accident.generic", victim)
                    : Component.translatable("death.fell.assist", victim, attacker);
        }
        if (killer == null && kind == DamageKind.INDIRECT_MAGIC) kind = DamageKind.MAGIC;

        if (killer == null && namesKiller(kind)) {
            killer = credit;
            if (killer == null) return Component.translatable("death.attack.generic", victim);
        }
        String key = "death.attack." + kind.messageId();

        if (kind == DamageKind.EXPLOSION && killer != null) key += ".player";
        if (killer == null) {
            return credit == null ? Component.translatable(key, victim)
                    : Component.translatable(key + ".player", victim, credit);
        }

        if (weapon != null && !hasItemForm(kind)) weapon = null;
        return weapon == null ? Component.translatable(key, victim, killer)
                : Component.translatable(key + ".item", victim, killer, weapon);
    }
}
