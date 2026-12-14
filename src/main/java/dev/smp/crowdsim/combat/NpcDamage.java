package dev.smp.crowdsim.combat;

import dev.smp.crowdsim.state.CrowdState;
import dev.smp.crowdsim.ai.RegearRules;
public final class NpcDamage {
    public static final int REJECTED = 0, BLOCKED = 1, DIFFERENCE = 2, DAMAGED = 3, TOTEM = 4, KILLED = 5;
    public static final int EVENT_HURT = 1, EVENT_DEATH = 2, EVENT_TOTEM = 4, EVENT_BLOCKED = 8,
            EVENT_RESPAWN = 16, EVENT_POT = 32, EVENT_PEARL = 64, EVENT_PEARL_LAND = 128, EVENT_CART = 256, EVENT_POT_DRAW = 512, EVENT_BOW_DRAW = 1024, EVENT_SHOOT = 2048, EVENT_PILLAR = 4096,
            EVENT_CRYSTAL = 8192, EVENT_CRYSTAL_BLAST = 16384, EVENT_WIND = 32768, EVENT_SMASH = 65536,
            EVENT_ROCKET = 131072, EVENT_BUFF_DRAW = 262144, EVENT_CREEPER = 524288, EVENT_WEB = 1_048_576, EVENT_DIG = 2_097_152,
            EVENT_CRIT = 4_194_304, EVENT_SWEEP = 8_388_608, EVENT_POT_HOLD = 16_777_216, EVENT_WIND_THROW = 33_554_432,
            EVENT_ARMOR_BREAK = 67_108_864;

    public static final int EXTERNAL = -2;
    public static final float MAX_HEALTH = 20.0f;
    public static final int MAX_AIR = 300;

    public static final int IMMUNITY_TICKS = 10;
    public static final int SHIELD_DELAY_TICKS = 5;

    private NpcDamage() { }

    public static int hurt(CrowdState state, int slot, DamageKind kind, float amount, int attackerSlot) {
        return hurt(state, slot, kind, amount, attackerSlot, false, 0.0, 0.0, 0);
    }

    public static int hurt(CrowdState state, int slot, DamageKind kind, float amount, int attackerSlot,
                           boolean hasSource, double sourceX, double sourceZ, int breachLevel) {        if (slot < 0 || slot >= state.capacity
                || (state.flags[slot] & (CrowdState.ACTIVE | CrowdState.DEAD)) != CrowdState.ACTIVE
                || !(amount > 0.0f)) return REJECTED;
        if (kind.fire() && state.fireResistTicks[slot] > 0) return REJECTED;
        if (Float.isInfinite(amount)) amount = Float.MAX_VALUE;

        boolean immune = state.hurtInvulnTicks[slot] > 0;
        if (immune && amount <= state.lastHurt[slot]) return REJECTED;

        if (hasSource && blocks(state, slot, kind, sourceX, sourceZ)) {

            if (immune) return BLOCKED;
            state.damageEvents[slot] |= EVENT_BLOCKED;
            state.lastHurt[slot] = amount;
            state.hurtInvulnTicks[slot] = IMMUNITY_TICKS;
            return BLOCKED;
        }

        float effective = immune ? amount - state.lastHurt[slot] : amount;
        state.lastHurt[slot] = amount;
        state.damageKind[slot] = (byte) kind.ordinal();
        state.attackerSlot[slot] = attackerSlot;
        float damage = mitigate(state, slot, kind, effective, breachLevel);
        if (!immune && !kind.bypassesArmor() && state.armorBreakable[slot] != 0 && amount > 0.0f) {
            damageArmor(state, slot, amount);
        }
        float absorbed = Math.min(state.absorption[slot], damage);
        state.absorption[slot] -= absorbed;
        state.health[slot] = Math.max(0.0f, state.health[slot] - (damage - absorbed));
        if (!immune) {
            state.hurtInvulnTicks[slot] = IMMUNITY_TICKS;
            state.hurtTicks[slot] = 10;
            state.flags[slot] |= CrowdState.HURT;
            state.damageEvents[slot] |= EVENT_HURT;
        }

        if (state.health[slot] > 0.0f) return immune ? DIFFERENCE : DAMAGED;
        if (!kind.bypassesInvulnerability() && CombatGenomeRules.popTotem(state, slot)) {
            state.invisible[slot] = 0;
            applyTotemEffects(state, slot);
            state.damageEvents[slot] |= EVENT_TOTEM;
            return immune ? DIFFERENCE : TOTEM;
        }
        if (!state.mortal) {
            state.health[slot] = 1.0f;
            return immune ? DIFFERENCE : DAMAGED;
        }
        state.flags[slot] |= CrowdState.DEAD;
        state.deathTicks[slot] = 20 + Math.max(0, state.respawnDelayTicks);
        state.damageEvents[slot] |= EVENT_DEATH;
        state.fireTicks[slot] = 0;
        return immune ? DIFFERENCE : KILLED;
    }

