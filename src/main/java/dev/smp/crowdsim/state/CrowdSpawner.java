package dev.smp.crowdsim.state;

import dev.smp.crowdsim.world.CollisionWorldCache;
import dev.smp.crowdsim.combat.CombatRules;
import dev.smp.crowdsim.combat.NpcDamage;
import java.util.Arrays;

public final class CrowdSpawner {
    private static final double DEFAULT_WANDER_RADIUS = 8.0;
    private static final double GOLDEN_ANGLE = 2.399963229728653;
    private int activeCount;

    private int firstFree;

    public int firstFree() { return firstFree; }    private int nextTeam;

    public int spawn(CrowdState state, int requestedCount, int worldIndex, int entityIdBase,
                     double centerX, double centerY, double centerZ, boolean pvp) {        return spawn(state, requestedCount, worldIndex, entityIdBase, centerX, centerY, centerZ,
                pvp, 24.0, null);
    }

    public int spawn(CrowdState state, int requestedCount, int worldIndex, int entityIdBase,
                     double centerX, double centerY, double centerZ, boolean pvp, double spawnRadius, CollisionWorldCache collision) {        return spawn(state, requestedCount, worldIndex, entityIdBase, centerX, centerY, centerZ,
                pvp, spawnRadius, collision, 0);
    }

    public interface Placer { double[] place(double x, double z); }
    public Placer ground;
    public int spawn(CrowdState state, int requestedCount, int worldIndex, int entityIdBase,
                     double centerX, double centerY, double centerZ, boolean pvp, double spawnRadius, CollisionWorldCache collision, int teamMode) {        if (requestedCount < 0 || worldIndex < 0 || !Double.isFinite(centerX)
                || !Double.isFinite(centerY) || !Double.isFinite(centerZ)
                || !Double.isFinite(spawnRadius) || spawnRadius < 0.0 || spawnRadius > 128.0
                || teamMode < 0 || teamMode > 3) {
            throw new IllegalArgumentException("invalid crowd spawn request");
        }
        int added = 0;
        for (int slot = firstFree; slot < state.capacity && added < requestedCount; slot++) {
            if ((state.flags[slot] & CrowdState.ACTIVE) != 0) continue;
            double radial = requestedCount <= 1 ? 0.0
                    : spawnRadius * Math.sqrt(added / (double) (requestedCount - 1));
            double angle = added * GOLDEN_ANGLE;
            double x = centerX + Math.cos(angle) * radial;
            double z = centerZ + Math.sin(angle) * radial;
            double y;
            double[] place = ground == null ? null : ground.place(x, z);
            if (place != null) {
                x = place[0];
                y = place[1];
                z = place[2];
            } else {
                int surface = collision == null ? Integer.MIN_VALUE
                        : collision.surfaceHeightAt((int) Math.floor(x), (int) Math.floor(z));
                y = surface == Integer.MIN_VALUE ? centerY : surface + 1.0;
            }
            state.flags[slot] = CrowdState.ACTIVE | (pvp ? CrowdState.PVP : CrowdState.WANDER);
            state.entityId[slot] = entityIdBase + slot;
            state.worldIndex[slot] = worldIndex;
            state.x[slot] = state.spawnX[slot] = x;
            state.y[slot] = state.spawnY[slot] = y;
            state.z[slot] = state.spawnZ[slot] = z;
            state.vx[slot] = state.vy[slot] = state.vz[slot] = 0.0f;
            state.knockbackVelocityX[slot] = state.knockbackVelocityZ[slot] = 0.0f;
            state.knockbackTicks[slot] = 0;
            NpcDamage.reset(state, slot);
            state.shieldObservedTicks[slot] = 0;
            state.totemRestockTimer[slot] = 0;
            state.totemCharges[slot] = 0;
            state.totemReserve[slot] = 0;
            state.armorKnockbackResistance[slot] = 0.0f;
            state.targetX[slot] = state.x[slot];
            state.targetY[slot] = y;
            state.targetZ[slot] = state.z[slot];
            state.wanderOriginX[slot] = x;
            state.wanderOriginZ[slot] = z;
            state.wanderRadius[slot] = DEFAULT_WANDER_RADIUS;
            state.randomState[slot] = mix(entityIdBase + slot ^ (int) Math.floor(centerX * 31.0)
                    ^ (int) Math.floor(centerZ * 17.0));
            if (state.randomState[slot] == 0) state.randomState[slot] = slot + 1;
            long genomeSeed = ((long) state.randomState[slot] << 32) ^ (entityIdBase + slot);
            state.personalityGenome[slot] = GenomeTraits.personalityGenome(genomeSeed);
            state.combatSkillGenome[slot] = GenomeTraits.combatSkillGenome(genomeSeed);
            Persona.apply(state, slot, Persona.pick(genomeSeed));
            state.health[slot] = 20;
            state.attackDamage[slot] = 2.0f;
            state.loadoutId[slot] = -1;
            state.hotbarSlot[slot] = 0;
            state.itemUseState[slot] = 0;
            state.itemUseTicks[slot] = 0;
            state.dirtyEquipmentMask[slot] = 0;
            if (pvp) {
                switch (teamMode) {
                    case 0 -> CombatRules.assignTeam(state, slot, nextTeam++);
                    case 1 -> { state.team[slot] = CombatRules.TEAM_A; state.flags[slot] |= CrowdState.PVP; }
                    case 2 -> { state.team[slot] = CombatRules.TEAM_B; state.flags[slot] |= CrowdState.PVP; }
                    case 3 -> { state.team[slot] = ownTeam(slot); state.flags[slot] |= CrowdState.PVP; }
                    default -> throw new AssertionError(teamMode);
                }
            }
            added++;
            activeCount = Math.max(activeCount, slot + 1);
        }
        while (firstFree < state.capacity && (state.flags[firstFree] & CrowdState.ACTIVE) != 0) firstFree++;
        return added;
    }

