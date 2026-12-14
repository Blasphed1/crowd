package dev.smp.crowdsim.world;

import dev.smp.crowdsim.state.CrowdState;
import dev.smp.crowdsim.combat.DamageKind;
import dev.smp.crowdsim.combat.NpcDamage;
public final class EnvironmentRules {
    public static final int IN_LAVA = 1, IN_FIRE = 2, IN_SOUL_FIRE = 4, ON_CAMPFIRE = 8, ON_SOUL_CAMPFIRE = 16,
            CACTUS = 32, BERRY_BUSH = 64, HOT_FLOOR = 128, IN_WATER = 256, EYE_IN_WATER = 512,
            IN_WALL = 1_024, POWDER_SNOW = 2_048, COBWEB = 4_096, ON_HAY = 8_192, ON_BED = 16_384,
            ON_SLIME = 32_768, CLIMBABLE = 65_536, ON_STALAGMITE = 131_072, WITHER_ROSE = 262_144,
            ALL_COBWEB = 524_288;
    private static final int FROZEN_TICKS = 140;

    private EnvironmentRules() { }

    public static void apply(CrowdState state, int slot, int contacts, long tick, int minY, int difficulty) {
        if ((state.flags[slot] & (CrowdState.ACTIVE | CrowdState.DEAD)) != CrowdState.ACTIVE) return;
        if (state.y[slot] < minY - 64) hurt(state, slot, DamageKind.OUT_OF_WORLD, 4.0f);
        boolean water = (contacts & IN_WATER) != 0;
        boolean cushioned = (contacts & (IN_WATER | COBWEB | ON_SLIME | CLIMBABLE)) != 0;
        if (water) state.fireTicks[slot] = 0;
        if (cushioned) state.fallDistance[slot] = 0.0f;
        if ((contacts & COBWEB) != 0) {
            state.flags[slot] |= CrowdState.IN_COBWEB;
            state.flags[slot] &= ~CrowdState.SPRINTING;
            state.vy[slot] *= 0.05f;
            if (state.knockbackTicks[slot] > 0) {
                state.knockbackVelocityX[slot] *= 0.25f;
                state.knockbackVelocityZ[slot] *= 0.25f;
            }
        } else {
            state.flags[slot] &= ~CrowdState.IN_COBWEB;
        }
        if ((contacts & ALL_COBWEB) != 0) state.flags[slot] |= CrowdState.ALL_IN_COBWEB;
        else state.flags[slot] &= ~CrowdState.ALL_IN_COBWEB;
        if (state.windLaunch[slot] != 0.0 && state.landedFall[slot] > 0.0f) {
            state.landedFall[slot] = (float) Math.min(state.landedFall[slot],
                    Math.max(0.0, state.windLaunch[slot] - 1.0 - state.y[slot]));
        }

        if ((state.flags[slot] & CrowdState.GROUNDED) != 0 && state.knockbackTicks[slot] == 0)
            state.windLaunch[slot] = 0.0;
        if (state.landedFall[slot] > 0.0f) {
            double multiplier = cushioned ? 0.0 : (contacts & ON_HAY) != 0 ? 0.2 : (contacts & ON_BED) != 0 ? 0.5 : 1.0;
            boolean spike = (contacts & ON_STALAGMITE) != 0 && !cushioned;

            int damage = spike ? (int) Math.floor((state.landedFall[slot] + 2.5 + 1.0e-6 - 3.0) * 2.0)
                    : (int) Math.floor((state.landedFall[slot] + 1.0e-6 - 3.0) * multiplier);
            if (damage > 0) hurt(state, slot, spike ? DamageKind.STALAGMITE : DamageKind.FALL, damage);
            state.landedFall[slot] = 0.0f;
        }
        if ((contacts & IN_LAVA) != 0) {
            NpcDamage.ignite(state, slot, 300);
            hurt(state, slot, DamageKind.LAVA, 4.0f);
        }
        if ((contacts & (IN_FIRE | IN_SOUL_FIRE)) != 0) {
            NpcDamage.ignite(state, slot, 160);
            hurt(state, slot, DamageKind.IN_FIRE, (contacts & IN_SOUL_FIRE) != 0 ? 2.0f : 1.0f);
        }
        if ((contacts & (ON_CAMPFIRE | ON_SOUL_CAMPFIRE)) != 0)
            hurt(state, slot, DamageKind.CAMPFIRE, (contacts & ON_SOUL_CAMPFIRE) != 0 ? 2.0f : 1.0f);
        if ((contacts & WITHER_ROSE) != 0 && difficulty != 0) {
            state.witherAmplifier[slot] = 0;
            state.witherTicks[slot] = Math.max(state.witherTicks[slot], 40);
        }
        if ((contacts & CACTUS) != 0) hurt(state, slot, DamageKind.CACTUS, 1.0f);
        if ((contacts & BERRY_BUSH) != 0) hurt(state, slot, DamageKind.SWEET_BERRY_BUSH, 1.0f);
        if ((contacts & HOT_FLOOR) != 0) hurt(state, slot, DamageKind.HOT_FLOOR, 1.0f);
        if ((contacts & IN_WALL) != 0) hurt(state, slot, DamageKind.IN_WALL, 1.0f);

        if ((contacts & EYE_IN_WATER) != 0) {

            int respiration = state.respirationLevel[slot];
            if (respiration <= 0 || Math.floorMod(tick + slot, respiration + 1) == 0) state.airSupply[slot]--;
            if (state.airSupply[slot] <= -20) {
                state.airSupply[slot] = 0;
                hurt(state, slot, DamageKind.DROWN, 2.0f);
            }
        } else if (state.airSupply[slot] < NpcDamage.MAX_AIR) {
            state.airSupply[slot] = Math.min(NpcDamage.MAX_AIR, state.airSupply[slot] + 4);
        }

        if ((contacts & POWDER_SNOW) != 0 && state.freezeImmune[slot] == 0)
            state.frozenTicks[slot] = Math.min(FROZEN_TICKS, state.frozenTicks[slot] + 1);
        else state.frozenTicks[slot] = Math.max(0, state.frozenTicks[slot] - 2);
        if (state.frozenTicks[slot] >= FROZEN_TICKS && Math.floorMod(tick, 40L) == 0L)
            hurt(state, slot, DamageKind.FREEZE, 1.0f);

        if (state.fireTicks[slot] > 0) {
            if (state.fireTicks[slot] % 20 == 0 && (contacts & IN_LAVA) == 0)
                hurt(state, slot, DamageKind.ON_FIRE, 1.0f);
            if (state.fireTicks[slot] > 0) state.fireTicks[slot]--;
        }
    }

    private static void hurt(CrowdState state, int slot, DamageKind kind, float amount) {
        NpcDamage.hurt(state, slot, kind, amount, -1);
    }
}