    private static void damageArmor(CrowdState state, int slot, float rawAmount) {
        int units = Math.max(1, (int) Math.floor(rawAmount / 4.0f));
        for (int piece = 0; piece < 4; piece++) {
            if ((state.armorBrokenMask[slot] & (1 << piece)) != 0) continue;
            int idx = slot * 4 + piece;
            int dur = state.armorDurability[idx];
            if (dur <= 0) continue;
            int unb = state.armorUnbreaking[idx] & 0xff;
            int lost = 0;
            if (unb == 0) {
                lost = units;
            } else {
                int threshold = Math.round((0.6f + 0.4f / (unb + 1)) * 256.0f);
                int seed = state.entityId[slot] * 31 + slot * 7 + piece * 13 + dur * 17;
                for (int u = 0; u < units; u++) {
                    int h = seed + u * 29;
                    h = (h ^ (h >>> 16)) * 0x45d9f3b;
                    h ^= (h >>> 16);
                    if ((h & 0xff) < threshold) lost++;
                }
            }
            if (lost <= 0) continue;
            dur -= lost;
            if (dur <= 0) {
                state.armorDurability[idx] = 0;
                state.armorBrokenMask[slot] |= (byte) (1 << piece);
                state.armorJustBrokeMask[slot] |= (byte) (1 << piece);
                state.damageEvents[slot] |= EVENT_ARMOR_BREAK;
            } else {
                state.armorDurability[idx] = (short) dur;
            }
        }
    }

    private static float mitigate(CrowdState state, int slot, DamageKind kind, float damage, int breachLevel) {

        if (kind.damagesHelmet() && state.armorPoints[slot] > 0.0f) damage *= 0.75f;
        if (!kind.bypassesArmor()) {
            float armor = state.armorPoints[slot];
            float reduced = VirtualDamageRules.afterArmor(damage, armor, state.armorToughness[slot]);
            if (breachLevel > 0) {
                float effectiveness = Math.max(0.0f, 1.0f - reduced / damage - 0.15f * breachLevel);
                reduced = damage * (1.0f - effectiveness);
            }
            damage = reduced;
        }
        if (state.resistanceTicks[slot] > 0 && !kind.bypassesResistance()) {
            int remaining = Math.max(0, 25 - (state.resistanceAmplifier[slot] + 1) * 5);
            damage = damage * remaining / 25.0f;
        }
        if (kind.bypassesEnchantments()) return damage;
        float protection = state.protectionEpf[slot];
        if (kind.fire()) protection += state.fireEpf[slot];
        if (kind.explosion()) protection += state.blastEpf[slot];
        if (kind.projectile()) protection += state.projectileEpf[slot];
        if (kind.fall()) protection += state.featherFallingEpf[slot];
        return VirtualDamageRules.afterProtection(damage, protection);
    }

