package dev.smp.crowdsim.combat;

import dev.smp.crowdsim.state.CrowdState;
public final class KnockbackRules {

    public static final short ACTIVE_TICKS = 100;
    public static final double MAX_HORIZONTAL = 3.0;
    public static final double MAX_VERTICAL = 1.5;

    private KnockbackRules() { }

    public static void knockback(CrowdState state, int slot, double strength, double dirX, double dirZ) {
        strength *= 1.0 - Math.max(0.0, Math.min(1.0, state.armorKnockbackResistance[slot]));
        if (!(strength > 0.0) || !Double.isFinite(strength) || !Double.isFinite(dirX) || !Double.isFinite(dirZ)) return;
        double length = Math.sqrt(dirX * dirX + dirZ * dirZ);
        if (length < 1.0e-4) {
            dirX = (state.entityId[slot] & 1) == 0 ? 1.0 : -1.0;
            dirZ = 0.0;
            length = 1.0;
        }
        boolean active = state.knockbackTicks[slot] > 0;
        double x = (active ? state.knockbackVelocityX[slot] : 0.0f) / 2.0 - dirX / length * strength;
        double z = (active ? state.knockbackVelocityZ[slot] : 0.0f) / 2.0 - dirZ / length * strength;
        if ((state.flags[slot] & CrowdState.GROUNDED) != 0)
            state.vy[slot] = (float) Math.min(0.4, state.vy[slot] / 2.0 + strength);
        launch(state, slot, x, z);
    }

    public static void hit(CrowdState state, int slot, double strength, double dirX, double dirZ) {
        rest(state, slot, strength);
        knockback(state, slot, strength, dirX, dirZ);
    }

    public static void rest(CrowdState state, int slot, double strength) {        if (strength * (1.0 - state.armorKnockbackResistance[slot]) > 0.0)
            state.knockbackVelocityX[slot] = state.knockbackVelocityZ[slot] = 0.0f;
    }

    public static void push(CrowdState state, int slot, double x, double y, double z) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                || x == 0.0 && y == 0.0 && z == 0.0) return;
        boolean active = state.knockbackTicks[slot] > 0;
        state.vy[slot] = (float) Math.max(-MAX_VERTICAL, Math.min(MAX_VERTICAL, state.vy[slot] + y));
        if (y > 0.02) state.flags[slot] &= ~CrowdState.GROUNDED;
        launch(state, slot, (active ? state.knockbackVelocityX[slot] : 0.0f) + x,
                (active ? state.knockbackVelocityZ[slot] : 0.0f) + z);
    }

    private static void launch(CrowdState state, int slot, double x, double z) {
        double length = Math.sqrt(x * x + z * z);
        if (length > MAX_HORIZONTAL) {
            x *= MAX_HORIZONTAL / length;
            z *= MAX_HORIZONTAL / length;
        }
        state.knockbackVelocityX[slot] = (float) x;
        state.knockbackVelocityZ[slot] = (float) z;
        state.knockbackTicks[slot] = ACTIVE_TICKS;
        state.vx[slot] = state.vz[slot] = 0.0f;
    }
}