    public static final short NEUTRAL_TEAM = 32_000;
    private static short ownTeam(int slot) { return (short) (2 + slot % (NEUTRAL_TEAM - 2)); }

    public static void makeNeutral(CrowdState state, int slot) {        state.flags[slot] |= CrowdState.PVP | CrowdState.WANDER | CrowdState.NEUTRAL;
        state.team[slot] = NEUTRAL_TEAM;
    }

    public static final int WANDER_MODE = 0, PVP_MODE = 1, NEUTRAL_MODE = 2;
    public static void setMode(CrowdState state, int slot, int mode, int teamMode) {        state.flags[slot] &= ~(CrowdState.PVP | CrowdState.WANDER | CrowdState.NEUTRAL | CrowdState.ATTACK_INTENT);
        state.focusSlot[slot] = state.focusPlayerId[slot] = -1;
        state.combatTargetSlot[slot] = state.combatTargetPlayerId[slot] = -1;
        state.calmTicks[slot] = 0;
        state.itemUseState[slot] = 0;
        if (mode == NEUTRAL_MODE) {
            makeNeutral(state, slot);
        } else if (mode == PVP_MODE) {
            state.flags[slot] |= CrowdState.PVP;
            state.team[slot] = teamMode == 1 ? CombatRules.TEAM_A : teamMode == 2 ? CombatRules.TEAM_B
                    : teamMode == 3 ? ownTeam(slot) : (short) (slot & 1);
        } else {
            state.flags[slot] |= CrowdState.WANDER;
        }
    }

    private static int mix(int value) {
        value ^= value >>> 16;
        value *= 0x7feb352d;
        value ^= value >>> 15;
        value *= 0x846ca68b;
        return value ^ (value >>> 16);
    }

    public int activeCount() { return activeCount; }

    public void clear(CrowdState current, CrowdState next) {
        Arrays.fill(current.flags, 0);
        Arrays.fill(next.flags, 0);
        Arrays.fill(current.loadoutId, (short) -1);
        Arrays.fill(next.loadoutId, (short) -1);
        Arrays.fill(current.dirtyEquipmentMask, 0);
        Arrays.fill(next.dirtyEquipmentMask, 0);
        activeCount = 0;
        firstFree = 0;
        nextTeam = 0;
    }
}