    private static boolean blocks(CrowdState state, int slot, DamageKind kind, double sourceX, double sourceZ) {
        if (kind.bypassesShield() || state.hasShield[slot] == 0 || state.itemUseState[slot] != 2
                || (state.itemUseTicks[slot] & 0xff) < SHIELD_DELAY_TICKS
                || state.shieldDisabledTicks[slot] > 0) return false;
        if (state.hasShield[slot] == 2) {
            int held = state.hotbarSlot[slot] & 0xff;
            if (state.weaponKindByHotbar[slot * CrowdState.HOTBAR_SIZE + held] != dev.smp.crowdsim.kit.ItemKinds.SHIELD)
                return false;
        }
        double yaw = Math.toRadians(state.yaw[slot]);
        double toSourceX = sourceX - state.x[slot], toSourceZ = sourceZ - state.z[slot];
        return -Math.sin(yaw) * toSourceX + Math.cos(yaw) * toSourceZ > 0.0;
    }

    private static void applyTotemEffects(CrowdState state, int slot) {
        state.fireTicks[slot] = 0;
        clearPotionEffects(state, slot);
        state.regenTicks[slot] = 900;
        state.regenAmplifier[slot] = 1;
        state.fireResistTicks[slot] = 800;
        state.absorption[slot] = 8.0f;
        state.absorptionTicks[slot] = 100;
    }

    private static void clearPotionEffects(CrowdState state, int slot) {
        state.resistanceTicks[slot] = 0;
        state.resistanceAmplifier[slot] = 0;
        state.strengthTicks[slot] = 0;
        state.strengthAmplifier[slot] = 0;
        state.speedTicks[slot] = 0;
        state.speedAmplifier[slot] = 0;
        state.slownessTicks[slot] = 0;
        state.slownessAmplifier[slot] = 0;
        state.weaknessTicks[slot] = 0;
        state.weaknessAmplifier[slot] = 0;
        state.jumpBoostTicks[slot] = 0;
        state.jumpBoostAmplifier[slot] = 0;
        state.hasteTicks[slot] = 0;
        state.hasteAmplifier[slot] = 0;
        state.miningFatigueTicks[slot] = 0;
        state.miningFatigueAmplifier[slot] = 0;
        state.slowFallingTicks[slot] = 0;
        state.blindnessTicks[slot] = 0;
        state.regenTicks[slot] = 0;
        state.regenAmplifier[slot] = 0;
        state.poisonTicks[slot] = 0;
        state.poisonAmplifier[slot] = 0;
        state.witherTicks[slot] = 0;
        state.witherAmplifier[slot] = 0;
        state.fireResistTicks[slot] = 0;
    }

    public static boolean knocksBack(int outcome) { return outcome >= DAMAGED; }

    public static boolean landed(int outcome) { return outcome >= DIFFERENCE; }

    public static void reset(CrowdState state, int slot) {
        state.mealCooldown[slot] = 0;
        state.potsUsed[slot] = state.potTimer[slot] = 0;
        state.swings[slot] = state.hitStreak[slot] = state.streakTicks[slot] = 0;
        state.pearlsUsed[slot] = state.websUsed[slot] = state.pearlTimer[slot] = 0;
        state.cartsUsed[slot] = state.cartTimer[slot] = 0;
        state.regearing[slot] = 0;
        state.regearTimer[slot] = 0;
        state.regearCooldown[slot] = 0;
        state.regearCount[slot] = 0;
        state.feintTimer[slot] = state.feintCooldown[slot] = 0;
        state.chunkWait[slot] = 0;
        state.webCooldown[slot] = 0;
        state.digTimer[slot] = state.digStuck[slot] = state.digCharged[slot] = 0;
        state.creepersUsed[slot] = state.creeperTimer[slot] = state.creeperMove[slot] = 0;
        state.arrowsUsed[slot] = state.bowTimer[slot] = 0;
        state.blocksUsed[slot] = state.pillarTimer[slot] = state.mealsUsed[slot] = 0;
        state.shakenTicks[slot] = state.commandedBy[slot] = 0;
        state.crystalsUsed[slot] = state.crystalTimer[slot] = 0;
        state.maceReactTicks[slot] = state.cartReactTicks[slot] = 0;
        state.cartThreatId[slot] = 0;
        state.anchorsUsed[slot] = 0;
        state.scripted[slot] = 0;
        state.windUsed[slot] = state.windTimer[slot] = 0;
        state.rocketsUsed[slot] = state.diveTimer[slot] = 0;
        state.stunSlamPending[slot] = state.rocketBoostTicks[slot] = 0;
        state.invisible[slot] = (byte) (state.innateInvis[slot] != 0 && state.totemCharges[slot] > 0 ? 1 : 0);
        state.buffsUsed[slot] = state.buffTimer[slot] = state.strengthTicks[slot] = state.speedTicks[slot] = 0;
        state.strengthAmplifier[slot] = state.speedAmplifier[slot] = 0;
        state.slownessTicks[slot] = state.weaknessTicks[slot] = state.jumpBoostTicks[slot] = 0;
        state.hasteTicks[slot] = state.miningFatigueTicks[slot] = state.slowFallingTicks[slot] = state.blindnessTicks[slot] = 0;
        state.slownessAmplifier[slot] = state.weaknessAmplifier[slot] = state.jumpBoostAmplifier[slot] = 0;
        state.hasteAmplifier[slot] = state.miningFatigueAmplifier[slot] = 0;
        state.focusSlot[slot] = state.focusPlayerId[slot] = -1;
        state.scanCooldown[slot] = state.noticeTicks[slot] = state.unseenTicks[slot] = state.tacticTicks[slot] = 0;
        state.tactic[slot] = state.strafeMemory[slot] = state.shieldHabit[slot] = 0;
        state.alliesNear[slot] = state.enemiesNear[slot] = 0;
        state.coverHeading[slot] = Float.NaN;
        state.quickDraw[slot] = 0;
        if (state.crossbow[slot] != 0) state.crossbow[slot] = CrowdState.CROSSBOW_EMPTY;
        state.provokerPlayer[slot] = -1;
        state.calmTicks[slot] = 0;
        state.hurtTicks[slot] = 0;
        state.hurtInvulnTicks[slot] = 0;
        state.lastHurt[slot] = 0.0f;
        state.fallDistance[slot] = state.landedFall[slot] = 0.0f;
        state.windLaunch[slot] = 0.0;
        state.absorption[slot] = 0.0f;
        state.absorptionTicks[slot] = 0;
        state.fireTicks[slot] = 0;
        state.airSupply[slot] = MAX_AIR;
        state.frozenTicks[slot] = 0;
        state.fireResistTicks[slot] = 0;
        state.regenTicks[slot] = 0;
        state.regenAmplifier[slot] = 0;
        state.poisonAmplifier[slot] = 0;
        state.witherAmplifier[slot] = 0;
        state.poisonTicks[slot] = 0;
        state.witherTicks[slot] = 0;
        state.resistanceTicks[slot] = 0;
        state.resistanceAmplifier[slot] = 0;
        state.shieldDisabledTicks[slot] = 0;
        state.armorBrokenMask[slot] = 0;
        state.armorJustBrokeMask[slot] = 0;
        state.cloudCooldown[slot] = 0;
        state.pathTicks[slot] = 0;
        state.stuckTicks[slot] = 0;
        state.damageEvents[slot] = 0;
        state.damageKind[slot] = 0;
        state.attackerSlot[slot] = -1;
        state.knockbackVelocityX[slot] = state.knockbackVelocityZ[slot] = 0.0f;
        state.knockbackTicks[slot] = 0;
    }

    public static void resupply(CrowdState state, int slot) {
        state.potsUsed[slot] = state.pearlsUsed[slot] = state.websUsed[slot] = state.cartsUsed[slot] = 0;
        state.creepersUsed[slot] = state.arrowsUsed[slot] = state.blocksUsed[slot] = state.mealsUsed[slot] = 0;
        state.crystalsUsed[slot] = state.anchorsUsed[slot] = state.windUsed[slot] = state.rocketsUsed[slot] = 0;
        state.buffsUsed[slot] = 0;
        state.health[slot] = 20.0f;
        state.fireTicks[slot] = 0;
        state.regearing[slot] = 0;
        state.regearTimer[slot] = 0;
        state.regearCooldown[slot] = (short) RegearRules.COOLDOWN_TICKS;
        state.regearCount[slot]++;
    }

    private static int interval(int base, int amplifier) {
        return Math.max(1, base >> Math.min(30, amplifier));
    }

    public static void ignite(CrowdState state, int slot, int ticks) {
        int level = state.fireProtectionLevel[slot];
        int reduced = (int) Math.floor(ticks * Math.max(0.0, 1.0 - 0.15 * level));
        if (state.fireTicks[slot] < reduced) state.fireTicks[slot] = reduced;
    }

    public static void tickEffects(CrowdState state, int slot) {
        if ((state.flags[slot] & CrowdState.ACTIVE) == 0) return;
        if (state.hurtInvulnTicks[slot] > 0) state.hurtInvulnTicks[slot]--;
        if (state.hurtTicks[slot] > 0) state.hurtTicks[slot]--;
        if (state.hurtTicks[slot] == 0) state.flags[slot] &= ~CrowdState.HURT;
        if ((state.flags[slot] & CrowdState.DEAD) != 0) return;
        if (state.shieldDisabledTicks[slot] > 0) state.shieldDisabledTicks[slot]--;
        if (state.resistanceTicks[slot] > 0) state.resistanceTicks[slot]--;
        if (state.fireResistTicks[slot] > 0) state.fireResistTicks[slot]--;
        if (state.strengthTicks[slot] > 0) state.strengthTicks[slot]--;
        if (state.speedTicks[slot] > 0) state.speedTicks[slot]--;
        if (state.slownessTicks[slot] > 0) state.slownessTicks[slot]--;
        if (state.weaknessTicks[slot] > 0) state.weaknessTicks[slot]--;
        if (state.jumpBoostTicks[slot] > 0) state.jumpBoostTicks[slot]--;
        if (state.hasteTicks[slot] > 0) state.hasteTicks[slot]--;
        if (state.miningFatigueTicks[slot] > 0) state.miningFatigueTicks[slot]--;
        if (state.slowFallingTicks[slot] > 0) state.slowFallingTicks[slot]--;
        if (state.blindnessTicks[slot] > 0) state.blindnessTicks[slot]--;
        if (state.cloudCooldown[slot] > 0) state.cloudCooldown[slot]--;
        if (state.absorptionTicks[slot] > 0 && --state.absorptionTicks[slot] == 0) state.absorption[slot] = 0.0f;
        if (state.regenTicks[slot] > 0) {
            if (state.regenTicks[slot] % interval(50, state.regenAmplifier[slot]) == 0)
                state.health[slot] = Math.min(MAX_HEALTH, state.health[slot] + 1.0f);
            state.regenTicks[slot]--;
        }
        if (state.poisonTicks[slot] > 0) {
            if (state.poisonTicks[slot] % interval(25, state.poisonAmplifier[slot]) == 0 && state.health[slot] > 1.0f)
                hurt(state, slot, DamageKind.MAGIC, Math.min(1.0f, state.health[slot] - 1.0f), -1);
            state.poisonTicks[slot]--;
        }
        if (state.witherTicks[slot] > 0) {
            if (state.witherTicks[slot] % interval(40, state.witherAmplifier[slot]) == 0) hurt(state, slot, DamageKind.WITHER, 1.0f, -1);
            if (state.witherTicks[slot] > 0) state.witherTicks[slot]--;
        }
    }
}
