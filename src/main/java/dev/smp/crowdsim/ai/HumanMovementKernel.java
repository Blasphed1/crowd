package dev.smp.crowdsim.ai;

import dev.smp.crowdsim.combat.CartDoctrine;
import dev.smp.crowdsim.world.CollisionKind;
import dev.smp.crowdsim.world.CollisionWorldCache;
import dev.smp.crowdsim.combat.CombatGenomeRules;
import dev.smp.crowdsim.combat.CombatHitRules;
import dev.smp.crowdsim.combat.CombatRules;
import dev.smp.crowdsim.combat.CreeperTech;
import dev.smp.crowdsim.state.CrowdState;
import dev.smp.crowdsim.combat.DamageKind;
import dev.smp.crowdsim.world.DigPlan;
import dev.smp.crowdsim.world.Footing;
import dev.smp.crowdsim.world.LocalPathfinder;
import dev.smp.crowdsim.state.GenomeTraits;
import dev.smp.crowdsim.state.Habits;
import dev.smp.crowdsim.kit.ItemKinds;
import dev.smp.crowdsim.kit.LoadoutRegistry;
import dev.smp.crowdsim.combat.NpcDamage;
import dev.smp.crowdsim.state.NpcRoleRules;
import dev.smp.crowdsim.state.Profiles;
import dev.smp.crowdsim.state.RuntimeCapacity;
import dev.smp.crowdsim.state.SkillTier;
import dev.smp.crowdsim.world.TerrainCollision;
public final class HumanMovementKernel {
    private static final int MIN_SPATIAL_BUCKETS = 8_192;
    private static final float CELL_SIZE = 2.0f;
    private static final float MIN_SEPARATION = 0.9f;
    private static final float MAX_FRAME_SECONDS = 0.1f;
    private static final double MAX_ATTACK_HEIGHT = 2.5;
    private static final int MEAL_PAUSE_TICKS = 100;
    private static final int PEARL_FLOOR_SEARCH = 3;
    private static final double STARE_REACH = 48.0;
    private static final double SPEAR_REACH = 3.0, SPEAR_CROWDED = 2.5;
    private static final double CRYSTAL_FROM = 2.0, CRYSTAL_TO = 4.5;
    private static final int CRYSTAL_PAUSE_TICKS = 40;
    private static final double WIND_FROM = 3.5, WIND_TO = 9.0;
    private static final float WIND_LAUNCH = 0.95f, SMASH_FROM = 1.5f;
    private static final int WIND_RISE_TICKS = 5, WIND_LONGEST = 60, WIND_PAUSE_TICKS = 80;
    private static final double ROCKET_FROM = 5.0, ROCKET_TO = 64.0, ROCKET_HEIGHT = 16.0;
    private static final int ROCKET_CLIMB_TICKS = 22, ROCKET_LONGEST = 140, ROCKET_PAUSE_TICKS = 3;
    private static final int BUFF_THROW_TICKS = 6, BUFF_PAUSE_TICKS = 14;
    private static final double BUFF_WITHIN = 40.0;
    private static final double GUARD_LEASH = 18.0, GUARD_AT = 0.9;
    private static final int SPOKE_RANK = Profiles.Rank.SPOKE.ordinal() + 1;

    private static final double WATCH_NEAR = 18.0, WATCH_FAR = 26.0;
    private static final int SHAKEN_TICKS = 60;
    private static final double FLANKING_FROM = 3.8;
    private static final double FLANKING_RADIUS = 5.0;
    private static final double FLANKING_STEP = Math.toRadians(35.0);
    private static final double ITEM_USE_SPEED = 0.86;
    private static final double COVER_IF_BEYOND = 4.0;
    private static final int AXE_LOCKOUT_TICKS = 2;
    private static final double GUARD_BEYOND = 3.0;
    private static final double SNEAK_WITHIN = 6.0;
    private static final double SNEAK_SPEED = 1.3;
    private static final double HOP_REACH = 3.0;
    private static final double STARE_RANGE = 10.0;
    private static final double REGROUP_BEYOND = 6.0;
    private static final double REGROUP_HEARD = 24.0;
    private static final double FLANK_FROM = 10.0;
    private static final double DANGER_RADIUS = 8.0;

    private static final int CRIT_JUMP_LEAD = 8;
    private static final int CRIT_JUMP_SKILL = 96;
    private static final float WATCHED_DEGREES = 35.0f;

    private static final double SURROUND_FROM = 10.0;

    private static final int SPREAD_MIN_ALLIES = 3;
    private static final double GOLDEN_ANGLE = 2.399963229728653;
    private static final double MAX_LEAD_TICKS = 16.0;

    private static final float SWING_READY = 0.85f;
    private static final int SPACE_COOLDOWN = 4;
    private static final double SPACE_OUT = 3.6;
    private static final int STREAK_TICKS = 30;

    private static final double JUMP_RESET = 0.55;
    private static final double PEARL_FROM = 14.0, PEARL_TO = 48.0;

    private static final double PEARL_SHORT = 2.0;
    private static final double PEARL_SPEED = 1.5;
    private static final int PEARL_PAUSE_TICKS = 100;
    private static final float PEARL_DAMAGE = 5.0f;
    private static final float PEARL_MIN_HEALTH = 8.0f;

    private static final int PEARL_STAGGER = 20;
    private static final double CART_TO = 4.2;

    private static final double CART_CLEAR = 6.0;
    public static final int CART_TICKS = 24;    private static final int CART_PAUSE_TICKS = 100;
    private static final int CART_BOW_DRAW_AGE = 4;
    private static final int CART_PLACE_DONE_AGE = 13;
    private static final double HT_CART_TO = 5.4;
    private static final int HT_CART_TICKS = 10, HT_CART_PAUSE_TICKS = 30, HT_CART_PLACE_DONE_AGE = 2, HT_CART_GAP_TICKS = 42;
    private static final double SWAP_MACE_AT = 6.2;

    private static final int SKIP_BACK_COOLDOWN = 5;
    private static final double WALK_SPEED = 4.317;
    private static final double SPRINT_SPEED = 5.612;
    private static final double HOP_FROM = 5.0, HOP_SPEED = SPRINT_SPEED;
    private static final double WEAVE_FROM = 6.0, WEAVE_SPEED = 2.8;
    private static final double SHOOT_FROM = 8.0, SHOOT_TO = 30.0, SHOOT_CANCEL = 4.0;
    private static final int CROSSBOW_LOAD_TICKS = 25, CROSSBOW_AIM_TICKS = 4;
    private static final int BOW_TICKS = 20, BOW_PAUSE_TICKS = 60, SHOT_GAP_TICKS = 5;
    private static final double ARROW_SPEED = 2.8, CROSSBOW_ARROW_SPEED = 3.15;
    private static final int CART_GAP_TICKS = 100;
    private static final float CART_MIN_HEALTH = 12.0f;

    private static final float POT_HEAL = 8.0f;
    private static final float POT_BELOW = 12.0f;

    public static final int POT_THROW_TICKS = 8;    private static final int POT_PAUSE_TICKS = 10;
    public static final double DEFAULT_FULL_RATE_RADIUS = 48.0;
    private double aggression = 1.0;
    private double movementSpeed = 1.0;
    private double headTracking = 1.0;

    private final int[] bucketHead;
    private final int[] bucketX;
    private final int[] bucketZ;
    private final int[] bucketEpoch;
    private final int[] nextActor;
    private final Perception perception;
    private final int[] actorCellX;
    private final int[] actorCellZ;
    private final int spatialMask;
    private int foundTargetSlot;
    private int currentBucketEpoch;
    private int foundTargetPlayerId;
    private double foundTargetX;
    private double foundTargetY;
    private double foundTargetZ;

    private boolean noSlowdown;
    private boolean sharpFighting;
    private int pots;
    private int pearls;
    private int carts;
    private int creepers = 6;
    private boolean regearOn;
    private boolean chaseSpread = true;
    private int regearWorld;
    private double regearX, regearY, regearZ;
    private static final float REGEAR_BELOW = 12.0f;
    private static final int REGEAR_TICKS = 60;
    private static final double REGEAR_NEAR = 3.0;

    public void setRegear(int worldIndex, double x, double y, double z) {        regearOn = true;
        regearWorld = worldIndex;
        regearX = x; regearY = y; regearZ = z;
    }

    public void clearRegear() { regearOn = false; }
    public void setChaseSpread(boolean on) { chaseSpread = on; }
    private boolean digging = true;
    private int digTicks = 6;

    public void setDigging(boolean on, int ticks) { digging = on; digTicks = Math.max(1, Math.min(60, ticks)); }    private static final int DIG_AFTER = 5;

    private boolean dig(CrowdState in, CrowdState out, int actor, CollisionWorldCache collision, boolean stopped, double apart) {
        if (!digging || collision == null || !stopped || apart < 1.5 || out.knockbackTicks[actor] != 0
                || in.pearlTimer[actor] > 0 || in.cartTimer[actor] > 0) {
            out.digStuck[actor] = (byte) Math.min(0, in.digStuck[actor]);
            if (in.digStuck[actor] < 0) out.digStuck[actor] = (byte) (in.digStuck[actor] + 1);
            out.digTimer[actor] = 0;
            return false;
        }
        int stuck = Math.min(100, in.digStuck[actor] + 1);
        out.digStuck[actor] = (byte) stuck;
        if (stuck < DIG_AFTER) return false;
        int[] cell = DigPlan.next((x, y, z) -> collision.isSolid(x, y, z), floorBlock(in.x[actor]), floorBlock(in.y[actor]),
                floorBlock(in.z[actor]), foundTargetX - in.x[actor], foundTargetY - in.y[actor], foundTargetZ - in.z[actor]);
        if (cell == null) {
            out.digTimer[actor] = 0;
            return false;
        }
        out.digX[actor] = cell[0];
        out.digY[actor] = cell[1];
        out.digZ[actor] = cell[2];
        out.digTimer[actor] = 1;
        // Aim smoothly toward the block currently being mined.
        double aimX = cell[0] + 0.5 - in.x[actor];
        double aimY = cell[1] + 0.5 - (in.y[actor] + 1.62);
        double aimZ = cell[2] + 0.5 - in.z[actor];
        double flat = Math.hypot(aimX, aimZ);
        if (flat > 1.0e-5) {
            out.desiredYaw[actor] = (float) Math.toDegrees(Math.atan2(-aimX, aimZ));
            out.desiredPitch[actor] = (float) -Math.toDegrees(Math.atan2(aimY, flat));
        }
        if (out.itemUseState[actor] == 0 && (stuck & 3) == 0) {
            out.flags[actor] |= CrowdState.ANIMATE_INTENT;
        }
        return true;
    }
    private int arrows;
    private boolean climbWalls;
    private NullOrder nullOrder = NullOrder.free();

    private long nullOrderTick = Long.MIN_VALUE;
    private static final float KNEEL_BOW = 35.0f;
    private boolean standUp;
    private SpokeOrder spoke = SpokeOrder.free();

    public void setSpoke(SpokeOrder order) {        spoke = order;
        perception.setSpokeTarget(order.kind() == SpokeOrder.Kind.HUNT || order.kind() == SpokeOrder.Kind.DUEL
                ? order.player() : -1);
    }

    private boolean underOrders(int rank) {
        if (rank <= 0) return false;
        if (rank == SPOKE_RANK) {
            if (spoke.kind() == SpokeOrder.Kind.WATCH) return true;
            if (spoke.kind() != SpokeOrder.Kind.FREE) return false;
            if (nullOrder.kind() == NullOrder.Kind.RING) return false;
        }
        return nullOrder.atAttention();
    }

    public void setNullOrder(NullOrder order) {
        standUp |= nullOrder.kind() == NullOrder.Kind.KNEEL && order.kind() != NullOrder.Kind.KNEEL;
        nullOrder = order;
        nullOrderTick = Long.MIN_VALUE;
        perception.setDesignated(order.kind() == NullOrder.Kind.ATTACK ? order.player() : -1);
    }

    public void setClimbWalls(boolean climb) { climbWalls = climb; }
    private static int allowance(CrowdState state, int actor, int setting, byte[] carried) {
        return state.loadoutId[actor] < 0 ? setting : Math.min(setting, carried[actor]);
    }

    public void setArrows(int arrows) { this.arrows = Math.max(0, Math.min(Byte.MAX_VALUE, arrows)); }
    private final java.util.Map<Integer, Long> lastCart = new java.util.HashMap<>();

    private final java.util.Map<Integer, Long> lastShot = new java.util.HashMap<>();

    public void setCreepers(int creepers) { this.creepers = Math.max(0, Math.min(Byte.MAX_VALUE, creepers)); }    private static final int CREEPER_GAP_TICKS = 80, CREEPER_PAUSE_TICKS = 40;
    private final java.util.Map<Integer, Long> lastCreeper = new java.util.HashMap<>();
    private static final int MAX_CART_THREATS = 256;
    private final int[] cartThreatWorld = new int[MAX_CART_THREATS];
    private final int[] cartThreatIds = new int[MAX_CART_THREATS];
    private final double[] cartThreatX = new double[MAX_CART_THREATS];
    private final double[] cartThreatY = new double[MAX_CART_THREATS];
    private final double[] cartThreatZ = new double[MAX_CART_THREATS];
    private final boolean[] cartThreatMustBlock = new boolean[MAX_CART_THREATS];
    private int cartThreatCount;

    public void clearCartThreats() { cartThreatCount = 0; }

    public void addCartThreat(int worldIndex, int entityId, double x, double y, double z) {
        addCartThreat(worldIndex, entityId, x, y, z, false);
    }

    public void addCartThreat(int worldIndex, int entityId, double x, double y, double z, boolean imminentBlast) {
        if (cartThreatCount >= MAX_CART_THREATS) return;
        int idx = cartThreatCount++;
        cartThreatWorld[idx] = worldIndex;
        cartThreatIds[idx] = entityId;
        cartThreatX[idx] = x;
        cartThreatY[idx] = y;
        cartThreatZ[idx] = z;
        cartThreatMustBlock[idx] = imminentBlast;
    }

    public void setCarts(int carts) { this.carts = Math.max(0, Math.min(Byte.MAX_VALUE, carts)); }
    public void setPearls(int pearls) { this.pearls = Math.max(0, Math.min(Byte.MAX_VALUE, pearls)); }
    public void setNoSlowdown(boolean noSlowdown) { this.noSlowdown = noSlowdown; }
    public void setSharpFighting(boolean sharp) { sharpFighting = sharp; }
    public void setPots(int pots) { this.pots = Math.max(0, Math.min(Byte.MAX_VALUE, pots)); }
    public HumanMovementKernel(int capacity) {
        if (capacity <= 0 || capacity > RuntimeCapacity.MAXIMUM) {
            throw new IllegalArgumentException("capacity must be between 1 and " + RuntimeCapacity.MAXIMUM);
        }
        int bucketCount = spatialBucketCount(capacity);
        spatialMask = bucketCount - 1;
        bucketHead = new int[bucketCount];
        bucketX = new int[bucketCount];
        bucketZ = new int[bucketCount];
        bucketEpoch = new int[bucketCount];
        nextActor = new int[capacity];
        perception = new Perception(capacity);
        actorCellX = new int[capacity];
        actorCellZ = new int[capacity];
    }

    public void setMovementSpeed(double value) { movementSpeed = clampSetting(value, 0.25, 3.0, "movement speed"); }
    public void setAggression(double value) { aggression = clampSetting(value, 0.25, 3.0, "aggression"); }
    public void setHeadTracking(double value) { headTracking = clampSetting(value, 0.25, 3.0, "head tracking"); }
    public double movementSpeed() { return movementSpeed; }
    public double aggression() { return aggression; }
    public double headTracking() { return headTracking; }
    public int spatialBucketCapacity() { return bucketHead.length; }

    private static int spatialBucketCount(int capacity) {
        int required = Math.max(MIN_SPATIAL_BUCKETS, capacity * 2);
        return Integer.highestOneBit(required - 1) << 1;
    }

    private static double clampSetting(double value, double minimum, double maximum, String name) {
        if (!Double.isFinite(value) || value < minimum || value > maximum)
            throw new IllegalArgumentException(name + " must be " + minimum + ".." + maximum);
        return value;
    }

    public void step(CrowdState currentState, CrowdState nextState, int activeCount, float dt, long tick) {
        step(currentState, nextState, activeCount, dt, tick, null);
    }

    public void step(CrowdState currentState, CrowdState nextState, int activeCount, float dt, long tick,
                     CollisionWorldCache[] collisionWorlds) {
        step(currentState, nextState, activeCount, dt, tick, collisionWorlds, null, 0);
    }

    public void step(CrowdState currentState, CrowdState nextState, int activeCount, float dt, long tick,
                     CollisionWorldCache[] collisionWorlds, PlayerSnapshot players, int playerCount) {        step(currentState, nextState, activeCount, dt, tick, collisionWorlds, players, playerCount,
                false, DEFAULT_FULL_RATE_RADIUS);
    }

    public void step(CrowdState currentState, CrowdState nextState, int activeCount, float dt, long tick,
                     CollisionWorldCache[] collisionWorlds, PlayerSnapshot players, int playerCount,                     double fullRateRadius) {
        step(currentState, nextState, activeCount, dt, tick, collisionWorlds, players, playerCount,
                true, fullRateRadius);
    }

    private static final int THIN_ABOVE = 5_000;

    public static boolean thinsDistant(int activeCount) { return activeCount > THIN_ABOVE; }
    private void step(CrowdState currentState, CrowdState nextState, int activeCount, float dt, long tick,
                      CollisionWorldCache[] collisionWorlds, PlayerSnapshot players, int playerCount, boolean lodEnabled, double fullRateRadius) {        if (activeCount < 0 || activeCount > currentState.capacity || activeCount > nextActor.length
                || currentState.capacity != nextState.capacity || !Double.isFinite(fullRateRadius)
                || fullRateRadius < 0.0 || fullRateRadius > 512.0) {
            throw new IllegalArgumentException("invalid actor count or state capacity");
        }
        float frameSeconds = Float.isFinite(dt) ? Math.max(0.0f, Math.min(MAX_FRAME_SECONDS, dt)) : 0.0f;
        if (standUp) {
            for (int actor = 0; actor < activeCount; actor++)
                if (currentState.rank[actor] > 0) currentState.flags[actor] &= ~CrowdState.CROUCHING;
            standUp = false;
        }
        buildSpatialHash(currentState, activeCount);
        perception.prepare(currentState, activeCount, players, playerCount);
        nextState.copyFrom(currentState, activeCount);
        boolean hasNpcAttack = false;

        for (int actor = 0; actor < activeCount; actor++) {
            if ((currentState.flags[actor] & CrowdState.ACTIVE) == 0) {
                continue;
            }
            nextState.flags[actor] &= ~(CrowdState.ATTACK_INTENT | CrowdState.ANIMATE_INTENT);
            NpcDamage.tickEffects(nextState, actor);
            if (lodEnabled && !shouldRunFullRate(currentState, actor, players, playerCount, fullRateRadius)
                    && Math.floorMod(tick + actor, 5L) != 0L) {
                continue;
            }
            updateActor(currentState, nextState, actor, activeCount, frameSeconds, tick, collisionWorlds,
                    players, playerCount);
            hasNpcAttack |= (nextState.flags[actor] & CrowdState.ATTACK_INTENT) != 0;
        }
        if (hasNpcAttack) resolveNpcAttacks(currentState, nextState, activeCount, collisionWorlds);
    }

    private boolean shouldRunFullRate(CrowdState state, int actor, PlayerSnapshot players, int playerCount,
                                      double fullRateRadius) {
        int flags = state.flags[actor];

        if (underOrders(state.rank[actor]) || (flags & CrowdState.GROUNDED) == 0
                || (flags & (CrowdState.DEAD | CrowdState.HURT | CrowdState.ATTACK_INTENT)) != 0
                || state.knockbackTicks[actor] > 0 || state.fallDistance[actor] > 0.5f
                || state.combatTargetSlot[actor] >= 0
                || state.combatTargetPlayerId[actor] >= 0
                || state.focusSlot[actor] >= 0
                || state.focusPlayerId[actor] >= 0
                || state.itemUseState[actor] == 1) return true;
        double radiusSquared = fullRateRadius * fullRateRadius;
        if (players != null) {
            int limit = Math.min(playerCount, players.count);
            for (int player = 0; player < limit; player++) {
                if (players.worldIndex[player] != state.worldIndex[actor]) continue;
                double dx = players.x[player] - state.x[actor];
                double dz = players.z[player] - state.z[actor];
                if (dx * dx + dz * dz <= radiusSquared) return true;
            }
        }
        if ((flags & CrowdState.PVP) == 0) return false;
        int centerX = actorCellX[actor], centerZ = actorCellZ[actor];
        double combatRadiusSquared = 12.25 * aggression * aggression;
        for (int cellX = centerX - 2; cellX <= centerX + 2; cellX++) {
            for (int cellZ = centerZ - 2; cellZ <= centerZ + 2; cellZ++) {
                int bucket = locateBucket(cellX, cellZ);
                if (bucketEpoch[bucket] != currentBucketEpoch || bucketX[bucket] != cellX || bucketZ[bucket] != cellZ) continue;
                for (int other = bucketHead[bucket]; other != -1; other = nextActor[other]) {
                    if (!CombatRules.canAttack(state, actor, other)
                            || state.worldIndex[actor] != state.worldIndex[other]) continue;
                    double dx = state.x[other] - state.x[actor];
                    double dz = state.z[other] - state.z[actor];
                    if (dx * dx + dz * dz <= combatRadiusSquared) return true;
                }
            }
        }
        return false;
    }

    private void buildSpatialHash(CrowdState state, int activeCount) {
        if (++currentBucketEpoch == 0) {
            java.util.Arrays.fill(bucketEpoch, 0);
            currentBucketEpoch = 1;
        }
        for (int actor = 0; actor < activeCount; actor++) {
            if ((state.flags[actor] & CrowdState.ACTIVE) == 0 || (state.flags[actor] & CrowdState.DEAD) != 0) {
                nextActor[actor] = -1;
                continue;
            }
            int cellX = floorCell(state.x[actor]);
            int cellZ = floorCell(state.z[actor]);
            actorCellX[actor] = cellX;
            actorCellZ[actor] = cellZ;
            int slot = locateBucket(cellX, cellZ);
            if (bucketEpoch[slot] != currentBucketEpoch) {
                bucketEpoch[slot] = currentBucketEpoch;
                bucketHead[slot] = -1;
                bucketX[slot] = cellX;
                bucketZ[slot] = cellZ;
            }
            nextActor[actor] = bucketHead[slot];
            bucketHead[slot] = actor;
        }
    }

    private int locateBucket(int cellX, int cellZ) {
        int slot = mix(cellX, cellZ) & spatialMask;
        while (bucketEpoch[slot] == currentBucketEpoch
                && (bucketX[slot] != cellX || bucketZ[slot] != cellZ)) {
            slot = (slot + 1) & spatialMask;
        }
        return slot;
    }

    private void updateActor(CrowdState in, CrowdState out, int actor, int activeCount, float dt, long tick,
                             CollisionWorldCache[] collisionWorlds, PlayerSnapshot players, int playerCount) {
        double normal = movementSpeed;
        double effectMult = 1.0;
        if (in.speedTicks[actor] > 0) effectMult *= 1.0 + 0.2 * (in.speedAmplifier[actor] + 1);
        if (in.slownessTicks[actor] > 0) effectMult *= Math.max(0.0, 1.0 - 0.15 * (in.slownessAmplifier[actor] + 1));
        movementSpeed = normal * effectMult;
        try {
            updateActorBody(in, out, actor, activeCount, dt, tick, collisionWorlds, players, playerCount);
        } finally {
            movementSpeed = normal;
        }
    }

    private void updateActorBody(CrowdState in, CrowdState out, int actor, int activeCount, float dt, long tick,
                             CollisionWorldCache[] collisionWorlds, PlayerSnapshot players, int playerCount) {        long personality = in.personalityGenome[actor];
        long skill = in.combatSkillGenome[actor];
        if ((in.flags[actor] & CrowdState.DEAD) != 0) {
            out.flags[actor] &= ~(CrowdState.ATTACK_INTENT | CrowdState.GLIDING);
            out.combatTargetSlot[actor] = -1;
            out.combatTargetPlayerId[actor] = -1;
            out.deathTicks[actor] = Math.max(0, in.deathTicks[actor] - 1);
            if (in.knockbackTicks[actor] > 0 && out.deathTicks[actor] > 0) {
                fly(collisionFor(in, actor, collisionWorlds), in, out, actor, 0.0, 0.0, 1.0);
            }
            if (out.deathTicks[actor] == 0) {
                if (in.respawnDelayTicks >= 0) {
                    out.flags[actor] &= ~CrowdState.DEAD;

                    out.x[actor] = out.targetX[actor] = in.spawnX[actor];
                    out.y[actor] = out.targetY[actor] = in.spawnY[actor];
                    out.z[actor] = out.targetZ[actor] = in.spawnZ[actor];
                    out.hotbarSlot[actor] = 0;
                    out.itemUseState[actor] = 0;
                    out.itemUseTicks[actor] = 0;
                    out.health[actor] = NpcDamage.MAX_HEALTH;
                    out.mealCooldown[actor] = 0;
                    out.vx[actor] = out.vy[actor] = out.vz[actor] = 0.0f;
                    NpcDamage.reset(out, actor);
                    out.damageEvents[actor] = NpcDamage.EVENT_RESPAWN;
                    out.pose[actor] = 0;
                } else {
                    out.flags[actor] &= ~(CrowdState.DEAD | CrowdState.ACTIVE);
                }
            }
            return;
        }
        out.dirtyEquipmentMask[actor] = 0;
        CombatGenomeRules.advanceTotemRestock(out, actor);
        out.scripted[actor] = in.scripted[actor];
        if (in.scripted[actor] != 0) {

            out.flags[actor] &= ~(CrowdState.ATTACK_INTENT | CrowdState.ANIMATE_INTENT | CrowdState.JUMP_REQUESTED);
            out.x[actor] = in.x[actor];
            out.y[actor] = in.y[actor];
            out.z[actor] = in.z[actor];
            out.vx[actor] = out.vy[actor] = out.vz[actor] = 0.0f;
            out.focusSlot[actor] = out.focusPlayerId[actor] = -1;
            out.combatTargetSlot[actor] = out.combatTargetPlayerId[actor] = -1;
            out.knockbackTicks[actor] = 0;
            out.knockbackVelocityX[actor] = out.knockbackVelocityZ[actor] = 0.0f;
            dropAttacks(out, actor);
            return;
        }

        boolean throwingBuff = false;
        if ((in.flags[actor] & CrowdState.PVP) != 0) {
            int timer = in.buffTimer[actor];
            if (timer > 0) {
                throwingBuff = true;
                if (timer == 1) {
                    if (in.pitch[actor] >= 55.0f) {
                        out.buffTimer[actor] = -BUFF_PAUSE_TICKS;
                        out.buffsUsed[actor]++;
                        out.damageEvents[actor] |= NpcDamage.EVENT_BUFF_DRAW;
                    } else {
                        out.buffTimer[actor] = 1;
                    }
                } else {
                    out.buffTimer[actor] = timer - 1;
                }
            } else if (timer < 0) {
                out.buffTimer[actor] = timer + 1;
            }
        }
        if (underOrders(in.rank[actor])) {
            attend(in, out, actor, dt, collisionFor(in, actor, collisionWorlds), players, playerCount, tick);
            return;
        }
        out.flags[actor] &= ~(CrowdState.ATTACK_INTENT | CrowdState.GLIDING);
        out.attackCooldown[actor] = Math.max(0, in.attackCooldown[actor] - 1);
        out.mealCooldown[actor] = Math.max(0, in.mealCooldown[actor] - 1);
        out.combatTargetSlot[actor] = -1;
        out.combatTargetPlayerId[actor] = -1;

        out.shakenTicks[actor] = Math.max(0, in.shakenTicks[actor] - 1);
        int followed = in.commandedBy[actor] - 1;
        if (followed >= 0 && followed < activeCount && (in.flags[followed] & CrowdState.DEAD) != 0) {
            out.shakenTicks[actor] = SHAKEN_TICKS;
            out.commandedBy[actor] = 0;
        }
        boolean pvpActor = (in.flags[actor] & CrowdState.PVP) != 0;

        double kept = 1.0;
        if (in.streakTicks[actor] > 0) out.streakTicks[actor] = (byte) (in.streakTicks[actor] - 1);
        if (sharpFighting && pvpActor && in.hurtTicks[actor] >= 9 && in.streakTicks[actor] <= STREAK_TICKS - 3) {
            int streak = in.streakTicks[actor] > 0 ? Math.min(100, in.hitStreak[actor] + 1) : 1;
            out.hitStreak[actor] = (byte) streak;
            out.streakTicks[actor] = STREAK_TICKS;
            if (streak >= 2) kept = JUMP_RESET;
        }
        boolean neutral = (in.flags[actor] & CrowdState.NEUTRAL) != 0;

        boolean wanderActor = (in.flags[actor] & CrowdState.WANDER) != 0
                && !(neutral && (in.focusSlot[actor] >= 0 || in.focusPlayerId[actor] >= 0));
        if (wanderActor) {
            if (neutral || !fleeOrWatch(in, out, actor, tick)) {
                updateWander(in, out, actor, tick, activeCount, players, playerCount);
            }
        }
        boolean hasCombatTarget = false;
        boolean hunting = false;
        boolean noticing = false;
        foundTargetSlot = foundTargetPlayerId = -1;
        if (pvpActor) {
            perception.update(in, out, actor, activeCount, collisionFor(in, actor, collisionWorlds), players,
                    playerCount, perception.leader(in, actor), aggression);
            int focus = out.focusSlot[actor];
            int focusPlayer = out.focusPlayerId[actor];
            if (focus >= 0 || focusPlayer >= 0) {
                noticing = out.noticeTicks[actor] > 0;
                hunting = !noticing && out.unseenTicks[actor] > 0;
                hasCombatTarget = !noticing && !hunting;
                if (hasCombatTarget) {
                    foundTargetSlot = focus;
                    foundTargetPlayerId = focusPlayer;
                }
                int index = focusPlayer < 0 ? -1
                        : Perception.playerIndex(players, playerCount, focusPlayer, in.worldIndex[actor], in.rank[actor]);
                boolean inSight = out.unseenTicks[actor] == 0;
                foundTargetX = !inSight ? out.seenX[actor] : focus >= 0 ? in.x[focus] : players.x[index];
                foundTargetY = !inSight ? out.seenY[actor] : focus >= 0 ? in.y[focus] : players.y[index];
                foundTargetZ = !inSight ? out.seenZ[actor] : focus >= 0 ? in.z[focus] : players.z[index];
            }
        }
        CollisionWorldCache actorCollision = collisionFor(in, actor, collisionWorlds);
        boolean targetOverVoid = (hasCombatTarget || hunting || noticing) && actorCollision != null
                && Footing.dropsIntoVoid(actorCollision, floorBlock(foundTargetX), floorBlock(foundTargetY), floorBlock(foundTargetZ));
        boolean cannotFly = in.rocketsCarried[actor] <= 0 || in.rocketsUsed[actor] >= in.rocketsCarried[actor]
                || findItemKind(in, actor, ItemKinds.MACE) < 0;
        if (targetOverVoid && cannotFly) {
            hunting = false;
            noticing = false;
            if (apartFrom(in, actor, foundTargetX, foundTargetZ) > 3.2 || foundTargetY < in.y[actor] - 2.0) {
                hasCombatTarget = false;
                foundTargetSlot = foundTargetPlayerId = -1;
                out.focusSlot[actor] = -1;
                out.focusPlayerId[actor] = -1;
            }
        }

        int guarded = in.guarding[actor] - 1;
        boolean guard = guarded >= 0 && guarded < activeCount && in.rank[guarded] == SPOKE_RANK
                && (in.flags[guarded] & (CrowdState.ACTIVE | CrowdState.DEAD)) == CrowdState.ACTIVE
                && in.worldIndex[guarded] == in.worldIndex[actor];
        if (guard && (hasCombatTarget || hunting || noticing)
                && distanceSquared(foundTargetX, foundTargetZ, in.x[guarded], in.z[guarded]) > GUARD_LEASH * GUARD_LEASH) {
            hasCombatTarget = hunting = noticing = false;
        }
        boolean aware = hasCombatTarget || hunting || noticing;
        double apart = aware ? Math.sqrt(distanceSquared(in.x[actor], in.z[actor], foundTargetX, foundTargetZ))
                : Double.MAX_VALUE;
        int spearSlot = pvpActor && aware ? findItemKind(in, actor, ItemKinds.SPEAR) : -1;

        boolean spearing = spearSlot >= 0 && apart >= SPEAR_CROWDED;
        double reach = spearing ? SPEAR_REACH : CombatGenomeRules.preferredReach(in, actor);
        int held = in.hotbarSlot[actor] & 0xff;
        int foodSlot = pvpActor ? findItemKind(in, actor, ItemKinds.FOOD) : -1;

        // Priority 1: Survival shielding against imminent Elytra-Mace dives, TNT/Creeper blasts, and carts.
        boolean blockingMace = false;
        double diverX = 0.0, diverY = 0.0, diverZ = 0.0;
        if (pvpActor && in.hasShield[actor] != 0 && in.shieldDisabledTicks[actor] == 0 && players != null) {
            int nearestDiver = -1;
            double bestDiverDistSq = 26.0 * 26.0;
            int limit = Math.min(playerCount, players.count);
            for (int p = 0; p < limit; p++) {
                if (!players.elyMacerDiving[p] || !players.fair(p, in.rank[actor])
                        || players.worldIndex[p] != in.worldIndex[actor]) continue;
                double ddx = players.x[p] - in.x[actor], ddz = players.z[p] - in.z[actor];
                double dSq = ddx * ddx + ddz * ddz;
                if (dSq < bestDiverDistSq) {
                    bestDiverDistSq = dSq;
                    nearestDiver = p;
                }
            }
            if (nearestDiver < 0) {
                out.maceReactTicks[actor] = 0;
            } else {
                int react = in.maceReactTicks[actor];
                if (react == 0) {
                    boolean willBlock = (nextRandom(out, actor) & 1) == 0;
                    out.maceReactTicks[actor] = (byte) (willBlock ? 2 + Math.floorMod(in.entityId[actor], 2) : -1);
                } else if (react > 1) {
                    out.maceReactTicks[actor] = (byte) (react - 1);
                } else if (react == 1) {
                    out.maceReactTicks[actor] = 1;
                    blockingMace = true;
                    diverX = players.x[nearestDiver];
                    diverY = players.y[nearestDiver];
                    diverZ = players.z[nearestDiver];
                }
            }
        } else {
            out.maceReactTicks[actor] = 0;
        }

        boolean blockingCart = false;
        boolean urgentBlast = blockingMace;
        double nearCartX = 0.0, nearCartY = 0.0, nearCartZ = 0.0;
        if (pvpActor && in.hasShield[actor] != 0 && in.shieldDisabledTicks[actor] == 0 && cartThreatCount > 0) {
            int nearestBlast = -1;
            double bestBlastDistSq = 9.5 * 9.5;
            int nearestCart = -1;
            double bestCartDistSq = 9.0 * 9.0;
            for (int c = 0; c < cartThreatCount; c++) {
                if (cartThreatWorld[c] != in.worldIndex[actor]) continue;
                double cdx = cartThreatX[c] - in.x[actor], cdy = cartThreatY[c] - in.y[actor], cdz = cartThreatZ[c] - in.z[actor];
                double dSq = cdx * cdx + cdy * cdy + cdz * cdz;
                if (cartThreatMustBlock[c]) {
                    if (dSq < bestBlastDistSq) {
                        bestBlastDistSq = dSq;
                        nearestBlast = c;
                    }
                } else if (dSq < bestCartDistSq) {
                    bestCartDistSq = dSq;
                    nearestCart = c;
                }
            }
            int chosen = nearestBlast >= 0 ? nearestBlast : nearestCart;
            if (chosen < 0) {
                out.cartReactTicks[actor] = 0;
                out.cartThreatId[actor] = 0;
            } else {
                int cid = cartThreatIds[chosen];
                boolean mustBlock = cartThreatMustBlock[chosen];
                if (in.cartThreatId[actor] != cid) {
                    out.cartThreatId[actor] = cid;
                    boolean willBlock;
                    int delay;
                    if (mustBlock) {
                        willBlock = true;
                        delay = 1;
                    } else {
                        int mix = (in.entityId[actor] * 0x9E3779B9) ^ (cid * 0x85EBCA6B);
                        mix ^= mix >>> 15;
                        willBlock = Math.floorMod(mix, 10) == 0;
                        delay = 2 + Math.floorMod(in.entityId[actor], 2);
                    }
                    out.cartReactTicks[actor] = (byte) (willBlock ? delay : -1);
                } else if (in.cartReactTicks[actor] > 1) {
                    out.cartReactTicks[actor] = (byte) (in.cartReactTicks[actor] - 1);
                } else if (in.cartReactTicks[actor] == 1) {
                    out.cartReactTicks[actor] = 1;
                    blockingCart = true;
                    urgentBlast |= mustBlock;
                    nearCartX = cartThreatX[chosen];
                    nearCartY = cartThreatY[chosen];
                    nearCartZ = cartThreatZ[chosen];
                }
            }
        } else {
            out.cartReactTicks[actor] = 0;
            out.cartThreatId[actor] = 0;
        }
        int maceAvailable = pvpActor ? findItemKind(in, actor, ItemKinds.MACE) : -1;
        boolean maceStrikePriority = pvpActor && maceAvailable >= 0 && hasCombatTarget && apart <= 6.5
                && (in.windTimer[actor] >= 10 || in.diveTimer[actor] > 0
                || ((in.flags[actor] & CrowdState.GROUNDED) == 0 && in.fallDistance[actor] >= SMASH_FROM));
        float effectiveHp = in.health[actor] + in.absorption[actor];
        boolean blastInstaKillRisk = effectiveHp <= 7.0f || (effectiveHp <= 10.0f && in.totemCharges[actor] <= 0);
        if (maceStrikePriority && !blastInstaKillRisk) {
            blockingCart = false;
            urgentBlast = blockingMace;
        }

        // Priority 2: Splash healing burst in trades before golden apples when under pressure.
        boolean healing = foodSlot >= 0
                && in.mealsUsed[actor] < allowance(in, actor, Byte.MAX_VALUE, in.foodCarried)
                && (CombatGenomeRules.shouldHeal(in, actor) && (in.mealCooldown[actor] == 0 || in.health[actor] <= 4.0f)
                || held == foodSlot && in.itemUseState[actor] == 1 && in.health[actor] < NpcDamage.MAX_HEALTH);
        boolean potting = false;
        if (pvpActor) {
            int timer = in.potTimer[actor];
            if (timer > 0) {
                if (urgentBlast && timer > 1 && in.health[actor] > 6.0f) {
                    out.potTimer[actor] = 0;
                } else {
                    potting = true;
                    if (timer == 1) {
                        if (in.pitch[actor] >= 55.0f) {
                            out.potsUsed[actor]++;
                            out.damageEvents[actor] |= NpcDamage.EVENT_POT_DRAW;
                            out.potTimer[actor] = -14;
                        } else {
                            out.potTimer[actor] = 1;
                        }
                    } else {
                        out.potTimer[actor] = (byte) (timer - 1);
                    }
                }
            } else if (timer < 0) {
                out.potTimer[actor] = (byte) (timer + 1);
            } else if ((!urgentBlast || in.health[actor] <= 6.0f)
                    && in.health[actor] <= potBelow(in, actor)
                    && in.potsUsed[actor] < allowance(in, actor, pots, in.potsCarried)) {
                potting = true;
                out.potTimer[actor] = 4;
                out.damageEvents[actor] |= NpcDamage.EVENT_POT_HOLD;
            }
        }
        // Priority 3: Buffing when out of imminent blast danger and above critical health.
        boolean buffing = throwingBuff;
        if (buffing && (blockingMace || urgentBlast) && in.buffTimer[actor] > 1) {
            buffing = false;
            out.buffTimer[actor] = 0;
        }
        if (pvpActor && !buffing && in.buffTimer[actor] == 0 && !potting && !healing
                && !blockingCart && !blockingMace
                && (aware || hasCombatTarget) && in.knockbackTicks[actor] == 0
                && (in.flags[actor] & CrowdState.GROUNDED) != 0
                && in.diveTimer[actor] <= 0 && in.windTimer[actor] == 0 && in.pearlTimer[actor] == 0
                && in.cartTimer[actor] <= 0 && in.health[actor] > Math.min(POT_BELOW, potBelow(in, actor))) {
            int kind = (in.strengthTicks[actor] <= 20 || in.strengthAmplifier[actor] < 1) ? CrowdState.BUFF_STRENGTH
                    : (in.speedTicks[actor] <= 20 || in.speedAmplifier[actor] < 1) ? CrowdState.BUFF_SPEED
                    : (in.buffMask[actor] & CrowdState.BUFF_FIRE) != 0 && in.fireResistTicks[actor] <= 20
                    ? CrowdState.BUFF_FIRE : 0;
            if (kind != 0) {
                buffing = true;
                out.buffTimer[actor] = BUFF_THROW_TICKS;
                out.buffKind[actor] = (byte) kind;
                out.damageEvents[actor] |= NpcDamage.EVENT_POT_HOLD;
            }
        }
        if (potting || buffing || ((blockingMace || urgentBlast) && (in.itemUseState[actor] != 1 || (in.itemUseTicks[actor] & 0xff) < 22))) {
            healing = false;
        }
        boolean gapToHeal = healing && aware && apart <= 4.2 && (in.itemUseTicks[actor] & 0xff) < 10
                && in.health[actor] > 5.0f && !blockingMace && !blockingCart;
        boolean wraithCartActor = in.wraithMode[actor] == CrowdState.WRAITH_CART;
        boolean wraithActor = in.wraithMode[actor] == CrowdState.WRAITH_MACE
                || (!wraithCartActor && in.wraithMode[actor] == CrowdState.WRAITH_NONE && in.rocketsCarried[actor] > 0 && maceAvailable >= 0);
        int cartLimit = wraithCartActor && carts > 0 ? Byte.MAX_VALUE : carts;
        int arrowLimit = wraithCartActor && arrows > 0 ? Byte.MAX_VALUE : arrows;
        boolean targetPopped = hasCombatTarget && foundTargetPlayerId >= 0 && players != null
                && players.isPoppedRecently(foundTargetPlayerId);
        boolean carting = false;
        if (pvpActor) {
            int burning = in.cartTimer[actor];
            if (burning > 0) {
                carting = true;
                int pause = wraithCartActor ? HT_CART_PAUSE_TICKS : CART_PAUSE_TICKS;
                out.cartTimer[actor] = (byte) (burning > 1 ? burning - 1 : -pause);
            } else if (burning < 0) {
                out.cartTimer[actor] = (byte) (burning + 1);
            } else if (sharpFighting && hasCombatTarget && foundTargetPlayerId >= 0 && !potting && !healing
                    && !buffing && !blockingCart && !blockingMace
                    && (!wraithActor || targetPopped)
                    && (!wraithActor || in.arrowsUsed[actor] < allowance(in, actor, arrowLimit, in.arrowsCarried))
                    && (!wraithCartActor || (in.crossbow[actor] == CrowdState.CROSSBOW_LOADED
                    && in.arrowsUsed[actor] < allowance(in, actor, arrowLimit, in.arrowsCarried)))
                    && SkillTier.knows(in, actor, SkillTier.Discipline.CART, SkillTier.HT4)
                    && in.pearlTimer[actor] <= 0 && apart <= (wraithCartActor ? HT_CART_TO : CART_TO)
                    && in.cartsUsed[actor] < allowance(in, actor, cartLimit, in.cartsCarried)
                    && in.health[actor] > (wraithCartActor ? 8.0f : CART_MIN_HEALTH)
                    && (!wraithActor || in.diveTimer[actor] <= 0)
                    && (wraithActor || wraithCartActor || CartDoctrine.worthIt(in.health[actor] + in.absorption[actor],
                    players.healthOf(foundTargetPlayerId), apart))
                    && (in.flags[actor] & CrowdState.GROUNDED) != 0
                    && tick - lastCart.getOrDefault(foundTargetPlayerId, -1_000L) >= (wraithCartActor ? HT_CART_GAP_TICKS : CART_GAP_TICKS)
                    && Perception.canSee(collisionFor(in, actor, collisionWorlds), in.x[actor], in.y[actor],
                    in.z[actor], foundTargetX, foundTargetY, foundTargetZ)
                    && cartSpot(out, actor, collisionFor(in, actor, collisionWorlds), in.x[actor], in.y[actor],
                    in.z[actor], foundTargetX, foundTargetY, foundTargetZ)) {
                carting = true;
                out.cartTimer[actor] = (byte) (wraithCartActor ? HT_CART_TICKS : CART_TICKS);
                out.cartsUsed[actor]++;
                out.damageEvents[actor] |= NpcDamage.EVENT_CART;
                lastCart.put(foundTargetPlayerId, tick);
                if (wraithActor && players != null) players.consumePopped(foundTargetPlayerId);
            }
        }

        boolean creepering = false;
        if (pvpActor && in.creepersCarried[actor] > 0) {
            int going = in.creeperTimer[actor];
            if (going > 0) {
                creepering = true;
                out.creeperTimer[actor] = (byte) (going > 1 ? going - 1 : -CREEPER_PAUSE_TICKS);
            } else if (going < 0) {
                out.creeperTimer[actor] = (byte) (going + 1);
            } else if (sharpFighting && hasCombatTarget && foundTargetPlayerId >= 0 && !potting && !healing
                    && !buffing && !blockingCart && !blockingMace && !carting
                    && SkillTier.knows(in, actor, SkillTier.Discipline.CART, SkillTier.LT3)
                    && in.pearlTimer[actor] <= 0 && (in.flags[actor] & CrowdState.GROUNDED) != 0
                    && in.creepersUsed[actor] < allowance(in, actor, creepers, in.creepersCarried)
                    && CartDoctrine.worthIt(in.health[actor] + in.absorption[actor], players.healthOf(foundTargetPlayerId), apart)
                    && tick - lastCreeper.getOrDefault(foundTargetPlayerId, -1_000L) >= CREEPER_GAP_TICKS
                    && Perception.canSee(collisionFor(in, actor, collisionWorlds), in.x[actor], in.y[actor],
                    in.z[actor], foundTargetX, foundTargetY, foundTargetZ)) {

                double headX = foundTargetX - in.seenX[actor], headZ = foundTargetZ - in.seenZ[actor];
                double inward = apart < 1.0e-6 ? 0.0
                        : (headX * (in.x[actor] - foundTargetX) + headZ * (in.z[actor] - foundTargetZ)) / apart;
                CreeperTech.Move move = CreeperTech.choose(apart, foundTargetY - in.y[actor], in.health[actor],
                        inward > 0.15, Math.floorMod(in.entityId[actor] + (int) (tick / 80), 4));
                if (move != CreeperTech.Move.NONE) {
                    creepering = true;
                    out.creeperMove[actor] = (byte) move.ordinal();
                    out.creeperX[actor] = foundTargetX;
                    out.creeperY[actor] = foundTargetY;
                    out.creeperZ[actor] = foundTargetZ;
                    out.creeperTimer[actor] = (byte) CreeperTech.busyTicks(move);
                    out.creepersUsed[actor]++;
                    out.damageEvents[actor] |= NpcDamage.EVENT_CREEPER;
                    lastCreeper.put(foundTargetPlayerId, tick);
                }
            }

            if (creepering) {
                carting = true;
                out.cartX[actor] = in.x[actor] + CART_CLEAR;
                out.cartZ[actor] = in.z[actor];
            }
        }

        boolean regearing = false;
        boolean atStation = regearOn && in.worldIndex[actor] == regearWorld;
        if (in.regearCooldown[actor] > 0) out.regearCooldown[actor] = (short) (in.regearCooldown[actor] - 1);
        if (pvpActor && in.loadoutId[actor] >= 0 && !carting) {
            boolean outOfHealing = in.potsCarried[actor] > 0
                    && in.potsUsed[actor] >= allowance(in, actor, pots, in.potsCarried);
            boolean outOfSpares = in.pearlsCarried[actor] > 0 && in.pearlsUsed[actor] >= in.pearlsCarried[actor]
                    || in.creepersCarried[actor] > 0 && in.creepersUsed[actor] >= in.creepersCarried[actor];
            int tier = RegearRules.tier(in.health[actor], outOfHealing, outOfSpares);
            boolean going = in.regearing[actor] != 0;
            if (going || RegearRules.mayStart(tier, apart, in.regearCooldown[actor], in.regearCount[actor])) {
                regearing = true;
                boolean there;
                if (atStation) {
                    double toX = regearX - in.x[actor], toZ = regearZ - in.z[actor];
                    there = Math.sqrt(toX * toX + toZ * toZ) <= REGEAR_NEAR;
                } else {
                    there = RegearRules.clearToOpen(apart);
                }
                if (!there) {
                    out.regearing[actor] = 1;
                    out.regearTimer[actor] = 0;
                } else if (in.regearTimer[actor] + 1 >= REGEAR_TICKS) {
                    NpcDamage.resupply(out, actor);
                    regearing = false;
                } else if (!atStation && RegearRules.interrupted(apart)) {
                    out.regearing[actor] = 1;
                    out.regearTimer[actor] = 0;
                } else {
                    out.regearing[actor] = 1;
                    out.regearTimer[actor] = (short) (in.regearTimer[actor] + 1);
                }
            }
        }

        boolean feinting = false;
        if (in.feintCooldown[actor] > 0) out.feintCooldown[actor] = (byte) (in.feintCooldown[actor] - 1);
        if (in.webCooldown[actor] > 0) out.webCooldown[actor] = (short) (in.webCooldown[actor] - 1);
        if (sharpFighting && pvpActor && hasCombatTarget && foundTargetPlayerId >= 0 && !carting && !regearing && !potting && !healing) {
            if (in.feintTimer[actor] > 0) {
                feinting = true;
                out.feintTimer[actor] = (byte) (in.feintTimer[actor] - 1);
                if (in.feintTimer[actor] == 1) out.feintCooldown[actor] = (byte) DuelTricks.FEINT_COOLDOWN;
            } else if (out.attackCooldown[actor] <= 2 && SkillTier.knows(in, actor, SkillTier.Discipline.SWORD, SkillTier.LT3)
                    && in.crystalsUsed[actor] >= in.crystalsCarried[actor] && in.anchorsUsed[actor] >= in.anchorsCarried[actor]
                    && DuelTricks.feintDue((int) (in.entityId[actor] * 13L + tick), in.feintCooldown[actor], apart, reach)) {
                feinting = true;
                out.feintTimer[actor] = (byte) DuelTricks.feintTicks(in.entityId[actor] + (int) tick);
                out.flags[actor] |= CrowdState.ANIMATE_INTENT;
            }
            if (!feinting && in.websUsed[actor] < in.websCarried[actor] && in.pearlTimer[actor] <= 0
                    && (in.flags[actor] & CrowdState.GROUNDED) != 0 && in.creeperTimer[actor] == 0
                    && DuelTricks.webDue(in.health[actor], apart, in.webCooldown[actor])
                    && Perception.canSee(collisionFor(in, actor, collisionWorlds), in.x[actor], in.y[actor],
                    in.z[actor], foundTargetX, foundTargetY, foundTargetZ)) {

                double vx = 0.0, vz = 0.0;
                if (foundTargetSlot == in.focusSlot[actor] && foundTargetPlayerId == in.focusPlayerId[actor] && in.unseenTicks[actor] == 0) {
                    vx = foundTargetX - in.seenX[actor];
                    vz = foundTargetZ - in.seenZ[actor];
                    if (vx * vx + vz * vz > 1.0) vx = vz = 0.0;
                }
                out.creeperX[actor] = foundTargetX + vx * 4.0;
                out.creeperY[actor] = foundTargetY;
                out.creeperZ[actor] = foundTargetZ + vz * 4.0;
                out.websUsed[actor]++;
                out.webCooldown[actor] = (short) DuelTricks.webCooldown(in.entityId[actor] + (int) tick);
                out.damageEvents[actor] |= NpcDamage.EVENT_WEB;
            }
        }
        boolean crystalling = false;
        if (pvpActor) {
            int at = in.crystalTimer[actor];
            int step = crystalStep(in, actor);
            if (at > 0) {
                crystalling = true;

                if (at >= step * 2) {
                    out.damageEvents[actor] |= NpcDamage.EVENT_CRYSTAL_BLAST;
                    out.crystalTimer[actor] = -CRYSTAL_PAUSE_TICKS;
                } else {
                    out.crystalTimer[actor] = at + 1;
                }
            } else if (at < 0) {
                out.crystalTimer[actor] = at + 1;
            } else if (sharpFighting && hasCombatTarget && foundTargetPlayerId >= 0 && !potting && !healing
                    && !buffing && !blockingCart && !blockingMace && !carting
                    && SkillTier.knows(in, actor, SkillTier.Discipline.CRYSTAL, SkillTier.HT4)
                    && in.pearlTimer[actor] <= 0 && apart >= CRYSTAL_FROM && apart <= CRYSTAL_TO
                    && (in.crystalsUsed[actor] < in.crystalsCarried[actor]
                    || in.anchorsUsed[actor] < in.anchorsCarried[actor])
                    && in.health[actor] > CART_MIN_HEALTH
                    && crystalSpot(out, actor, collisionFor(in, actor, collisionWorlds), in.x[actor], in.z[actor],
                    foundTargetX, foundTargetY, foundTargetZ)) {
                crystalling = true;
                out.crystalTimer[actor] = 1;

                boolean anchor = in.crystalsUsed[actor] >= in.crystalsCarried[actor];
                out.blastKind[actor] = (byte) (anchor ? 1 : 0);
                if (anchor) out.anchorsUsed[actor]++;
                else out.crystalsUsed[actor]++;
                out.damageEvents[actor] |= NpcDamage.EVENT_CRYSTAL;
            }
        }

        int windSlot = pvpActor ? findItemKind(in, actor, ItemKinds.WIND_CHARGE) : -1;
        boolean windMover = pvpActor && windSlot >= 0 && in.windCarried[actor] > 0 && in.rocketsCarried[actor] <= 0;
        boolean windMacer = windMover && maceAvailable >= 0;
        boolean windLaunching = false;
        boolean windMaceDiving = false;
        boolean targetWebbed = hasCombatTarget && foundTargetSlot >= 0
                && (in.flags[foundTargetSlot] & CrowdState.IN_COBWEB) != 0;
        boolean needClimbOrGapBoost = hasCombatTarget && apart >= 3.0 && apart <= 18.0
                && (foundTargetY > in.y[actor] + 2.2 || in.stuckTicks[actor] >= 6 || apart > 9.5);
        if (windMover) {
            int wt = in.windTimer[actor];
            if (wt < 0) {
                wt = (windMacer && (targetWebbed || needClimbOrGapBoost) && wt < -6) ? -1 : wt + 1;
                out.windTimer[actor] = wt;
            } else if (wt >= 1 && wt < 10) {
                if (blockingMace || blockingCart || potting || buffing || healing || !hasCombatTarget
                        || (in.flags[actor] & CrowdState.IN_COBWEB) != 0) {
                    out.windTimer[actor] = -20;
                } else {
                    if (wt == 1 && (in.flags[actor] & CrowdState.GROUNDED) != 0) {
                        out.flags[actor] |= CrowdState.JUMP_REQUESTED;
                    }
                    if ((wt >= 2 && in.pitch[actor] >= 58.0f) || wt >= 4) {
                        out.windUsed[actor]++;
                        out.damageEvents[actor] |= NpcDamage.EVENT_WIND_THROW;
                        out.flags[actor] |= CrowdState.ANIMATE_INTENT;
                        if (windMacer) {
                            out.windTimer[actor] = 10;
                            windMaceDiving = true;
                        } else {
                            out.windTimer[actor] = -45;
                        }
                    } else {
                        out.windTimer[actor] = wt + 1;
                        windLaunching = true;
                    }
                }
            } else if (wt >= 10 && windMacer) {
                boolean groundedNow = (in.flags[actor] & CrowdState.GROUNDED) != 0;
                if ((in.flags[actor] & CrowdState.IN_COBWEB) != 0 || wt >= 80
                        || (wt >= 16 && groundedNow && in.vy[actor] <= 0.05f)) {
                    out.windTimer[actor] = targetWebbed
                            ? -12 : -(36 + Math.floorMod(in.entityId[actor] + (int) tick, 25));
                } else {
                    out.windTimer[actor] = wt + 1;
                    windMaceDiving = true;
                }
            } else if (sharpFighting && hasCombatTarget && !potting && !buffing && !healing
                    && !blockingCart && !blockingMace && !carting && !crystalling
                    && (in.flags[actor] & CrowdState.GROUNDED) != 0
                    && (in.flags[actor] & CrowdState.IN_COBWEB) == 0
                    && in.windUsed[actor] < allowance(in, actor, Byte.MAX_VALUE, in.windCarried)
                    && ((windMacer && apart <= 11.0) || needClimbOrGapBoost)
                    && in.health[actor] > 5.0f
                    && openAbove(collisionFor(in, actor, collisionWorlds), in.x[actor], in.y[actor], in.z[actor])) {
                windLaunching = true;
                out.windTimer[actor] = 1;
                out.flags[actor] |= CrowdState.JUMP_REQUESTED;
            } else {
                out.windTimer[actor] = 0;
            }
        } else {
            out.windTimer[actor] = 0;
        }
        boolean throwing = false;
        boolean justThrewPearl = false;
        boolean pearlLanded = false;
        if (pvpActor && pearls > 0) {
            int pt = in.pearlTimer[actor];
            if (pt > 0) {
                int nextPt = pt - 1;
                if (nextPt <= 0) {
                    land(out, actor);
                    pearlLanded = true;
                } else {
                    out.pearlTimer[actor] = (byte) nextPt;
                }
            } else if (pt < 0) {
                out.pearlTimer[actor] = (byte) (pt + 1);
            } else if (sharpFighting && hasCombatTarget && !potting && !buffing && !blockingCart && !blockingMace
                    && !carting && !crystalling && !windLaunching && !targetOverVoid
                    && in.diveTimer[actor] <= 0
                    && (in.flags[actor] & CrowdState.IN_COBWEB) == 0
                    && in.pearlsUsed[actor] < allowance(in, actor, pearls, in.pearlsCarried)) {
                CollisionWorldCache pCol = collisionFor(in, actor, collisionWorlds);
                boolean lowEscape = in.health[actor] <= 7.0f && apart <= 5.5
                        && (!healing || (in.itemUseTicks[actor] & 0xff) < 18)
                        && SkillTier.knows(in, actor, SkillTier.Discipline.PEARL, SkillTier.LT4);
                boolean chaseOrClimb = !healing && in.health[actor] > 7.5f
                        && ((apart >= 11.0 && apart <= 34.0)
                        || (foundTargetY > in.y[actor] + 3.0 && apart >= 5.0)
                        || (in.stuckTicks[actor] >= 8 && apart >= 4.5 && foundTargetY >= in.y[actor] + 1.5));
                if (lowEscape && aimEscapePearl(in, out, actor, pCol)) {
                    throwing = true;
                    justThrewPearl = true;
                    out.flags[actor] |= CrowdState.ANIMATE_INTENT;
                } else if (chaseOrClimb && aimPearl(in, out, actor, pCol, apart)) {
                    throwing = true;
                    justThrewPearl = true;
                    out.flags[actor] |= CrowdState.ANIMATE_INTENT;
                }
            }
        } else {
            out.pearlTimer[actor] = 0;
        }
        int maceSlot = maceAvailable;
        if (pvpActor && wraithActor) {
            int since = in.diveTimer[actor];
            if (since < 0) {
                since++;
                if (since == 0 && (in.flags[actor] & CrowdState.GROUNDED) == 0) {
                    if (in.vy[actor] > 0.25f) {
                        // Still climbing from Wind Burst bounce: hold freefall with mace until near apex.
                        out.diveTimer[actor] = -1;
                    } else {
                        // Transition straight out of a Wind Burst bounce back into Elytra glide
                        since = ROCKET_CLIMB_TICKS + 1;
                        out.knockbackTicks[actor] = 0;
                        out.knockbackVelocityX[actor] = out.knockbackVelocityZ[actor] = 0.0f;
                        out.flags[actor] |= CrowdState.GLIDING;
                    }
                } else {
                    out.diveTimer[actor] = since;
                }
            }
            boolean waitToCart = targetPopped && apart <= 6.5 && !potting && !buffing && !healing;
            if (since == 0 && sharpFighting && hasCombatTarget
                    && !potting && !buffing && !healing && !carting && !crystalling && !waitToCart
                    && apart <= ROCKET_TO && in.rocketsUsed[actor] < in.rocketsCarried[actor]
                    && in.health[actor] > 4.0f
                    && (in.flags[actor] & CrowdState.IN_COBWEB) == 0
                    && openAbove(collisionFor(in, actor, collisionWorlds), in.x[actor], in.y[actor], in.z[actor])) {
                since = 1;
            }
            if (since > 0) {
                rocketDive(in, out, actor, since, maceSlot, collisionFor(in, actor, collisionWorlds),
                        hasCombatTarget, reach, players, playerCount, tick, dt, personality);
                return;
            }
        } else {
            out.diveTimer[actor] = 0;
        }
        boolean diving = false;

        boolean targetBusy = false;
        boolean targetDrawingBow = false;
        double targetVx = 0.0, targetVz = 0.0;
        if (hasCombatTarget) {
            if (foundTargetSlot >= 0) {
                targetBusy = in.itemUseState[foundTargetSlot] == 1;
            } else {
                int index = Perception.playerIndex(players, playerCount, foundTargetPlayerId, in.worldIndex[actor], in.rank[actor]);
                targetDrawingBow = players.using[index] == PlayerSnapshot.USING_BOW;
                targetBusy = players.using[index] != PlayerSnapshot.USING_NOTHING;
            }
            if (foundTargetSlot == in.focusSlot[actor] && foundTargetPlayerId == in.focusPlayerId[actor]
                    && in.unseenTicks[actor] == 0) {
                targetVx = foundTargetX - in.seenX[actor];
                targetVz = foundTargetZ - in.seenZ[actor];
                if (targetVx * targetVx + targetVz * targetVz > 1.0) targetVx = targetVz = 0.0;
            }
        }
        boolean drawing = false;
        if (pvpActor) {
            int pull = in.bowTimer[actor];
            byte crossbow = in.crossbow[actor];
            out.crossbow[actor] = crossbow;
            if (pull > 0 && crossbow == CrowdState.CROSSBOW_LOADING) {
                boolean interrupted = potting || carting;
                if (interrupted || pull == 1) {
                    out.crossbow[actor] = interrupted ? CrowdState.CROSSBOW_EMPTY : CrowdState.CROSSBOW_LOADED;
                    out.bowTimer[actor] = -1;
                    out.shotY[actor] = Double.NaN;
                    out.damageEvents[actor] |= NpcDamage.EVENT_SHOOT;
                } else {
                    drawing = true;
                    out.bowTimer[actor] = (byte) (pull - 1);
                }
            } else if (pull > 0) {
                if (!hasCombatTarget || foundTargetPlayerId < 0 || potting || carting || apart < SHOOT_CANCEL) {
                    out.bowTimer[actor] = -BOW_PAUSE_TICKS;
                    out.shotY[actor] = Double.NaN;
                    out.damageEvents[actor] |= NpcDamage.EVENT_SHOOT;
                } else if (pull > 1) {
                    drawing = true;
                    out.bowTimer[actor] = (byte) (pull - 1);
                } else {

                    double flight = SkillTier.knows(in, actor, SkillTier.Discipline.BOW, SkillTier.HT4)
                            ? apart / (crossbow != 0 ? CROSSBOW_ARROW_SPEED : ARROW_SPEED) : 0.0;
                    out.shotX[actor] = foundTargetX + targetVx * flight;
                    out.shotY[actor] = foundTargetY;
                    out.shotZ[actor] = foundTargetZ + targetVz * flight;
                    out.bowTimer[actor] = -BOW_PAUSE_TICKS;
                    out.arrowsUsed[actor]++;
                    out.damageEvents[actor] |= NpcDamage.EVENT_SHOOT;
                    if (crossbow != 0) out.crossbow[actor] = CrowdState.CROSSBOW_EMPTY;
                }
            } else if (pull < 0) {
                out.bowTimer[actor] = (byte) (pull + 1);
            } else if (crossbow == CrowdState.CROSSBOW_EMPTY && sharpFighting && hasCombatTarget && !potting && !healing
                    && !carting && !throwing && in.pearlTimer[actor] <= 0 && (apart >= SHOOT_FROM || wraithCartActor)
                    && in.arrowsUsed[actor] < allowance(in, actor, arrowLimit, in.arrowsCarried)) {
                drawing = true;
                out.crossbow[actor] = CrowdState.CROSSBOW_LOADING;
                out.bowTimer[actor] = (byte) Math.max(8, CROSSBOW_LOAD_TICKS - 5 * (in.crossbowQuickCharge[actor] & 0xff));
                out.damageEvents[actor] |= NpcDamage.EVENT_BOW_DRAW;
            } else if (sharpFighting && hasCombatTarget && foundTargetPlayerId >= 0 && !potting && !healing
                    && !buffing && !blockingCart && !blockingMace && !carting && !throwing && in.pearlTimer[actor] <= 0
                    && apart >= SHOOT_FROM && apart <= SHOOT_TO
                    && (!wraithActor || in.rocketsUsed[actor] >= in.rocketsCarried[actor])
                    && (!wraithCartActor || apart >= 10.0)
                    && in.arrowsUsed[actor] < allowance(in, actor, arrowLimit, in.arrowsCarried) && Math.floorMod(in.entityId[actor] * 3L + tick, 5L) == 0L
                    && tick - lastShot.getOrDefault(foundTargetPlayerId, -1_000L) >= SHOT_GAP_TICKS
                    && Perception.canSee(collisionFor(in, actor, collisionWorlds), in.x[actor], in.y[actor],
                    in.z[actor], foundTargetX, foundTargetY, foundTargetZ)) {
                drawing = true;
                out.bowTimer[actor] = (byte) (crossbow == CrowdState.CROSSBOW_LOADED ? CROSSBOW_AIM_TICKS : BOW_TICKS);
                out.damageEvents[actor] |= NpcDamage.EVENT_BOW_DRAW;
                lastShot.put(foundTargetPlayerId, tick);
            }
        }
        if (pvpActor) {
            double fleeing = apart > 1.0e-3 && hasCombatTarget
                    ? (targetVx * (foundTargetX - in.x[actor]) + targetVz * (foundTargetZ - in.z[actor])) / apart : 0.0;
            TacticRules.choose(in, out, actor, targetBusy, fleeing);
        }
        boolean retreating = aware && (out.tactic[actor] == TacticRules.RETREAT || out.shakenTicks[actor] > 0)
                && (healing || potting || apart > 3.2);
        boolean pressing = hasCombatTarget && out.tactic[actor] == TacticRules.PRESS;

        if (out.quickDraw[actor] > 0 && out.quickDraw[actor] < Byte.MAX_VALUE) out.quickDraw[actor]++;
        int bowSlot = pvpActor ? findItemKind(in, actor, ItemKinds.BOW) : -1;
        if (pvpActor && bowSlot < 0) bowSlot = findItemKind(in, actor, ItemKinds.CROSSBOW);
        int desiredSlot = held;
        int draw = 0;
        boolean targetIsBlocking = false;
        boolean flankingShield = false;
        if (hasCombatTarget) {
            boolean targetBlocking = foundTargetPlayerId >= 0
                    ? players != null && players.isBlocking(foundTargetPlayerId)
                    : in.itemUseState[foundTargetSlot] == 2 && in.shieldDisabledTicks[foundTargetSlot] == 0;
            targetIsBlocking = targetBlocking;
            int axeSlot = findItemKind(in, actor, ItemKinds.AXE);
            int swapSlot = CombatGenomeRules.axeSwapSlot(out, actor, targetBlocking, axeSlot);
            if (targetBlocking && out.shieldObservedTicks[actor] == 1) {
                out.shieldHabit[actor] = (byte) Math.min(6, in.shieldHabit[actor] + 1);
            }
            flankingShield = targetBlocking && swapSlot < 0;
            desiredSlot = swapSlot >= 0 ? axeSlot : spearing ? spearSlot : FighterBrain.meleeSlot(in, actor);

            if (swapSlot < 0 && held == axeSlot && in.quickDraw[actor] > 0) {
                out.shieldObservedTicks[actor] = -AXE_LOCKOUT_TICKS;
            }
            if (swapSlot >= 0) draw = FighterBrain.AXE_DRAW_TICKS;
        }
        if (drawing && bowSlot >= 0) {
            desiredSlot = bowSlot;
            draw = 0;
        }
        if (healing) {
            desiredSlot = foodSlot;
            draw = 0;
        }
        if (throwing) {
            int pearlSlot = findItemKind(in, actor, ItemKinds.PEARL);
            if (pearlSlot >= 0) desiredSlot = pearlSlot;
            draw = 0;
        }
        if (potting || buffing) {
            blockingMace = false;
            blockingCart = false;
            draw = 0;
        }
        int shieldSlot = findItemKind(in, actor, ItemKinds.SHIELD);
        boolean canShield = in.hasShield[actor] != 0 && in.shieldDisabledTicks[actor] == 0;
        boolean shieldingArrows = hasCombatTarget && canShield && targetDrawingBow && apart > reach
                && !potting && !buffing && !healing && !carting && !windLaunching;
        boolean approachShield = hasCombatTarget && canShield && in.hasShield[actor] == 2 && shieldSlot == 0
                && apart > reach + 0.4 && apart <= 14.0 && !pressing
                && !potting && !buffing && !healing && !carting && !windLaunching && !windMaceDiving
                && out.attackCooldown[actor] == 0;
        boolean tapShield = hasCombatTarget && canShield && !pressing && !potting && !buffing && !healing
                && !carting && !windLaunching && !windMaceDiving
                && FighterBrain.raisesShield(out, actor, apart, reach, tick)
                && FighterBrain.canBlock(out, actor);
        boolean combatShield = shieldingArrows || approachShield || tapShield;
        if ((blockingMace || blockingCart || (combatShield && !justThrewPearl)) && shieldSlot >= 0) {
            desiredSlot = shieldSlot;
            draw = 0;
        } else if (!hasCombatTarget && !justThrewPearl && in.hasShield[actor] == 2 && shieldSlot == 0 && !healing && !potting && !buffing) {
            desiredSlot = shieldSlot;
        }
        int cartTotalTicks = wraithCartActor ? HT_CART_TICKS : CART_TICKS;
        int cartAge = carting ? cartTotalTicks - Math.max(0, out.cartTimer[actor]) : -1;
        boolean cartDrawingBow = carting && in.flameBow[actor] != 0 && cartAge <= CART_BOW_DRAW_AGE && bowSlot >= 0;
        boolean cartUsingCrossbow = carting && wraithCartActor && cartAge >= 3 && bowSlot >= 0;
        if (cartDrawingBow || cartUsingCrossbow) {
            desiredSlot = bowSlot;
            draw = 0;
            if (cartUsingCrossbow && cartAge == 3 && out.crossbow[actor] == CrowdState.CROSSBOW_LOADED) {
                out.crossbow[actor] = CrowdState.CROSSBOW_EMPTY;
            }
        } else if (carting) {
            int railSlot = findItemKind(in, actor, ItemKinds.RAIL);
            int minecartSlot = findItemKind(in, actor, ItemKinds.TNT_MINECART);
            int flintSlot = findItemKind(in, actor, ItemKinds.FLINT_AND_STEEL);
            if (wraithCartActor && cartAge == 2 && flintSlot >= 0) desiredSlot = flintSlot;
            else if ((wraithCartActor ? cartAge >= 1 : cartAge >= 10) && minecartSlot >= 0) desiredSlot = minecartSlot;
            else if (railSlot >= 0) desiredSlot = railSlot;
            else desiredSlot = held;
            draw = 0;
        } else if (crystalling) {
            desiredSlot = held;
        }
        if (windLaunching && windSlot >= 0 && !blockingMace && !blockingCart && !potting && !buffing && !healing) {
            desiredSlot = windSlot;
            draw = 0;
        } else if (windMaceDiving && maceSlot >= 0 && !blockingMace && !blockingCart && !potting && !buffing && !healing) {
            int axeSlotCheck = findItemKind(in, actor, ItemKinds.AXE);
            if (!(targetIsBlocking && axeSlotCheck >= 0 && desiredSlot == axeSlotCheck)) {
                desiredSlot = maceSlot;
                draw = 0;
            }
        }
        if (diving || (maceStrikePriority && !blastInstaKillRisk && !blockingMace)) {
            desiredSlot = maceSlot;
            draw = 0;
        }
        if (held != desiredSlot && (hasCombatTarget || healing || throwing || drawing || blockingMace || blockingCart || combatShield || carting || windLaunching || windMaceDiving)
                && !potting && !buffing) {
            out.hotbarSlot[actor] = (byte) desiredSlot;
            out.dirtyEquipmentMask[actor] |= 1;

            out.quickDraw[actor] = (byte) (draw > 0 ? 1 : 0);
            out.attackCooldown[actor] = draw > 0 ? draw
                    : (desiredSlot == maceSlot && (windMaceDiving || maceStrikePriority) && in.attackCooldown[actor] <= 6)
                    ? 6 : in.weaponCooldownByHotbar[actor * CrowdState.HOTBAR_SIZE + desiredSlot];
        }
        if (in.loadoutId[actor] >= 0) {
            int activeSlot = out.hotbarSlot[actor] & 0xff;
            int weaponIndex = actor * CrowdState.HOTBAR_SIZE + activeSlot;
            out.attackDamage[actor] = in.weaponDamageByHotbar[weaponIndex];
            out.attackCooldownPeriod[actor] = in.weaponCooldownByHotbar[weaponIndex];
        }

        boolean toCover = false;
        if (healing && aware && apart > COVER_IF_BEYOND && out.itemUseState[actor] != 1) {
            CollisionWorldCache terrain = collisionFor(in, actor, collisionWorlds);
            boolean running = !Float.isNaN(out.coverHeading[actor]);
            if (terrain != null && (running || in.itemUseTicks[actor] == 0) && Perception.canSee(terrain,
                    foundTargetX, foundTargetY, foundTargetZ, in.x[actor], in.y[actor], in.z[actor])) {
                if (!running || (tick + actor) % 4 == 0) {
                    out.coverHeading[actor] = Footing.coverHeading(terrain, in.x[actor], in.y[actor], in.z[actor],
                            foundTargetX, foundTargetY, foundTargetZ);
                }
                toCover = !Float.isNaN(out.coverHeading[actor]);
            }
        }
        if (toCover && !blockingCart && !blockingMace) {
            out.itemUseState[actor] = 0;
            out.itemUseTicks[actor] = 0;
        } else if (blockingMace || blockingCart) {
            if (out.itemUseState[actor] != 2) out.itemUseTicks[actor] = 0;
            else if ((out.itemUseTicks[actor] & 0xff) < 100) out.itemUseTicks[actor]++;
            out.itemUseState[actor] = 2;
        } else if (potting || buffing || gapToHeal) {
            out.itemUseState[actor] = 0;
            out.itemUseTicks[actor] = 0;
        } else if (healing) {
            if (out.itemUseState[actor] != 1) out.itemUseTicks[actor] = 0;
            int useTicks = (out.itemUseTicks[actor] & 0xff) + 1;
            if (useTicks >= 32) {
                out.health[actor] = Math.min(20.0f, out.health[actor] + 4.0f);
                out.itemUseState[actor] = 0;
                out.itemUseTicks[actor] = 0;
                out.mealCooldown[actor] = MEAL_PAUSE_TICKS;
                if (in.mealsUsed[actor] < Byte.MAX_VALUE) out.mealsUsed[actor]++;
            } else {
                out.itemUseState[actor] = 1;
                out.itemUseTicks[actor] = (byte) useTicks;
            }
        } else if (cartDrawingBow) {
            out.itemUseState[actor] = 1;
            out.itemUseTicks[actor] = (byte) Math.min(10, cartAge + 1);
        } else if (drawing) {
            out.itemUseState[actor] = 1;
            out.itemUseTicks[actor] = (byte) Math.min(100, (in.itemUseTicks[actor] & 0xff) + 1);
        } else if (hasCombatTarget) {
            byte use = (byte) (combatShield ? 2 : 0);
            if (out.itemUseState[actor] != use) out.itemUseTicks[actor] = 0;
            else if (use != 0 && (out.itemUseTicks[actor] & 0xff) < 100) out.itemUseTicks[actor]++;
            out.itemUseState[actor] = use;
        } else if (!wanderActor) {
            if (pvpActor) out.flags[actor] &= ~(CrowdState.SPRINTING | CrowdState.CROUCHING);
            if (out.itemUseState[actor] != 0) {
                out.itemUseState[actor] = 0;
                out.itemUseTicks[actor] = 0;
                CombatGenomeRules.axeSwapSlot(out, actor, false, -1);
            }
        }
        if (!healing) out.coverHeading[actor] = Float.NaN;
        int leader = pvpActor ? perception.leader(in, actor) : -1;
        boolean targetInWeb = false;
        boolean targetAllWeb = false;
        double webExpX = 0.0, webExpZ = 0.0;
        if (hasCombatTarget) {
            if (foundTargetPlayerId >= 0 && players != null) {
                int pWebIdx = Perception.playerIndex(players, playerCount, foundTargetPlayerId, in.worldIndex[actor], in.rank[actor]);
                if (pWebIdx >= 0) {
                    targetInWeb = players.touchingCobweb[pWebIdx];
                    targetAllWeb = players.allInCobweb[pWebIdx];
                    webExpX = players.webExposedX[pWebIdx];
                    webExpZ = players.webExposedZ[pWebIdx];
                }
            } else if (foundTargetSlot >= 0) {
                targetInWeb = (in.flags[foundTargetSlot] & CrowdState.IN_COBWEB) != 0;
                targetAllWeb = (in.flags[foundTargetSlot] & CrowdState.ALL_IN_COBWEB) != 0;
            }
        }
        double targetX = aware ? foundTargetX : wanderActor ? out.targetX[actor] : in.targetX[actor];
        double targetY = aware ? foundTargetY : wanderActor ? out.targetY[actor] : in.targetY[actor];
        double targetZ = aware ? foundTargetZ : wanderActor ? out.targetZ[actor] : in.targetZ[actor];

        if (!aware && !wanderActor && guard) {

            double own = (in.entityId[actor] * GOLDEN_ANGLE) % (Math.PI * 2.0);
            double radius = 3.0 + Math.floorMod(in.entityId[actor], 3) * 1.5;
            double stationX = in.x[guarded] + Math.cos(own) * radius, stationZ = in.z[guarded] + Math.sin(own) * radius;
            boolean there = distanceSquared(in.x[actor], in.z[actor], stationX, stationZ) <= GUARD_AT * GUARD_AT;
            targetX = there ? in.x[actor] : stationX;
            targetY = in.y[guarded];
            targetZ = there ? in.z[actor] : stationZ;
            if (there) out.desiredYaw[actor] = (float) Math.toDegrees(Math.atan2(-Math.cos(own), Math.sin(own)));
        } else if (!aware && !wanderActor && leader >= 0) {
            double toLeader = distanceSquared(in.x[actor], in.z[actor], in.x[leader], in.z[leader]);
            if (toLeader < REGROUP_HEARD * REGROUP_HEARD) {
                double beyond = (in.habits[actor] & Habits.GUARD) != 0 ? GUARD_BEYOND : REGROUP_BEYOND;
                boolean near = toLeader <= beyond * beyond;
                targetX = near ? in.x[actor] : in.x[leader];
                targetY = near ? in.y[actor] : in.y[leader];
                targetZ = near ? in.z[actor] : in.z[leader];
            }
        }

        if (!aware && !wanderActor && distanceSquared(in.x[actor], in.z[actor], targetX, targetZ) > 0.25) {
            out.desiredYaw[actor] = (float) Math.toDegrees(
                    Math.atan2(in.x[actor] - targetX, targetZ - in.z[actor]));
        }
        if (hasCombatTarget) {
            out.combatTargetSlot[actor] = foundTargetSlot;
            out.combatTargetPlayerId[actor] = foundTargetPlayerId;
        }
        if (in.pathTicks[actor] > 0 && !drawing && !retreating && (apart > reach + 1.5 || !hasCombatTarget)) {
            double pAimX = in.pathGoalX[actor] - in.x[actor];
            double pAimY = in.pathGoalY[actor] - in.y[actor];
            double pAimZ = in.pathGoalZ[actor] - in.z[actor];
            double pFlat = Math.hypot(pAimX, pAimZ);
            if (pFlat > 0.15) {
                out.desiredYaw[actor] = (float) Math.toDegrees(Math.atan2(-pAimX, pAimZ));
                out.desiredPitch[actor] = clamp((float) -Math.toDegrees(Math.atan2(pAimY, pFlat)), -45.0f, 45.0f);
            }
        } else if (aware) {
            double webAimShift = (targetInWeb && !targetAllWeb) ? 0.25 : 0.0;
            double aimX = (targetX + webExpX * webAimShift) - in.x[actor];
            double aimY = targetY + 1.1 - (in.y[actor] + 1.62);
            double aimZ = (targetZ + webExpZ * webAimShift) - in.z[actor];
            double horizontalAim = Math.sqrt(aimX * aimX + aimZ * aimZ);
            if (horizontalAim > 1.0e-6) {
                out.desiredYaw[actor] = (float) Math.toDegrees(Math.atan2(-aimX, aimZ));
                out.desiredPitch[actor] = (float) -Math.toDegrees(Math.atan2(aimY, horizontalAim));
            }
        } else if (wanderActor && out.wanderLookTicks[actor] <= 0) {
            double lookX = targetX - in.x[actor];
            double lookZ = targetZ - in.z[actor];
            if (lookX * lookX + lookZ * lookZ > 0.04) {
                out.desiredYaw[actor] = (float) Math.toDegrees(Math.atan2(-lookX, lookZ));
                out.desiredPitch[actor] = 0.0f;
            }
        }

        if (blockingCart) {
            double aimX = nearCartX - in.x[actor];
            double aimY = nearCartY + 0.3 - (in.y[actor] + 1.62);
            double aimZ = nearCartZ - in.z[actor];
            double flat = Math.hypot(aimX, aimZ);
            if (flat > 1.0e-4) out.desiredYaw[actor] = (float) Math.toDegrees(Math.atan2(-aimX, aimZ));
            out.desiredPitch[actor] = (float) -Math.toDegrees(Math.atan2(aimY, Math.max(1.0e-4, flat)));
        } else if (blockingMace) {
            double aimX = diverX - in.x[actor];
            double aimY = diverY + 1.0 - (in.y[actor] + 1.62);
            double aimZ = diverZ - in.z[actor];
            double flat = Math.hypot(aimX, aimZ);
            if (flat > 1.0e-4) out.desiredYaw[actor] = (float) Math.toDegrees(Math.atan2(-aimX, aimZ));
            out.desiredPitch[actor] = (float) -Math.toDegrees(Math.atan2(aimY, Math.max(1.0e-4, flat)));
        } else if (in.digTimer[actor] > 0) {
            double aimX = in.digX[actor] + 0.5 - in.x[actor];
            double aimY = in.digY[actor] + 0.5 - (in.y[actor] + 1.62);
            double aimZ = in.digZ[actor] + 0.5 - in.z[actor];
            double flat = Math.hypot(aimX, aimZ);
            if (flat > 1.0e-4) out.desiredYaw[actor] = (float) Math.toDegrees(Math.atan2(-aimX, aimZ));
            out.desiredPitch[actor] = (float) -Math.toDegrees(Math.atan2(aimY, Math.max(1.0e-4, flat)));
        } else if (in.pillarTimer[actor] > 0) {
            out.desiredPitch[actor] = 86.0f;
        } else if (crystalling) {
            double aimX = out.crystalX[actor] - in.x[actor];
            double aimY = out.crystalY[actor] + 0.5 - (in.y[actor] + 1.62);
            double aimZ = out.crystalZ[actor] - in.z[actor];
            double flat = Math.hypot(aimX, aimZ);
            if (flat > 1.0e-4) out.desiredYaw[actor] = (float) Math.toDegrees(Math.atan2(-aimX, aimZ));
            out.desiredPitch[actor] = (float) -Math.toDegrees(Math.atan2(aimY, Math.max(1.0e-4, flat)));
        } else if (cartDrawingBow) {
            double aimX = out.cartX[actor] - in.x[actor];
            double aimY = out.cartY[actor] + 2.4 - (in.y[actor] + 1.62);
            double aimZ = out.cartZ[actor] - in.z[actor];
            double flat = Math.hypot(aimX, aimZ);
            if (flat > 1.0e-4) out.desiredYaw[actor] = (float) Math.toDegrees(Math.atan2(-aimX, aimZ));
            out.desiredPitch[actor] = (float) -Math.toDegrees(Math.atan2(aimY, Math.max(1.0e-4, flat)));
        } else if (carting) {
            double aimX = out.cartX[actor] - in.x[actor];
            double aimY = out.cartY[actor] + 0.25 - (in.y[actor] + 1.62);
            double aimZ = out.cartZ[actor] - in.z[actor];
            double flat = Math.hypot(aimX, aimZ);
            if (flat > 1.0e-4) out.desiredYaw[actor] = (float) Math.toDegrees(Math.atan2(-aimX, aimZ));
            out.desiredPitch[actor] = (float) -Math.toDegrees(Math.atan2(aimY, Math.max(1.0e-4, flat)));
        } else if (justThrewPearl) {
            double aimX = out.pearlX[actor] - in.x[actor];
            double aimY = out.pearlY[actor] - (in.y[actor] + 1.62);
            double aimZ = out.pearlZ[actor] - in.z[actor];
            double flat = Math.hypot(aimX, aimZ);
            if (flat > 1.0e-4) out.desiredYaw[actor] = (float) Math.toDegrees(Math.atan2(-aimX, aimZ));
            out.desiredPitch[actor] = clamp((float) -Math.toDegrees(Math.atan2(aimY, Math.max(1.0e-4, flat))) - 18.0f, -65.0f, 45.0f);
        } else if (windLaunching) {
            out.desiredPitch[actor] = 82.0f;
        } else if (potting || buffing) {
            out.desiredPitch[actor] = 74.0f;
        } else if ((in.flags[actor] & CrowdState.GROUNDED) == 0 && in.vy[actor] < -0.35f
                && findItemKind(in, actor, ItemKinds.BUCKET) >= 0) {
            out.desiredPitch[actor] = 86.0f;
        }

        float targetYaw = out.desiredYaw[actor];
        float targetPitch = out.desiredPitch[actor];
        int aimStyle = GenomeTraits.trait(personality, GenomeTraits.AIM_STYLE);
        float omega = GenomeTraits.aimOmega(aimStyle) * (float) headTracking;

        integrateSpring(in.yaw[actor], in.yawVelocity[actor],
                CrowdState.wrapDegrees(targetYaw), omega, dt,
                out.yaw, out.yawVelocity, actor, true);
        integrateSpring(in.pitch[actor], in.pitchVelocity[actor],
                clamp(targetPitch, -89.0f, 89.0f), omega, dt,
                out.pitch, out.pitchVelocity, actor, false);

        double dx = targetX - in.x[actor];
        double dz = targetZ - in.z[actor];
        double distance = Math.sqrt(dx * dx + dz * dz);
        double moveX = 0.0;
        double moveZ = 0.0;
        CollisionWorldCache collision = collisionFor(in, actor, collisionWorlds);
        boolean spacingBackpedal = false;
        if (distance > 0.05) {
            double speed;
            if (gapToHeal) {
                speed = -WALK_SPEED * movementSpeed;
                out.flags[actor] &= ~CrowdState.SPRINTING;
            } else if (healing && !noSlowdown) {

                speed = aware ? -ITEM_USE_SPEED * movementSpeed : 0.0;
                out.flags[actor] &= ~CrowdState.SPRINTING;
            } else if (retreating && (healing || potting)) {
                speed = -WALK_SPEED * movementSpeed;
                out.flags[actor] &= ~CrowdState.SPRINTING;
            } else if (retreating) {
                speed = distance > 6.5 ? -WALK_SPEED * movementSpeed : 0.0;
                out.flags[actor] &= ~CrowdState.SPRINTING;
            } else if (noticing) {
                speed = 0.0;
                out.flags[actor] &= ~CrowdState.SPRINTING;
            } else if (hunting) {
                speed = SPRINT_SPEED * movementSpeed;
                out.flags[actor] |= CrowdState.SPRINTING;
            } else if (!hasCombatTarget) {
                if (wanderActor && distance > 6.0 && in.wanderPauseTicks[actor] <= 0
                        && (in.flags[actor] & CrowdState.CROUCHING) == 0) {
                    out.flags[actor] |= CrowdState.SPRINTING;
                }
                speed = (wanderActor
                        ? ((in.flags[actor] & CrowdState.CROUCHING) != 0 ? 1.295
                        : (out.flags[actor] & CrowdState.SPRINTING) != 0 ? SPRINT_SPEED : WALK_SPEED)
                        : distance > 4.0 ? SPRINT_SPEED : WALK_SPEED) * movementSpeed;
                if (!wanderActor && distance > 4.0) out.flags[actor] |= CrowdState.SPRINTING;
                if (wanderActor && in.wanderPauseTicks[actor] > 0) speed = 0.0;
            } else {

                double ringJitter = (((in.entityId[actor] * 0x9E3779B9 + (int) (tick / 35L) * 0x85EBCA6B) >>> 24) / 255.0 - 0.5) * 0.45;
                double closeTo = Math.max(0.9, (pressing || targetBusy ? Math.min(1.6, reach - 0.9) : reach - 0.5) + ringJitter);
                boolean justHit = out.attackCooldownPeriod[actor] > 2
                        && in.attackCooldown[actor] >= out.attackCooldownPeriod[actor];
                boolean sTapWindow = justHit && distance <= reach + 0.5 && !flankingShield;
                boolean spacingJab = !sTapWindow && !pressing && !targetIsBlocking && !flankingShield
                        && out.attackCooldown[actor] > 4 && distance <= reach - 0.15 && distance >= 1.1;
                if (shieldingArrows && !noSlowdown) {
                    speed = 2.2;
                    out.flags[actor] &= ~CrowdState.SPRINTING;
                } else if (sTapWindow) {
                    // 1-tick W-Tap / S-Tap sprint reset without snapping velocity backward.
                    speed = in.speedTicks[actor] > 0 ? 0.0 : WALK_SPEED * 0.35;
                    out.flags[actor] &= ~CrowdState.SPRINTING;
                } else if (spacingJab && SkillTier.knows(in, actor, SkillTier.Discipline.SWORD, SkillTier.LT4)) {
                    // Gentle S-Hold spacing only when inside reach on early cooldown.
                    speed = -WALK_SPEED * 0.45;
                    spacingBackpedal = true;
                    out.flags[actor] &= ~CrowdState.SPRINTING;
                } else if (distance > closeTo) {
                    speed = SPRINT_SPEED;
                    out.flags[actor] |= CrowdState.SPRINTING;
                } else {
                    speed = distance < 1.5 + ringJitter * 0.4 ? -1.4 : 0.0;
                    out.flags[actor] &= ~CrowdState.SPRINTING;
                }
                speed *= movementSpeed;
            }
            moveX = dx / distance * speed;
            moveZ = dz / distance * speed;
            if (sharpFighting && hasCombatTarget && foundTargetPlayerId >= 0 && !retreating && !toCover
                    && (!healing || noSlowdown)) {

                double lead = distance > reach + 1.0 ? Math.min(MAX_LEAD_TICKS, distance / 0.28) : 0.0;
                double aheadX = targetX + targetVx * lead, aheadZ = targetZ + targetVz * lead;
                double goalX = aheadX, goalZ = aheadZ;
                boolean circling = false;
                boolean exposedWebSide = targetInWeb && !targetAllWeb && Math.hypot(webExpX, webExpZ) > 0.1;
                if (exposedWebSide) {
                    double standDist = Math.max(1.45, Math.min(2.25, reach - 0.45));
                    double spotX = targetX + webExpX * standDist;
                    double spotZ = targetZ + webExpZ * standDist;
                    if (collision != null && TerrainCollision.collidesBox(collision, spotX, targetY, spotZ)) {
                        spotX = targetX + webExpX * 1.15;
                        spotZ = targetZ + webExpZ * 1.15;
                    }
                    double sideDot = (in.x[actor] - targetX) * webExpX + (in.z[actor] - targetZ) * webExpZ;
                    if (sideDot < -0.15 && distance < 4.5) {
                        double tanX = -webExpZ, tanZ = webExpX;
                        double sign = ((in.x[actor] - targetX) * tanX + (in.z[actor] - targetZ) * tanZ) >= 0.0 ? 1.0 : -1.0;
                        goalX = targetX + webExpX * 0.65 + tanX * sign * 1.75;
                        goalZ = targetZ + webExpZ * 0.65 + tanZ * sign * 1.75;
                    } else {
                        goalX = spotX;
                        goalZ = spotZ;
                    }
                    circling = true;
                } else if (distance <= SURROUND_FROM) {

                    double bearing = Math.atan2(in.z[actor] - targetZ, in.x[actor] - targetX);
                    double own = (in.entityId[actor] * GOLDEN_ANGLE) % (Math.PI * 2.0);
                    double turn = Math.IEEEremainder(own - bearing, Math.PI * 2.0);
                    if (Math.abs(turn) > 0.35) {
                        double step = bearing + Math.max(-0.8, Math.min(0.8, turn));
                        goalX = aheadX + Math.cos(step) * reach * 0.8;
                        goalZ = aheadZ + Math.sin(step) * reach * 0.8;
                        circling = true;
                    }
                } else if (chaseSpread && distance < 80.0 && in.alliesNear[actor] >= SPREAD_MIN_ALLIES) {

                    double bx = in.x[actor] - targetX, bz = in.z[actor] - targetZ;
                    double[] lane = ChaseSpread.offset(in.entityId[actor], bx / distance, bz / distance, distance);
                    goalX = aheadX + lane[0];
                    goalZ = aheadZ + lane[1];
                    circling = lane[0] != 0.0 || lane[1] != 0.0;
                }
                double goalDx = goalX - in.x[actor], goalDz = goalZ - in.z[actor];
                double away = Math.sqrt(goalDx * goalDx + goalDz * goalDz);
                if (away > 0.4 && (circling || lead > 0.0)) {
                    double pace = Math.max(Math.abs(speed), 4.3 * movementSpeed);
                    moveX = goalDx / away * pace;
                    moveZ = goalDz / away * pace;
                }

                if (!targetBusy && SkillTier.knows(in, actor, SkillTier.Discipline.SWORD, SkillTier.LT3)
                        && (out.attackCooldown[actor] > SPACE_COOLDOWN && distance < SPACE_OUT
                        && watchingCharge(in, actor, players) >= SWING_READY
                        || out.attackCooldown[actor] > SKIP_BACK_COOLDOWN && distance < reach
                        && Math.floorMod(in.entityId[actor] + in.swings[actor], 3) == 0)) {
                    moveX = -dx / distance * 4.3 * movementSpeed;
                    moveZ = -dz / distance * 4.3 * movementSpeed;
                    out.flags[actor] &= ~CrowdState.SPRINTING;
                }
            }
            if (retreating && !healing && leader >= 0) {

                double leaderX = in.x[leader] - in.x[actor], leaderZ = in.z[leader] - in.z[actor];
                double leaderAway = Math.sqrt(leaderX * leaderX + leaderZ * leaderZ);
                if (leaderAway > REGROUP_BEYOND && leaderX * dx + leaderZ * dz < 0.0) {
                    moveX = leaderX / leaderAway * 4.3 * movementSpeed;
                    moveZ = leaderZ / leaderAway * 4.3 * movementSpeed;
                }
            }
            if (toCover) {
                moveX = Math.cos(out.coverHeading[actor]) * 4.3 * movementSpeed;
                moveZ = Math.sin(out.coverHeading[actor]) * 4.3 * movementSpeed;
            }
            if (hasCombatTarget && !healing && !retreating) {
                double lateralX = -dz / distance, lateralZ = dx / distance;
                if (distance < reach + 0.3) {

                    int read = foundTargetPlayerId < 0 ? 0 : TacticRules.readStrafe(in, out, actor,
                            targetVx * lateralX + targetVz * lateralZ);
                    int strafeTicks = in.strafeTicks[actor] + 1;
                    byte strafeSide = in.strafeSide[actor];
                    if (strafeSide == 0) {
                        strafeSide = (byte) ((in.entityId[actor] & 1) == 0 ? 1 : -1);
                    }
                    if (read != 0) {
                        strafeSide = (byte) read;
                        strafeTicks = 0;

                    } else if (strafeTicks >= 9 + Math.floorMod(
                            (in.entityId[actor] * 7L + (tick - strafeTicks) * 13L) ^ nextRandom(out, actor), 15L)) {
                        strafeTicks = 0;
                        int flipRoll = Math.floorMod(nextRandom(out, actor), 10);
                        strafeSide = (byte) (flipRoll == 0 ? 0 : flipRoll <= 8 ? -strafeSide : strafeSide);
                    }
                    out.strafeTicks[actor] = strafeTicks;
                    out.strafeSide[actor] = strafeSide;
                    double strafeJitter = ((nextRandom(out, actor) & 0xff) / 255.0 - 0.5) * 0.35;
                    double strafePower = Math.max(0.45, 0.7 + GenomeTraits.trait(personality, GenomeTraits.STRAFE_BIAS) * (1.0 / 255.0) + strafeJitter);
                    if (flankingShield) strafePower = Math.max(strafePower, 2.4);
                    moveX += lateralX * strafeSide * strafePower;
                    moveZ += lateralZ * strafeSide * strafePower;
                } else if (flankingShield && distance < reach + 2.2) {
                    byte flankSide = out.strafeSide[actor] != 0 ? out.strafeSide[actor]
                            : (byte) ((in.entityId[actor] & 1) == 0 ? -1 : 1);
                    moveX += lateralX * flankSide * 2.6;
                    moveZ += lateralZ * flankSide * 2.6;
                } else if (distance < FLANK_FROM && !pressing
                        && GenomeTraits.trait(personality, GenomeTraits.SQUAD_DISCIPLINE) >= 128) {

                    int side = (in.entityId[actor] & 1) == 0 ? -1 : 1;
                    moveX += lateralX * side * 2.0;
                    moveZ += lateralZ * side * 2.0;
                }

                double pace = Math.sqrt(moveX * moveX + moveZ * moveZ);
                double fastest = Math.max(Math.abs(speed),
                        ((out.flags[actor] & CrowdState.SPRINTING) != 0 ? 5.6 : 4.3) * movementSpeed);
                if (pace > fastest) {
                    moveX *= fastest / pace;
                    moveZ *= fastest / pace;
                }
            }
        }

        boolean duelling = sharpFighting && hasCombatTarget && foundTargetPlayerId >= 0 && !retreating && !toCover
                && !carting && !potting && (!healing || noSlowdown);
        if (duelling && !drawing && distance > WEAVE_FROM && watched(in, actor, players)
                && SkillTier.knows(in, actor, SkillTier.Discipline.SWORD, SkillTier.LT3)) {
            long weavePeriod = 13L + Math.floorMod(in.entityId[actor] * 31L + personality, 11L);
            double side = ((tick + in.entityId[actor] * 17L) / weavePeriod & 1L) == 0L ? 1.0 : -1.0;
            double speedMod = 0.8 + ((Math.floorMod(in.entityId[actor] * 13L + tick / 23L, 5L)) * 0.1);
            moveX += -dz / distance * side * WEAVE_SPEED * speedMod;
            moveZ += dx / distance * side * WEAVE_SPEED * speedMod;
        }
        if (drawing) {
            long bowPeriod = 10L + Math.floorMod(in.entityId[actor] * 19L, 9L);
            double side = ((tick + in.entityId[actor] * 13L) / bowPeriod & 1L) == 0L ? 1.0 : -1.0;
            moveX = distance > 0.05 ? -dz / distance * side * 3.0 : 0.0;
            moveZ = distance > 0.05 ? dx / distance * side * 3.0 : 0.0;
            out.flags[actor] &= ~CrowdState.SPRINTING;
        }

        if (out.commandedBy[actor] > 0 && hasCombatTarget && !retreating && !healing && !potting
                && distance > FLANKING_FROM && out.commandedBy[actor] - 1 < activeCount) {
            int over = out.commandedBy[actor] - 1;
            double side = (Math.floorMod(actor, 7) - 3) * FLANKING_STEP;
            double backX = in.x[over] - targetX, backZ = in.z[over] - targetZ;
            double back = Math.sqrt(backX * backX + backZ * backZ);
            double pace = Math.sqrt(moveX * moveX + moveZ * moveZ);
            if (back > 1.0e-3 && pace > 0.5) {
                double radius = Math.min(FLANKING_RADIUS, distance * 0.8) / back;
                double cos = Math.cos(side), sin = Math.sin(side);
                double goalX = targetX + (backX * cos - backZ * sin) * radius - in.x[actor];
                double goalZ = targetZ + (backX * sin + backZ * cos) * radius - in.z[actor];
                double away = Math.sqrt(goalX * goalX + goalZ * goalZ);
                if (away > 1.0) {
                    moveX = goalX / away * pace;
                    moveZ = goalZ / away * pace;
                }
            }
        }

        if (regearing) {
            if (atStation) {
                double toX = regearX - in.x[actor], toZ = regearZ - in.z[actor];
                double gap = Math.sqrt(toX * toX + toZ * toZ);

                moveX = gap <= REGEAR_NEAR * 0.8 ? 0.0 : toX / gap * 5.6 * movementSpeed;
                moveZ = gap <= REGEAR_NEAR * 0.8 ? 0.0 : toZ / gap * 5.6 * movementSpeed;
            } else if (aware && apart < RegearRules.CLEAR_DIST) {

                double awayX = in.x[actor] - foundTargetX, awayZ = in.z[actor] - foundTargetZ;
                double gap = Math.max(0.001, Math.sqrt(awayX * awayX + awayZ * awayZ));
                moveX = awayX / gap * 5.6 * movementSpeed;
                moveZ = awayZ / gap * 5.6 * movementSpeed;
            } else {
                moveX = 0.0;
                moveZ = 0.0;
            }
        }

        if (feinting && hasCombatTarget) {

            double awayX = in.x[actor] - foundTargetX, awayZ = in.z[actor] - foundTargetZ;
            double gap = Math.max(0.001, Math.sqrt(awayX * awayX + awayZ * awayZ));
            moveX = awayX / gap * 4.3 * movementSpeed;
            moveZ = awayZ / gap * 4.3 * movementSpeed;
            out.flags[actor] &= ~CrowdState.SPRINTING;
        }

        if (carting) {
            double fromX = in.x[actor] - out.cartX[actor], fromZ = in.z[actor] - out.cartZ[actor];
            double gap = Math.sqrt(fromX * fromX + fromZ * fromZ);
            int placeDoneAge = wraithCartActor ? HT_CART_PLACE_DONE_AGE : CART_PLACE_DONE_AGE;
            if (cartAge < placeDoneAge) {
                boolean stepCloser = gap > 3.3;
                moveX = stepCloser && gap > 1.0e-6 ? -fromX / gap * WALK_SPEED * movementSpeed : 0.0;
                moveZ = stepCloser && gap > 1.0e-6 ? -fromZ / gap * WALK_SPEED * movementSpeed : 0.0;
            } else {
                boolean clear = gap >= CART_CLEAR;
                moveX = clear || gap < 1.0e-6 ? 0.0 : fromX / gap * 5.6 * movementSpeed;
                moveZ = clear || gap < 1.0e-6 ? 0.0 : fromZ / gap * 5.6 * movementSpeed;
            }
        }

        separation(actor, in, activeCount);
        double separationX = separationResultX;
        double separationZ = separationResultZ;
        moveX += separationX * 1.7;
        moveZ += separationZ * 1.7;
        double moveLength = Math.sqrt(moveX * moveX + moveZ * moveZ);
        double topSpeed = ((out.flags[actor] & CrowdState.SPRINTING) != 0 ? SPRINT_SPEED : WALK_SPEED) * movementSpeed;
        if (moveLength > topSpeed) {
            moveX = moveX / moveLength * topSpeed;
            moveZ = moveZ / moveLength * topSpeed;
        }

        moveX += separationCoreX * CORE_PUSH;
        moveZ += separationCoreZ * CORE_PUSH;

        if (pvpActor) {
            out.flags[actor] &= ~CrowdState.CROUCHING;
        }
        if (!noSlowdown && (in.habits[actor] & Habits.SNEAK) != 0 && aware && !retreating && !healing
                && distance > SNEAK_WITHIN
                && !(foundTargetPlayerId >= 0 && perception.swarming(players, foundTargetPlayerId))) {
            out.flags[actor] |= CrowdState.CROUCHING;
            out.flags[actor] &= ~CrowdState.SPRINTING;
            double pace = Math.sqrt(moveX * moveX + moveZ * moveZ);
            if (pace > SNEAK_SPEED) {
                moveX *= SNEAK_SPEED / pace;
                moveZ *= SNEAK_SPEED / pace;
            }
        }

        if (!noSlowdown && pvpActor && out.itemUseState[actor] != 0) {
            out.flags[actor] &= ~CrowdState.SPRINTING;
            double pace = Math.sqrt(moveX * moveX + moveZ * moveZ);
            double slow = ITEM_USE_SPEED * movementSpeed;
            if (pace > slow) {
                moveX *= slow / pace;
                moveZ *= slow / pace;
            }
        }
        if ((in.flags[actor] & CrowdState.IN_COBWEB) != 0) {
            out.flags[actor] &= ~CrowdState.SPRINTING;
            moveX *= 0.25;
            moveZ *= 0.25;
        }
        double rawMoveLen = Math.hypot(moveX, moveZ);
        if (rawMoveLen > 1.0e-5) {
            double yawRad = Math.toRadians(out.yaw[actor]);
            double fwdX = -Math.sin(yawRad);
            double fwdZ = Math.cos(yawRad);
            double rightX = -fwdZ;
            double rightZ = fwdX;
            double forward = moveX * fwdX + moveZ * fwdZ;
            double right = moveX * rightX + moveZ * rightZ;
            if (forward <= 0.0 || forward / rawMoveLen < 0.55) {
                out.flags[actor] &= ~CrowdState.SPRINTING;
            }
            boolean webSlow = (in.flags[actor] & CrowdState.IN_COBWEB) != 0;
            double webScale = webSlow ? 0.25 : 1.0;
            double maxForward = ((out.flags[actor] & CrowdState.SPRINTING) != 0 ? SPRINT_SPEED : WALK_SPEED)
                    * movementSpeed * webScale;
            double maxSide = WALK_SPEED * 0.72 * movementSpeed * webScale;
            double maxBack = WALK_SPEED * 0.65 * movementSpeed * webScale;
            double maxAxial = forward >= 0.0 ? maxForward : maxBack;
            double norm = Math.hypot(forward / Math.max(0.01, maxAxial), right / Math.max(0.01, maxSide));
            if (norm > 1.0) {
                forward /= norm;
                right /= norm;
            }
            moveX = fwdX * forward + rightX * right;
            moveZ = fwdZ * forward + rightZ * right;
        }

        boolean redirected = false;
        boolean pathJump = false;
        double wanted = Math.sqrt(moveX * moveX + moveZ * moveZ);
        int pathTicks = in.pathTicks[actor];
        if (pathTicks > 0) {
            double wdx = in.pathGoalX[actor] - in.x[actor];
            double wdz = in.pathGoalZ[actor] - in.z[actor];
            if (in.stuckTicks[actor] >= 4
                    || (wdx * wdx + wdz * wdz < 0.42 && Math.abs(in.pathGoalY[actor] - in.y[actor]) <= 1.25)) {
                pathTicks = 0;
            } else {
                pathTicks--;
            }
        } else if (pathTicks < 0) {
            pathTicks++;
        }
        out.pathTicks[actor] = (byte) pathTicks;

        int drop = aware && !targetOverVoid && foundTargetY < in.y[actor] - 2.0 && in.health[actor] > 10.0f
                ? Footing.CHASE_DROP : Footing.SAFE_DROP;
        if (collision != null && wanted > 0.1 && in.knockbackTicks[actor] == 0) {
            if (pathTicks > 0 && Footing.dropsIntoVoid(collision, floorBlock(in.pathGoalX[actor]),
                    floorBlock(in.pathGoalY[actor]), floorBlock(in.pathGoalZ[actor]))) {
                pathTicks = 0;
                out.pathTicks[actor] = 0;
            }
            if (pathTicks > 0 && !drawing && !retreating && !spacingBackpedal) {
                double wx = in.pathGoalX[actor] - in.x[actor];
                double wz = in.pathGoalZ[actor] - in.z[actor];
                double wLen = Math.hypot(wx, wz);
                if (wLen > 1.0e-4) {
                    double px = wx / wLen * wanted + separationX * 0.75;
                    double pz = wz / wLen * wanted + separationZ * 0.75;
                    double pLen = Math.hypot(px, pz);
                    if (pLen > 1.0e-4) {
                        moveX = px / pLen * wanted;
                        moveZ = pz / pLen * wanted;
                    }
                    if (apart > reach + 1.5 || !hasCombatTarget) {
                        if (out.itemUseState[actor] == 0 || noSlowdown) out.flags[actor] |= CrowdState.SPRINTING;
                        else out.flags[actor] &= ~CrowdState.SPRINTING;
                    }
                    if (!noSlowdown && pvpActor && out.itemUseState[actor] != 0) {
                        double slow = ITEM_USE_SPEED * movementSpeed;
                        double pPace = Math.hypot(moveX, moveZ);
                        if (pPace > slow) {
                            moveX *= slow / pPace;
                            moveZ *= slow / pPace;
                        }
                    }
                    if ((in.flags[actor] & CrowdState.GROUNDED) != 0 && in.pathGoalY[actor] > in.y[actor] + 0.35
                            && wLen <= 1.6) {
                        pathJump = true;
                    }
                }
            } else if (!spacingBackpedal && ((in.flags[actor] & CrowdState.GROUNDED) != 0 || in.stuckTicks[actor] >= 3)) {
                double dirX = moveX / wanted, dirZ = moveZ / wanted;
                boolean wallAhead = Footing.isWallAhead(collision, in.x[actor], in.y[actor], in.z[actor], dirX, dirZ);
                boolean pitAhead = !Footing.safe(collision, in.x[actor], in.y[actor], in.z[actor],
                        dirX, dirZ, 1.05, aware, Math.min(2, drop));
                double turn = Footing.detour(collision, in.x[actor], in.y[actor], in.z[actor],
                        dirX, dirZ, aware, drop);
                boolean needsPath = pathTicks == 0 && (wallAhead || pitAhead || Double.isNaN(turn) || Math.abs(turn) > 0.65
                        || in.stuckTicks[actor] >= 2
                        || (aware && Math.abs(foundTargetY - in.y[actor]) > 1.5 && turn != 0.0));
                boolean pathFound = false;
                if (needsPath && !drawing && !retreating) {
                    double navWebShift = (targetInWeb && !targetAllWeb && Math.hypot(webExpX, webExpZ) > 0.1) ? 1.8 : 0.0;
                    double navGoalX = hasCombatTarget && !toCover && !feinting && !regearing && !carting
                            ? foundTargetX + webExpX * navWebShift : (regearing && atStation ? regearX : in.x[actor] + dirX * 14.0);
                    double navGoalY = hasCombatTarget && !toCover && !feinting && !regearing && !carting
                            ? foundTargetY : in.y[actor];
                    double navGoalZ = hasCombatTarget && !toCover && !feinting && !regearing && !carting
                            ? foundTargetZ + webExpZ * navWebShift : (regearing && atStation ? regearZ : in.z[actor] + dirZ * 14.0);
                    double[] wp = new double[4];
                    if (LocalPathfinder.findNextStep(collision, in.x[actor], in.y[actor], in.z[actor],
                            navGoalX, navGoalY, navGoalZ, aware, drop, wp)) {
                        boolean jumpGap = wp[3] > 0.5;
                        out.pathGoalX[actor] = (float) wp[0];
                        out.pathGoalY[actor] = (float) wp[1];
                        out.pathGoalZ[actor] = (float) wp[2];
                        out.pathTicks[actor] = (byte) (jumpGap ? 24 : 20);
                        double wx = wp[0] - in.x[actor], wz = wp[2] - in.z[actor];
                        double wLen = Math.hypot(wx, wz);
                        if (wLen > 1.0e-4) {
                            moveX = wx / wLen * wanted;
                            moveZ = wz / wLen * wanted;
                            if (apart > reach + 1.5 || !hasCombatTarget || jumpGap) out.flags[actor] |= CrowdState.SPRINTING;
                            if (jumpGap) pathJump = true;
                        }
                        pathFound = true;
                    } else {
                        out.pathTicks[actor] = -8;
                    }
                }
                if (!pathFound) {
                    if (Double.isNaN(turn)) {
                        moveX = moveZ = 0.0;
                        redirected = true;
                    } else if (turn != 0.0) {
                        double cos = Math.cos(turn), sin = Math.sin(turn);
                        double turnedX = moveX * cos - moveZ * sin;
                        moveZ = moveX * sin + moveZ * cos;
                        moveX = turnedX;
                        redirected = true;
                    }
                }
            }
            if (redirected && moveX == 0.0 && moveZ == 0.0) out.flags[actor] &= ~CrowdState.SPRINTING;
            if (redirected && wanderActor && !aware) out.wanderDecisionTicks[actor] = 0;
        }

        if (pearlLanded) {
            if (collision != null && TerrainCollision.hasSupport(collision, out.x[actor], out.y[actor], out.z[actor])) {
                out.flags[actor] |= CrowdState.GROUNDED;
            } else {
                out.flags[actor] &= ~CrowdState.GROUNDED;
            }
            out.stuckTicks[actor] = 0;
            out.pathTicks[actor] = 0;
        } else if (collision != null && collision.chunk(floorBlock(in.x[actor]) >> 4, floorBlock(in.z[actor]) >> 4) == null) {
            out.fallDistance[actor] = 0.0f;
            out.stuckTicks[actor] = 0;
        } else if (in.knockbackTicks[actor] > 0) {
            double inputLength = Math.sqrt(moveX * moveX + moveZ * moveZ);
            double inputX = inputLength > 1.0e-6 && movementSpeed > 0.0 ? moveX / inputLength : 0.0;
            double inputZ = inputLength > 1.0e-6 && movementSpeed > 0.0 ? moveZ / inputLength : 0.0;
            fly(collision, in, out, actor, inputX, inputZ, kept);
            out.stuckTicks[actor] = 0;
        } else {

            boolean groundedBefore = (in.flags[actor] & CrowdState.GROUNDED) != 0;
            boolean axisStalled = (Math.abs(moveX) > 0.4 && Math.abs(in.vx[actor]) < 0.15f)
                    || (Math.abs(moveZ) > 0.4 && Math.abs(in.vz[actor]) < 0.15f);
            boolean climbingJump = !groundedBefore && wanted > 0.4
                    && (pathJump || axisStalled
                    || shouldJumpAhead(collision, in.x[actor], in.y[actor], in.z[actor], (float) moveX, (float) moveZ)
                    || shouldJumpAhead(collision, in.x[actor], Math.floor(in.y[actor]), in.z[actor], (float) moveX, (float) moveZ));
            boolean sharpTurn = groundedBefore && in.pathTicks[actor] > 0 && !pathJump
                    && Math.abs(CrowdState.wrapDegrees(out.desiredYaw[actor] - out.yaw[actor])) > 38.0f;
            if (sharpTurn) {
                out.flags[actor] &= ~CrowdState.SPRINTING;
                moveX *= 0.80;
                moveZ *= 0.80;
            }
            float alpha = (redirected && moveX == 0.0 && moveZ == 0.0) ? 0.75f
                    : climbingJump ? 0.85f
                    : groundedBefore ? (float) (1.0 - Math.exp(-11.0 * dt))
                    : (float) (1.0 - Math.exp(-3.0 * dt));
            float desiredVx = in.vx[actor] + ((float) moveX - in.vx[actor]) * alpha;
            float desiredVz = in.vz[actor] + ((float) moveZ - in.vz[actor]) * alpha;
            boolean nearVoid = (in.flags[actor] & CrowdState.GROUNDED) != 0 && collision != null
                    && Footing.nearTrapOrDropEdge(collision, in.x[actor], in.y[actor], in.z[actor], drop);
            boolean hazardMove = false;
            if (nearVoid && !pathJump) {
                int fy = floorBlock(in.y[actor] + 0.1);
                double probeX = in.x[actor] + desiredVx * Math.max(dt, 0.15);
                double probeZ = in.z[actor] + desiredVz * Math.max(dt, 0.15);
                boolean hazardX = Math.abs(desiredVx) > 0.05f
                        && Footing.isUnsafeTrapCell(collision, floorBlock(probeX), fy, floorBlock(in.z[actor]), drop);
                boolean hazardZ = Math.abs(desiredVz) > 0.05f
                        && Footing.isUnsafeTrapCell(collision, floorBlock(in.x[actor]), fy, floorBlock(probeZ), drop);
                if (hazardX) {
                    desiredVx = 0.0f;
                    hazardMove = true;
                }
                if (hazardZ) {
                    desiredVz = 0.0f;
                    hazardMove = true;
                }
                if (hazardMove || (out.pathTicks[actor] <= 0 && wanted <= 0.1)) {
                    out.flags[actor] |= CrowdState.CROUCHING;
                    out.flags[actor] &= ~CrowdState.SPRINTING;
                }
            }
            float steeringVx = desiredVx, steeringVz = desiredVz;
            boolean jumpRequested = ((in.flags[actor] & CrowdState.JUMP_REQUESTED) != 0 || pathJump) && !hazardMove;
            float jumpLookVx = Math.hypot(steeringVx, steeringVz) >= 0.4 ? steeringVx : (float) moveX;
            float jumpLookVz = Math.hypot(steeringVx, steeringVz) >= 0.4 ? steeringVz : (float) moveZ;
            if (!hazardMove && !jumpRequested && (in.flags[actor] & CrowdState.GROUNDED) != 0
                    && (out.flags[actor] & CrowdState.CROUCHING) == 0 && collision != null
                    && shouldJumpAhead(collision, in.x[actor], in.y[actor], in.z[actor], jumpLookVx, jumpLookVz)) {
                int fy = floorBlock(in.y[actor] + 0.1);
                double jLen = Math.max(0.1, Math.hypot(jumpLookVx, jumpLookVz));
                boolean landingUnsafe = Footing.isUnsafeTrapCell(collision,
                        floorBlock(in.x[actor] + jumpLookVx / jLen * 0.85), fy + 1,
                        floorBlock(in.z[actor] + jumpLookVz / jLen * 0.85), drop)
                        && Footing.isUnsafeTrapCell(collision,
                        floorBlock(in.x[actor] + jumpLookVx / jLen * 0.85), fy,
                        floorBlock(in.z[actor] + jumpLookVz / jLen * 0.85), drop);
                if (!landingUnsafe) jumpRequested = true;
            }
            TerrainCollision.move(collision, in, out, actor, desiredVx, desiredVz, dt, jumpRequested, false);

            boolean horizBlocked = (Math.abs(steeringVx) > 0.4f && out.vx[actor] == 0.0f)
                    || (Math.abs(steeringVz) > 0.4f && out.vz[actor] == 0.0f);
            double movedHoriz = Math.hypot(out.x[actor] - in.x[actor], out.z[actor] - in.z[actor]);
            boolean makingProgress = wanted <= 0.5 || (!horizBlocked && movedHoriz >= 0.04);
            out.stuckTicks[actor] = makingProgress ? 0 : (byte) Math.min(100, in.stuckTicks[actor] + 1);

            boolean canJumpLedge = horizBlocked && canJumpOverLedge(collision, out.x[actor], out.y[actor], out.z[actor],
                    steeringVx, steeringVz);
            boolean stopped = aware && horizBlocked && !canJumpLedge && out.itemUseState[actor] == 0;
            int feetX = floorBlock(out.x[actor]), feetY = floorBlock(out.y[actor]), feetZ = floorBlock(out.z[actor]);
            boolean canPillarUp = stopped && out.stuckTicks[actor] >= 10 && out.pathTicks[actor] < 0
                    && foundTargetY > in.y[actor] + 1.4 && collision != null
                    && collision.isSolid(feetX, feetY - 1, feetZ)
                    && !collision.isSolid(feetX, feetY + 2, feetZ)
                    && in.blocksUsed[actor] < allowance(in, actor, Byte.MAX_VALUE, in.blocksCarried);
            if (canPillarUp || in.pillarTimer[actor] > 0) {
                out.digTimer[actor] = 0;
                pillar(in, out, actor, collision, canPillarUp);
            } else if (!canJumpLedge) {
                dig(in, out, actor, collision, stopped, aware ? Math.sqrt((foundTargetX - in.x[actor]) * (foundTargetX - in.x[actor])
                        + (foundTargetZ - in.z[actor]) * (foundTargetZ - in.z[actor])) : 0.0);
            } else {
                out.digTimer[actor] = 0;
            }
            if (!hazardMove && (out.flags[actor] & CrowdState.CROUCHING) == 0 && (canJumpLedge || !nearVoid) && horizBlocked
                    && (out.flags[actor] & CrowdState.GROUNDED) != 0 && collision != null
                    && !TerrainCollision.collidesBox(collision, out.x[actor], out.y[actor] + 1.05, out.z[actor])) {
                out.flags[actor] |= CrowdState.JUMP_REQUESTED;
            }
            trackFall(collision, in, out, actor);
        }

        double targetApproach = 0.0;
        boolean targetAirborne = false;
        if (hasCombatTarget && distance > 1.0e-4) {
            targetApproach = -(targetVx * dx + targetVz * dz) / distance;
            if (foundTargetSlot >= 0) {
                targetAirborne = (in.flags[foundTargetSlot] & CrowdState.GROUNDED) == 0;
            } else {
                targetAirborne = targetY > in.y[actor] + 0.15 || in.seenY[actor] > foundTargetY + 0.05;
            }
        }
        long swingSeed = in.entityId[actor] * 31L + (in.swings[actor] & 0xff);
        double meleeReach = Math.min(3.0,
                CombatHitRules.effectiveMeleeReach(targetApproach, targetAirborne, swingSeed));
        boolean grounded = (out.flags[actor] & CrowdState.GROUNDED) != 0;
        boolean knocked = out.knockbackTicks[actor] > 0;

        if (in.blindnessTicks[actor] > 0 || (in.slownessTicks[actor] > 0 && in.slownessAmplifier[actor] >= 6)) {
            out.flags[actor] &= ~CrowdState.SPRINTING;
        }
        boolean nullActor = in.rank[actor] > 0;
        int styleRoll = hasCombatTarget ? Math.floorMod((in.entityId[actor] * 31L) ^ ((in.swings[actor] & 0xffL) * 17L) ^ personality, 100) : -1;
        int swingStyle = styleRoll < 0 ? -1 : nullActor
                ? (styleRoll < 5 ? 0 : styleRoll < 15 ? 1 : 2)
                : Math.floorMod(styleRoll, 3);
        boolean critChainWindow = hasCombatTarget && !targetIsBlocking
                && (nullActor ? swingStyle == 1
                : ((foundTargetSlot >= 0 && (in.flags[foundTargetSlot] & CrowdState.IN_COBWEB) != 0)
                || Math.floorMod((in.entityId[actor] * 13L) ^ (in.swings[actor] & 0xffL), 2) == 0));
        boolean critPlanned = (swingStyle == 1 || critChainWindow) && !healing && !potting && !carting && !knocked;
        boolean sprintPlanned = swingStyle == 2 && !critPlanned && !healing && !potting && !carting && !knocked;

        // Clear sprinting while descending so falling combat strikes register as true vanilla crits.
        if (hasCombatTarget && !grounded && out.vy[actor] < 0.0f && out.fallDistance[actor] > 0.0f && !healing) {
            out.flags[actor] &= ~CrowdState.SPRINTING;
        }
        if (sprintPlanned && out.attackCooldown[actor] <= 4 && grounded && distance <= meleeReach + 1.0
                && !spacingBackpedal && out.itemUseState[actor] == 0
                && (out.flags[actor] & CrowdState.CROUCHING) == 0 && in.blindnessTicks[actor] == 0) {
            out.flags[actor] |= CrowdState.SPRINTING;
        } else if (swingStyle == 0 && grounded && distance <= meleeReach + 0.3) {
            // Keep grounded & non-sprinting for sword sweep attacks.
            out.flags[actor] &= ~CrowdState.SPRINTING;
        }

        if (critPlanned && !windLaunching && !windMaceDiving && grounded && (out.flags[actor] & CrowdState.CROUCHING) == 0
                && out.attackCooldown[actor] <= CRIT_JUMP_LEAD
                && distance <= meleeReach + 0.6 && out.itemUseState[actor] == 0) {
            out.flags[actor] |= CrowdState.JUMP_REQUESTED;
            out.flags[actor] &= ~CrowdState.SPRINTING;
        }
        boolean rising = !grounded && !knocked && out.vy[actor] > 0.0f;
        boolean holdingMace = out.weaponKindByHotbar[actor * CrowdState.HOTBAR_SIZE + (out.hotbarSlot[actor] & 0xff)] == ItemKinds.MACE;
        boolean requireSmashHeight = diving || (windMaceDiving && holdingMace);
        boolean hasHitLos = Perception.canSee(collision, in.x[actor], in.y[actor], in.z[actor], targetX, targetY, targetZ)
                || (targetInWeb && !targetAllWeb && Math.hypot(webExpX, webExpZ) > 0.1
                && (Perception.canSee(collision, in.x[actor], in.y[actor], in.z[actor],
                targetX + webExpX * 0.28, targetY - 0.5, targetZ + webExpZ * 0.28)
                || Perception.canSee(collision, in.x[actor], in.y[actor], in.z[actor],
                targetX + webExpX * 0.28, targetY, targetZ + webExpZ * 0.28)));
        if (hasCombatTarget && !healing && !potting && !carting && !crystalling && !regearing && !feinting && !windLaunching
                && CombatHitRules.withinReach(in.x[actor], in.y[actor] + 1.62, in.z[actor], targetX, targetY, targetZ, meleeReach)
                && out.itemUseState[actor] == 0 && out.attackCooldown[actor] == 0 && !rising

                && (!requireSmashHeight || in.fallDistance[actor] >= SMASH_FROM)
                && FighterBrain.facing(out.yaw[actor], out.desiredYaw[actor])
                && hasHitLos) {
            boolean hitLanded = !wraithActor || wraithHits(in.entityId[actor], in.swings[actor], tick);
            SkillTier tier = SkillTier.of(in, actor);
            int late = tier == null ? 0
                    : (int) Math.floorMod(in.entityId[actor] * 31L + tick * 17L, tier.hesitationTicks() + 1L);
            double hasteMult = 1.0
                    + (in.hasteTicks[actor] > 0 ? 0.1 * (in.hasteAmplifier[actor] + 1) : 0.0)
                    - (in.miningFatigueTicks[actor] > 0 ? 0.1 * (in.miningFatigueAmplifier[actor] + 1) : 0.0);
            int baseCd = Math.max(1, (int) Math.round(out.attackCooldownPeriod[actor] / Math.max(0.2, hasteMult)));
            out.attackCooldown[actor] = baseCd + late;
            out.quickDraw[actor] = (byte) (out.quickDraw[actor] > 0 ? -out.quickDraw[actor] : 0);
            out.swings[actor] = (byte) (in.swings[actor] + 1);
            if (hitLanded) {
                if ((diving || windMaceDiving) && holdingMace) {
                    out.damageEvents[actor] |= NpcDamage.EVENT_SMASH;
                }
                out.flags[actor] |= CrowdState.ATTACK_INTENT;
                out.hitStreak[actor] = out.streakTicks[actor] = 0;
                if (sharpFighting) {

                    int side = out.strafeSide[actor] != 0 ? out.strafeSide[actor] : (in.entityId[actor] & 1) == 0 ? 1 : -1;
                    out.strafeSide[actor] = (byte) -side;
                    out.strafeTicks[actor] = 0;
                }
            } else {
                out.flags[actor] |= CrowdState.ANIMATE_INTENT;
            }
        }
        if (in.habits[actor] != 0) {
            showHabits(in, out, actor, tick, collision, players, playerCount, aware || healing, redirected);
        }
    }

    private void rocketDive(CrowdState in, CrowdState out, int actor, int since, int mace,
                            CollisionWorldCache collision, boolean hasTarget, double reach,
                            PlayerSnapshot players, int playerCount, long tick, float dt, long personality) {        out.diveTimer[actor] = since + 1;
        out.knockbackTicks[actor] = 0;
        out.knockbackVelocityX[actor] = out.knockbackVelocityZ[actor] = 0.0f;
        out.bowTimer[actor] = 0;
        out.itemUseState[actor] = 0;
        out.flags[actor] &= ~(CrowdState.SPRINTING | CrowdState.CROUCHING | CrowdState.JUMP_REQUESTED);
        double dx = hasTarget ? foundTargetX - in.x[actor] : 0.0, dz = hasTarget ? foundTargetZ - in.z[actor] : 0.0;
        double flat = Math.hypot(dx, dz);
        double dist3d = hasTarget ? Math.sqrt(dx * dx + Math.pow(foundTargetY - in.y[actor], 2) + dz * dz) : 99.0;
        double vx_t = in.vx[actor] / 20.0, vy_t = in.vy[actor], vz_t = in.vz[actor] / 20.0;
        double totalSpeed = Math.sqrt(vx_t * vx_t + vy_t * vy_t + vz_t * vz_t);
        int boost = in.rocketBoostTicks[actor] & 0xff;
        long diveSeed = (in.entityId[actor] * 0x9E3779B97F4A7C15L) ^ ((in.swings[actor] & 0xffL) * 131L);
        int climbTicks = (ROCKET_CLIMB_TICKS - 4) + Math.floorMod(diveSeed, 9);
        double climbHeight = (ROCKET_HEIGHT - 2.5) + Math.floorMod(diveSeed >>> 8, 9);
        float climbPitch = -55.0f - Math.floorMod(diveSeed >>> 16, 14);
        double bankSign = (diveSeed & 1L) == 0L ? 1.0 : -1.0;
        double bankMaxDeg = 12.0 + Math.floorMod(diveSeed >>> 20, 14);
        boolean climbing = since <= 4 || (since <= climbTicks && hasTarget && in.y[actor] - foundTargetY < climbHeight);
        if (since == 1) {
            boost = 0;
        } else if (since == 4 && in.rocketsUsed[actor] < in.rocketsCarried[actor]) {
            boost = 18;
            out.rocketsUsed[actor]++;
            out.damageEvents[actor] |= NpcDamage.EVENT_ROCKET;
            out.flags[actor] |= CrowdState.ANIMATE_INTENT;
        }
        if (!climbing && hasTarget && since < ROCKET_LONGEST - 20 && foundTargetY > in.y[actor] + 4.0 && dist3d > 7.0) {
            climbing = true;
            out.diveTimer[actor] = 5;
            if (boost == 0 && totalSpeed < 0.85 && in.rocketsUsed[actor] < in.rocketsCarried[actor]) {
                boost = 18;
                out.rocketsUsed[actor]++;
                out.damageEvents[actor] |= NpcDamage.EVENT_ROCKET;
                out.flags[actor] |= CrowdState.ANIMATE_INTENT;
            }
        }
        if (!climbing && since <= climbTicks) {
            out.diveTimer[actor] = climbTicks + 1;
            if (boost == 0 && flat > 10.0 && in.rocketsUsed[actor] < in.rocketsCarried[actor]) {
                boost = 14;
                out.rocketsUsed[actor]++;
                out.damageEvents[actor] |= NpcDamage.EVENT_ROCKET;
                out.flags[actor] |= CrowdState.ANIMATE_INTENT;
            }
        }
        boolean stunPending = in.stunSlamPending[actor] != 0;
        out.stunSlamPending[actor] = 0;
        boolean wasGliding = (in.flags[actor] & CrowdState.GLIDING) != 0;
        boolean swapToMaceChest = stunPending || (hasTarget && !climbing && vy_t < -0.15
                && (dist3d <= SWAP_MACE_AT || (!wasGliding && since > climbTicks && dist3d <= 6.8)));
        if (swapToMaceChest) {
            out.flags[actor] &= ~CrowdState.GLIDING;
            boost = 0;
            if (mace >= 0 && (in.hotbarSlot[actor] & 0xff) != mace) {
                out.hotbarSlot[actor] = (byte) mace;
                out.dirtyEquipmentMask[actor] |= 1;
            }
        } else {
            out.flags[actor] |= CrowdState.GLIDING;
            int rocketSlot = findItemKind(in, actor, ItemKinds.ROCKET);
            int targetSlot = rocketSlot >= 0 ? rocketSlot : mace;
            if (targetSlot >= 0 && (in.hotbarSlot[actor] & 0xff) != targetSlot) {
                out.hotbarSlot[actor] = (byte) targetSlot;
                out.dirtyEquipmentMask[actor] |= 1;
            }
        }

        float aimYaw = in.desiredYaw[actor];
        if (hasTarget && flat > 1.0e-4) {
            aimYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            if (flat > 8.0 && !swapToMaceChest) {
                double curveFade = Math.min(1.0, (flat - 8.0) / 14.0);
                double wave = climbing ? Math.sin(since * 0.22 + (in.entityId[actor] & 7)) : Math.sin(since * 0.14);
                aimYaw = CrowdState.wrapDegrees(aimYaw + (float) (bankSign * bankMaxDeg * curveFade * (0.55 + 0.45 * wave)));
            }
            out.desiredYaw[actor] = aimYaw;
        }
        float aimPitch;
        if (since <= 3) {
            aimPitch = -40.0f;
        } else if (climbing) {
            aimPitch = climbPitch;
        } else if (hasTarget && since < ROCKET_LONGEST) {
            double aimDy = (foundTargetY + 0.5) - in.y[actor];
            aimPitch = clamp((float) -Math.toDegrees(Math.atan2(aimDy, Math.max(0.25, flat))), -65.0f, 82.0f);
        } else {
            aimPitch = 20.0f;
        }
        out.desiredPitch[actor] = aimPitch;
        int aimStyle = GenomeTraits.trait(personality, GenomeTraits.AIM_STYLE);
        float omega = GenomeTraits.aimOmega(aimStyle) * (float) headTracking;
        integrateSpring(in.yaw[actor], in.yawVelocity[actor],
                CrowdState.wrapDegrees(aimYaw), omega, dt,
                out.yaw, out.yawVelocity, actor, true);
        integrateSpring(in.pitch[actor], in.pitchVelocity[actor],
                aimPitch, omega, dt,
                out.pitch, out.pitchVelocity, actor, false);

        double yawRad = Math.toRadians(out.yaw[actor]);
        double pitchRad = Math.toRadians(out.pitch[actor]);
        double cosPitch = Math.cos(pitchRad);
        double lx = -Math.sin(yawRad) * cosPitch;
        double ly = -Math.sin(pitchRad);
        double lz = Math.cos(yawRad) * cosPitch;

        if (since == 1) {
            vy_t = 0.42;
        } else if (since <= 3) {
            vy_t = (vy_t - 0.08) * 0.98;
            vx_t *= 0.91;
            vz_t *= 0.91;
        } else if (!swapToMaceChest) {
            if (boost > 0) {
                vx_t += lx * 0.1 + (lx * 1.5 - vx_t) * 0.5;
                vy_t += ly * 0.1 + (ly * 1.5 - vy_t) * 0.5;
                vz_t += lz * 0.1 + (lz * 1.5 - vz_t) * 0.5;
                boost--;
            }
            double lookHoriz = Math.hypot(lx, lz);
            double velHoriz = Math.hypot(vx_t, vz_t);
            double cosSq = cosPitch * cosPitch;
            vy_t += 0.08 * (-1.0 + cosSq * 0.75);
            if (vy_t < 0.0 && lookHoriz > 1.0e-6) {
                double accel = vy_t * -0.1 * cosSq;
                vx_t += lx * accel / lookHoriz;
                vz_t += lz * accel / lookHoriz;
                vy_t += accel;
            }
            if (pitchRad < 0.0 && lookHoriz > 1.0e-6) {
                double lift = velHoriz * -Math.sin(pitchRad) * 0.04;
                vx_t += -lx * lift / lookHoriz;
                vz_t += -lz * lift / lookHoriz;
                vy_t += lift * 3.2;
            }
            if (lookHoriz > 1.0e-6) {
                vx_t += (lx / lookHoriz * velHoriz - vx_t) * 0.1;
                vz_t += (lz / lookHoriz * velHoriz - vz_t) * 0.1;
            }
            vx_t *= 0.9900000095367432;
            vy_t *= 0.9800000190734863;
            vz_t *= 0.9900000095367432;
        } else if (stunPending && hasTarget) {
            vy_t = Math.max(-0.55, Math.min(-0.10, (foundTargetY - in.y[actor]) * 0.45));
            vx_t *= 0.85;
            vz_t *= 0.85;
        } else {
            // Chestplate + Mace freefall: full vanilla -0.08/t gravity with preserved momentum
            vy_t = (vy_t - 0.08) * 0.98;
            vx_t *= 0.91;
            vz_t *= 0.91;
            if (hasTarget && flat > 1.0e-4) {
                vx_t += (dx / flat) * 0.025;
                vz_t += (dz / flat) * 0.025;
            }
        }
        out.rocketBoostTicks[actor] = (byte) boost;

        double beforeHoriz = Math.hypot(vx_t, vz_t);
        TerrainCollision.fly(collision, in, out, actor, vx_t, vz_t, vy_t);
        boolean horizCrash = out.x[actor] == in.x[actor] || out.z[actor] == in.z[actor];
        if (out.x[actor] == in.x[actor]) vx_t = 0.0;
        if (out.z[actor] == in.z[actor]) vz_t = 0.0;
        if (vy_t > 0.0 && out.y[actor] == in.y[actor]) vy_t = 0.0;
        if ((out.flags[actor] & CrowdState.GLIDING) != 0 && horizCrash) {
            double afterHoriz = Math.hypot(vx_t, vz_t);
            float kinetic = (float) ((beforeHoriz - afterHoriz) * 10.0 - 3.0);
            if (kinetic > 0.0f) NpcDamage.hurt(out, actor, DamageKind.FLY_INTO_WALL, kinetic, -1);
        }
        if (climbing && since > 4 && out.y[actor] == in.y[actor]) {
            out.diveTimer[actor] = ROCKET_CLIMB_TICKS + 1;
        }
        out.vx[actor] = (float) (vx_t * 20.0);
        out.vz[actor] = (float) (vz_t * 20.0);
        out.vy[actor] = (float) vy_t;
        double descent = Math.max(0.0, in.y[actor] - out.y[actor]);
        boolean glidingNow = (out.flags[actor] & CrowdState.GLIDING) != 0;
        if (stunPending || !glidingNow || vy_t < -0.28) {
            out.fallDistance[actor] = vy_t < 0.0 || stunPending ? (float) Math.min(24.0, in.fallDistance[actor] + descent) : 0.0f;
        } else {
            out.fallDistance[actor] = vy_t >= 0.0 ? 0.0f : Math.min(in.fallDistance[actor], 1.0f);
        }
        out.landedFall[actor] = 0.0f;
        out.combatTargetSlot[actor] = foundTargetSlot;
        out.combatTargetPlayerId[actor] = foundTargetPlayerId;

        boolean targetBlocking = hasTarget && (foundTargetPlayerId >= 0
                ? (players != null && players.isBlocking(foundTargetPlayerId))
                : (foundTargetSlot >= 0 && in.itemUseState[foundTargetSlot] == 2
                && in.shieldDisabledTicks[foundTargetSlot] == 0));
        int shieldSeen = targetBlocking ? Math.min(20, Math.max(0, in.shieldObservedTicks[actor]) + 1) : 0;
        out.shieldObservedTicks[actor] = shieldSeen;

        boolean targetAirborne = foundTargetPlayerId >= 0 && players != null && isAirborneTarget(players, playerCount,
                foundTargetPlayerId, in.worldIndex[actor], in.rank[actor]);
        double swingReach = stunPending ? 3.0 : CombatHitRules.effectiveMeleeReach(0.25, targetAirborne,
                in.entityId[actor] * 31L + (in.swings[actor] & 0xff));
        int pauseCooldown = ROCKET_PAUSE_TICKS + Math.floorMod(in.entityId[actor] + in.swings[actor], 4);
        if (hasTarget && (stunPending || (!climbing && in.attackCooldown[actor] <= 1)) && mace >= 0
                && out.fallDistance[actor] >= SMASH_FROM
                && CombatHitRules.withinReach(out.x[actor], out.y[actor] + 1.62, out.z[actor],
                foundTargetX, foundTargetY, foundTargetZ, swingReach)
                && Perception.canSee(collision, out.x[actor], out.y[actor], out.z[actor], foundTargetX, foundTargetY,
                foundTargetZ)) {
            out.flags[actor] &= ~CrowdState.GLIDING;
            int axeSlot = findItemKind(in, actor, ItemKinds.AXE);
            if (!stunPending && targetBlocking && shieldSeen >= 2 && axeSlot >= 0
                    && wraithStunSlam(in.entityId[actor], in.swings[actor], tick)) {
                if ((in.hotbarSlot[actor] & 0xff) != axeSlot) {
                    out.hotbarSlot[actor] = (byte) axeSlot;
                    out.dirtyEquipmentMask[actor] |= 1;
                }
                out.flags[actor] |= CrowdState.ATTACK_INTENT;
                out.swings[actor] = (byte) (in.swings[actor] + 1);
                out.stunSlamPending[actor] = 1;
                out.attackCooldown[actor] = 0;
                out.flags[actor] &= ~CrowdState.GROUNDED;
                return;
            }
            if ((out.hotbarSlot[actor] & 0xff) != mace) {
                out.hotbarSlot[actor] = (byte) mace;
                out.dirtyEquipmentMask[actor] |= 1;
            }
            int weapon = actor * CrowdState.HOTBAR_SIZE + mace;
            out.attackCooldown[actor] = Math.max(1, (int) in.weaponCooldownByHotbar[weapon]);
            out.swings[actor] = (byte) (in.swings[actor] + 1);
            if (stunPending || wraithHits(in.entityId[actor], in.swings[actor], tick)) {
                out.attackDamage[actor] = in.weaponDamageByHotbar[weapon]
                        + CombatHitRules.maceBonus(out.fallDistance[actor], in.densityByHotbar[weapon] & 0xff);
                out.flags[actor] |= CrowdState.ATTACK_INTENT;
                out.damageEvents[actor] |= NpcDamage.EVENT_SMASH;
                out.flags[actor] &= ~CrowdState.GROUNDED;
            } else {
                out.flags[actor] |= CrowdState.ANIMATE_INTENT;
                out.fallDistance[actor] = 0.0f;
                out.vy[actor] = -0.25f;
            }
            out.diveTimer[actor] = -pauseCooldown;
            return;
        }
        out.attackCooldown[actor] = Math.max(0, in.attackCooldown[actor] - 1);
        if ((out.flags[actor] & CrowdState.GROUNDED) != 0 && since > 3) {
            out.flags[actor] &= ~CrowdState.GLIDING;
            out.rocketBoostTicks[actor] = 0;
            out.diveTimer[actor] = -pauseCooldown;
            out.fallDistance[actor] = 0.0f;
            out.vx[actor] = out.vy[actor] = out.vz[actor] = 0.0f;
        }
    }

    private static boolean wraithStunSlam(int entityId, byte swings, long tick) {
        long h = (entityId * 0x517cc1b727220a95L) ^ ((swings & 0xffL) * 0x9E3779B97F4A7C15L) ^ (tick * 0xBF58476D1CE4E5B9L);
        h ^= (h >>> 30);
        h *= 0xBF58476D1CE4E5B9L;
        h ^= (h >>> 27);
        return Math.floorMod(h, 10) < 3;
    }

    private static boolean wraithHits(int entityId, byte swings, long tick) {
        long h = (entityId * 0x9E3779B97F4A7C15L) ^ ((swings & 0xffL) * 0xBF58476D1CE4E5B9L) ^ (tick * 0x94D049BB133111EBL);
        h ^= (h >>> 30);
        h *= 0xBF58476D1CE4E5B9L;
        h ^= (h >>> 27);
        return Math.floorMod(h, 10) < 7;
    }

    private static boolean isAirborneTarget(PlayerSnapshot players, int playerCount, int playerId, int world, byte rank) {
        int idx = Perception.playerIndex(players, playerCount, playerId, world, rank);
        return idx >= 0 && (players.gliding[idx] || players.elyMacerDiving[idx]);
    }

    private static boolean cartSpot(CrowdState out, int actor, CollisionWorldCache collision,
                                    double npcX, double npcY, double npcZ,
                                    double targetX, double targetY, double targetZ) {
        int tx = floorBlock(targetX), ty = floorBlock(targetY), tz = floorBlock(targetZ);
        int towardX = npcX < targetX ? -1 : 1, towardZ = npcZ < targetZ ? -1 : 1;
        double bestDistSq = Double.MAX_VALUE;
        int bestX = tx, bestY = ty, bestZ = tz;
        boolean found = false;
        int[][] offsets = {
                {towardX, 0}, {0, towardZ}, {-towardX, 0}, {0, -towardZ},
                {towardX, towardZ}, {towardX, -towardZ}, {-towardX, towardZ}, {-towardX, -towardZ},
                {0, 0}
        };
        for (int[] off : offsets) {
            int bx = tx + off[0], bz = tz + off[1];
            for (int dy = 1; dy >= -2; dy--) {
                int by = ty + dy;
                double ddx = (bx + 0.5) - npcX, ddy = (by + 0.5) - (npcY + 1.62), ddz = (bz + 0.5) - npcZ;
                if (ddx * ddx + ddy * ddy + ddz * ddz > 4.1 * 4.1) continue;
                if (collision != null && (collision.getBlock(bx, by, bz) != CollisionKind.EMPTY
                        || collision.getBlock(bx, by + 1, bz) != CollisionKind.EMPTY
                        || !collision.isSolid(bx, by - 1, bz))) continue;
                double targetDistSq = Math.pow((bx + 0.5) - targetX, 2) + Math.pow((bz + 0.5) - targetZ, 2);
                if (off[0] == 0 && off[1] == 0 && found) continue;
                if (targetDistSq < bestDistSq) {
                    bestDistSq = targetDistSq;
                    bestX = bx;
                    bestY = by;
                    bestZ = bz;
                    found = true;
                }
                break;
            }
            if (found && off[0] != 0 && off[1] != 0) continue;
        }
        if (!found) return false;
        out.cartX[actor] = bestX + 0.5;
        out.cartY[actor] = bestY;
        out.cartZ[actor] = bestZ + 0.5;
        return true;
    }

    private static void dropAttacks(CrowdState state, int actor) {
        state.pearlTimer[actor] = state.potTimer[actor] = state.cartTimer[actor] = state.bowTimer[actor] = 0;
        state.crystalTimer[actor] = state.windTimer[actor] = state.diveTimer[actor] = 0;
        state.stunSlamPending[actor] = state.rocketBoostTicks[actor] = 0;
        if (state.crossbow[actor] == CrowdState.CROSSBOW_LOADING) state.crossbow[actor] = CrowdState.CROSSBOW_EMPTY;
    }

    private void attend(CrowdState in, CrowdState out, int actor, float dt, CollisionWorldCache collision,
                        PlayerSnapshot players, int playerCount, long tick) {        out.flags[actor] &= ~(CrowdState.ATTACK_INTENT | CrowdState.ANIMATE_INTENT | CrowdState.SPRINTING
                | CrowdState.CROUCHING);
        out.attackCooldown[actor] = Math.max(0, in.attackCooldown[actor] - 1);
        out.combatTargetSlot[actor] = out.combatTargetPlayerId[actor] = -1;
        out.focusSlot[actor] = out.focusPlayerId[actor] = -1;
        out.itemUseState[actor] = 0;
        out.itemUseTicks[actor] = 0;
        out.hotbarSlot[actor] = 0;
        dropAttacks(out, actor);

        boolean watching = in.rank[actor] == SPOKE_RANK && spoke.kind() == SpokeOrder.Kind.WATCH;
        boolean ringed = !watching && nullOrder.kind() == NullOrder.Kind.RING;
        boolean marching = !watching && nullOrder.kind() == NullOrder.Kind.FORMATION;
        boolean kneeling = !watching && nullOrder.kind() == NullOrder.Kind.KNEEL;

        int eyed = -1;
        double eyedAway = (watching ? Perception.SWARM_RANGE : STARE_REACH);
        for (int player = 0; players != null && player < Math.min(playerCount, players.count); player++) {
            if (players.worldIndex[player] != in.worldIndex[actor]) continue;
            if ((ringed || kneeling) && players.entityId[player] != nullOrder.player()) continue;
            double apart = Math.hypot(players.x[player] - in.x[actor], players.z[player] - in.z[actor]);
            if (ringed || kneeling || apart < eyedAway) {
                eyed = player;
                eyedAway = apart;
            }
        }

        double toX = 0.0, toZ = 0.0, away = 0.0;
        if (marching) {
            double[] place = Formation.spot(in.formation[actor], nullOrder.size(), nullOrder.x(), nullOrder.z(),
                    nullOrder.yaw());
            toX = place[0] - in.x[actor];
            toZ = place[1] - in.z[actor];
            away = Math.hypot(toX, toZ);
        } else if (ringed && eyed >= 0) {
            double[] place = Formation.ring(in.formation[actor], nullOrder.size(), players.x[eyed], players.z[eyed]);
            toX = place[0] - in.x[actor];
            toZ = place[1] - in.z[actor];
            away = Math.hypot(toX, toZ);
        } else if (watching && eyed >= 0 && eyedAway > 0.1 && (eyedAway < WATCH_NEAR || eyedAway > WATCH_FAR)) {
            double wantedAway = (WATCH_NEAR + WATCH_FAR) / 2.0;
            double scale = (eyedAway - wantedAway) / eyedAway;
            toX = (players.x[eyed] - in.x[actor]) * scale;
            toZ = (players.z[eyed] - in.z[actor]) * scale;
            away = Math.hypot(toX, toZ);
        }

        double speed = away < 0.15 ? 0.0 : Math.min(away > 24.0 ? 7.0 : 5.6, away * 4.0);
        float moveX = away > 0.0 ? (float) (toX / away * speed) : 0.0f;
        float moveZ = away > 0.0 ? (float) (toZ / away * speed) : 0.0f;
        if (speed > 4.5) out.flags[actor] |= CrowdState.SPRINTING;

        if (in.knockbackTicks[actor] > 0) {
            fly(collision, in, out, actor, 0.0, 0.0, 1.0);
        } else if (collision == null || collision.chunk(floorBlock(in.x[actor]) >> 4,
                floorBlock(in.z[actor]) >> 4) != null) {
            TerrainCollision.move(collision, in, out, actor, moveX, moveZ, dt,
                    (in.flags[actor] & CrowdState.JUMP_REQUESTED) != 0, false);
            if (((Math.abs(moveX) > 0.4f && out.vx[actor] == 0.0f)
                    || (Math.abs(moveZ) > 0.4f && out.vz[actor] == 0.0f))
                    && (out.flags[actor] & CrowdState.GROUNDED) != 0 && collision != null
                    && !TerrainCollision.collidesBox(collision, out.x[actor], out.y[actor] + 1.05, out.z[actor])) {
                out.flags[actor] |= CrowdState.JUMP_REQUESTED;
            }
            trackFall(collision, in, out, actor);
        }

        float wanted = marching ? nullOrder.yaw() : in.yaw[actor];
        float pitch = 0.0f;
        if (speed > 1.0 && !watching && !ringed) {
            wanted = (float) Math.toDegrees(Math.atan2(-toX, toZ));
        } else if (!marching && eyed >= 0) {
            double dx = players.x[eyed] - in.x[actor], dz = players.z[eyed] - in.z[actor];
            wanted = (float) Math.toDegrees(Math.atan2(-dx, dz));
            pitch = (float) -Math.toDegrees(Math.atan2(players.y[eyed] - in.y[actor], Math.hypot(dx, dz)));
        }
        if (kneeling && eyed >= 0) {
            if (nullOrderTick == Long.MIN_VALUE) nullOrderTick = tick;

            if (tick - nullOrderTick >= (long) eyedAway) {
                out.flags[actor] |= CrowdState.CROUCHING;
                pitch = KNEEL_BOW;
            }
        }
        float turn = Math.min(1.0f, dt * 8.0f);
        out.desiredYaw[actor] = wanted;
        out.desiredPitch[actor] = pitch;
        out.yaw[actor] = CrowdState.wrapDegrees(in.yaw[actor] + CrowdState.wrapDegrees(wanted - in.yaw[actor]) * turn);
        out.pitch[actor] = in.pitch[actor] + (clamp(pitch, -89.0f, 89.0f) - in.pitch[actor]) * turn;
        out.yawVelocity[actor] = out.pitchVelocity[actor] = 0.0f;
    }

    public static float smashBonus(float fallen) {        return fallen <= 3.0f ? 4.0f * fallen : fallen <= 8.0f ? 12.0f + 2.0f * (fallen - 3.0f)
                : 22.0f + (fallen - 8.0f);
    }

    private boolean openAbove(CollisionWorldCache collision, double x, double y, double z) {
        for (int up = 2; collision != null && up <= 6; up++)
            if (collision.getBlock(floorBlock(x), floorBlock(y) + up, floorBlock(z)) != CollisionKind.EMPTY) return false;
        return true;
    }

    private static double apartFrom(CrowdState state, int actor, double x, double z) {
        return Math.hypot(x - state.x[actor], z - state.z[actor]);
    }

    public static int crystalStep(CrowdState state, int actor) {        SkillTier tier = SkillTier.of(state, actor);
        double level = tier == null ? 0.5
                : tier.in(SkillTier.Discipline.CRYSTAL, state.combatSkillGenome[actor]).level();
        return (int) Math.round(7.0 - 5.0 * Math.max(0.0, Math.min(1.0, level)));
    }

    private boolean crystalSpot(CrowdState out, int actor, CollisionWorldCache collision, double fromX, double fromZ,
                                double targetX, double targetY, double targetZ) {        int x = floorBlock(targetX), y = floorBlock(targetY), z = floorBlock(targetZ);
        int towardX = fromX < targetX ? -1 : 1, towardZ = fromZ < targetZ ? -1 : 1;
        boolean alongX = Math.abs(fromX - targetX) >= Math.abs(fromZ - targetZ);
        for (int side = 0; side < 4; side++) {
            boolean onX = alongX == ((side & 1) == 0);
            int sign = side < 2 ? 1 : -1;
            int bx = x + (onX ? towardX * sign : 0), bz = z + (onX ? 0 : towardZ * sign);
            if (collision != null && (collision.getBlock(bx, y, bz) != CollisionKind.EMPTY
                    || collision.getBlock(bx, y + 1, bz) != CollisionKind.EMPTY
                    || collision.getBlock(bx, y - 1, bz) != CollisionKind.SOLID)) continue;
            out.crystalX[actor] = bx + 0.5f;
            out.crystalY[actor] = y;
            out.crystalZ[actor] = bz + 0.5f;
            return true;
        }
        return false;
    }

    private static boolean shouldJumpAhead(CollisionWorldCache collision, double x, double y, double z,
                                           float vx, float vz) {
        if (collision == null) return false;
        double speed = Math.hypot(vx, vz);
        if (speed < 0.4) return false;
        double dirX = vx / speed, dirZ = vz / speed;
        if (TerrainCollision.collidesBox(collision, x, y + 1.05, z)) return false;
        for (double look = 0.35; look <= 1.05; look += 0.35) {
            double ax = x + dirX * look, az = z + dirZ * look;
            if (TerrainCollision.collidesBox(collision, ax, y + 0.62, az)
                    && !TerrainCollision.collidesBox(collision, ax, y + 1.05, az)) {
                return true;
            }
        }
        return false;
    }

    private static boolean canJumpOverLedge(CollisionWorldCache collision, double x, double y, double z,
                                            float vx, float vz) {
        if (collision == null) return false;
        double speed = Math.hypot(vx, vz);
        if (speed < 0.2) return false;
        double stepY = y + 1.05;
        return !TerrainCollision.collidesBox(collision, x, stepY, z)
                && !TerrainCollision.collidesBox(collision, x + vx / speed * 0.55, stepY, z + vz / speed * 0.55);
    }

    private void pillar(CrowdState in, CrowdState out, int actor, CollisionWorldCache collision, boolean stopped) {
        int timer = in.pillarTimer[actor];
        if (timer > 0) {
            out.pillarTimer[actor] = (byte) (timer - 1);

            out.x[actor] = in.x[actor];
            out.z[actor] = in.z[actor];
            if (timer == 1 && out.y[actor] >= in.pillarY[actor] + 0.9) {
                out.blocksUsed[actor]++;
                out.damageEvents[actor] |= NpcDamage.EVENT_PILLAR;
            }
        } else if (stopped && (out.flags[actor] & CrowdState.GROUNDED) != 0 && out.knockbackTicks[actor] == 0
                && in.blocksUsed[actor] < allowance(in, actor, Byte.MAX_VALUE, in.blocksCarried)
                && collision != null) {
            int x = floorBlock(out.x[actor]), y = floorBlock(out.y[actor]), z = floorBlock(out.z[actor]);

            if (collision.isSolid(x, y + 2, z)) return;
            out.pillarX[actor] = x + 0.5;
            out.pillarY[actor] = y;
            out.pillarZ[actor] = z + 0.5;
            out.flags[actor] |= CrowdState.JUMP_REQUESTED;

            out.pillarTimer[actor] = 6;
        }
    }

    private boolean aimPearl(CrowdState in, CrowdState out, int actor, CollisionWorldCache collision, double apart) {
        double backDist = foundTargetY > in.y[actor] + 2.0 ? Math.min(1.6, apart * 0.35) : PEARL_SHORT;
        double back = backDist / Math.max(1.0, apart);
        double x = foundTargetX + (in.x[actor] - foundTargetX) * back;
        double z = foundTargetZ + (in.z[actor] - foundTargetZ) * back;
        double y = foundTargetY;

        if (collision != null) {
            int fx = floorBlock(x), fz = floorBlock(z);
            int top = floorBlock(y) + 1, lowest = floorBlock(y) - PEARL_FLOOR_SEARCH;
            int foundFloor = Integer.MIN_VALUE;
            for (int block = top; block >= lowest; block--) {
                if ((collision.isSolid(fx, block - 1, fz) || collision.isFluid(fx, block - 1, fz))
                        && !collision.isSolid(fx, block, fz) && !collision.isSolid(fx, block + 1, fz)) {
                    foundFloor = block;
                    break;
                }
            }
            if (foundFloor == Integer.MIN_VALUE) return false;
            y = foundFloor;
            if (collision.chunk(fx >> 4, fz >> 4) == null) return false;
        }
        int baseTicks = Math.max(8, Math.min(28, (int) Math.round(apart / PEARL_SPEED)));
        int chosenTicks = -1;
        for (int extra = 0; extra <= 8; extra += 4) {
            int tryTicks = Math.min(30, baseTicks + extra);
            if (clearPearlArc(collision, in.x[actor], in.y[actor] + 1.5, in.z[actor], x, y, z, tryTicks)) {
                chosenTicks = tryTicks;
                break;
            }
        }
        if (chosenTicks < 0) return false;
        out.pearlX[actor] = x;
        out.pearlY[actor] = y;
        out.pearlZ[actor] = z;
        out.pearlTimer[actor] = (byte) chosenTicks;
        out.pearlsUsed[actor]++;
        out.damageEvents[actor] |= NpcDamage.EVENT_PEARL;
        return true;
    }

    private static boolean clearPearlArc(CollisionWorldCache collision, double sx, double sy, double sz,
                                         double tx, double ty, double tz, int ticks) {
        if (collision == null) return true;
        double[] vel = PearlFlight.velocity(new double[] {sx, sy, sz}, new double[] {tx, ty, tz}, ticks);
        double px = sx, py = sy, pz = sz;
        double vx = vel[0], vy = vel[1], vz = vel[2];
        for (int t = 0; t < ticks - 1; t++) {
            double nx = px + vx, ny = py + vy, nz = pz + vz;
            int steps = Math.max(1, (int) Math.ceil(Math.max(Math.abs(nx - px), Math.max(Math.abs(ny - py), Math.abs(nz - pz))) / 0.4));
            for (int s = 1; s <= steps; s++) {
                double f = s / (double) steps;
                if (collision.isSolid(floorBlock(px + (nx - px) * f), floorBlock(py + (ny - py) * f), floorBlock(pz + (nz - pz) * f))) {
                    return false;
                }
            }
            px = nx;
            py = ny;
            pz = nz;
            vx *= 0.99;
            vy = vy * 0.99 - 0.03;
            vz *= 0.99;
        }
        return true;
    }

    private static final double[] ESCAPE_TURNS = {0.0, 0.7, -0.7, 1.4, -1.4};
    private static final double ESCAPE_DISTANCE = 12.0;

    private boolean aimEscapePearl(CrowdState in, CrowdState out, int actor, CollisionWorldCache collision) {
        double bearing = Math.atan2(in.z[actor] - foundTargetZ, in.x[actor] - foundTargetX);
        for (double turn : ESCAPE_TURNS) {
            double x = in.x[actor] + Math.cos(bearing + turn) * ESCAPE_DISTANCE;
            double z = in.z[actor] + Math.sin(bearing + turn) * ESCAPE_DISTANCE;
            double y = in.y[actor];
            if (collision != null) {
                int block = floorBlock(y), lowest = block - PEARL_FLOOR_SEARCH;
                int top = block + PEARL_FLOOR_SEARCH;

                int floor = Integer.MIN_VALUE;
                for (int by = top; by >= lowest; by--) {
                    if (collision.isSolid(floorBlock(x), by - 1, floorBlock(z)) && !collision.isSolid(floorBlock(x), by, floorBlock(z))) {
                        floor = by;
                        break;
                    }
                }
                if (floor == Integer.MIN_VALUE || collision.chunk(floorBlock(x) >> 4, floorBlock(z) >> 4) == null
                        || collision.isSolid(floorBlock(x), floor + 1, floorBlock(z))
                        || !Perception.canSee(collision, in.x[actor], in.y[actor] + 1.0, in.z[actor], x, floor + 1.0, z)) continue;
                y = floor;
            }
            out.pearlX[actor] = x;
            out.pearlY[actor] = y;
            out.pearlZ[actor] = z;
            out.pearlTimer[actor] = (byte) Math.max(8, Math.min(30, Math.round(ESCAPE_DISTANCE / PEARL_SPEED)));
            out.pearlsUsed[actor]++;
            out.hitStreak[actor] = out.streakTicks[actor] = 0;
            out.damageEvents[actor] |= NpcDamage.EVENT_PEARL;
            return true;
        }
        return false;
    }

    private static void land(CrowdState out, int actor) {
        out.x[actor] = out.pearlX[actor];
        out.y[actor] = out.pearlY[actor];
        out.z[actor] = out.pearlZ[actor];
        out.vx[actor] = out.vy[actor] = out.vz[actor] = 0.0f;
        out.fallDistance[actor] = 0.0f;
        out.pearlTimer[actor] = -PEARL_PAUSE_TICKS;
        out.damageEvents[actor] |= NpcDamage.EVENT_PEARL_LAND;
        NpcDamage.hurt(out, actor, DamageKind.FALL, PEARL_DAMAGE, -1);
    }

    private static float potBelow(CrowdState state, int actor) {
        SkillTier tier = SkillTier.of(state, actor);
        return tier == null ? POT_BELOW
                : (float) (10.0 + 6.0 * tier.in(SkillTier.Discipline.HEALING, state.combatSkillGenome[actor]).level());
    }

    private boolean watched(CrowdState in, int actor, PlayerSnapshot players) {
        return watchingCharge(in, actor, players) >= 0.0f;
    }

    private float watchingCharge(CrowdState in, int actor, PlayerSnapshot players) {
        if (players == null || foundTargetPlayerId < 0) return -1.0f;
        int index = Perception.playerIndex(players, players.count, foundTargetPlayerId, in.worldIndex[actor], in.rank[actor]);
        if (index < 0) return -1.0f;
        float bearing = (float) Math.toDegrees(Math.atan2(-(in.x[actor] - players.x[index]),
                in.z[actor] - players.z[index]));
        return Math.abs(CrowdState.wrapDegrees(bearing - players.yaw[index])) <= WATCHED_DEGREES
                ? players.charge[index] : -1.0f;
    }

    private void showHabits(CrowdState in, CrowdState out, int actor, long tick, CollisionWorldCache collision,
                            PlayerSnapshot players, int playerCount, boolean busy, boolean redirected) {        int habits = in.habits[actor];
        long clock = tick + in.entityId[actor] * 17L;
        double speed = Math.hypot(out.vx[actor], out.vz[actor]);
        if (busy) return;
        if ((habits & Habits.CROUCH_SPAM) != 0) {

            long phase = Math.floorMod(clock, 120L);
            if (phase < 32L && (phase / 4L & 1L) == 0L) out.flags[actor] |= CrowdState.CROUCHING;
            else if (phase <= 32L) out.flags[actor] &= ~CrowdState.CROUCHING;
        }
        if ((habits & Habits.TAUNT) != 0 && Math.floorMod(clock, 90L) < 12L && Math.floorMod(clock, 4L) == 0L) {
            out.flags[actor] |= CrowdState.ANIMATE_INTENT;
        }
        if ((habits & Habits.SCAN) != 0 && speed < 0.2 && Math.floorMod(clock, 30L) == 0L) {
            long roll = (clock / 30L * 0x9E3779B97F4A7C15L) >>> 40;
            out.desiredYaw[actor] = (float) (roll % 360L) - 180.0f;
        }
        if ((habits & Habits.STARE) != 0 && players != null) {
            for (int player = 0; player < Math.min(playerCount, players.count); player++) {
                if (!players.fair(player, in.rank[actor]) || players.worldIndex[player] != in.worldIndex[actor]) continue;
                double dx = players.x[player] - in.x[actor], dz = players.z[player] - in.z[actor];
                if (dx * dx + dz * dz > STARE_RANGE * STARE_RANGE || !Perception.canSee(collision, in.x[actor],
                        in.y[actor], in.z[actor], players.x[player], players.y[player], players.z[player])) continue;
                out.desiredYaw[actor] = (float) Math.toDegrees(Math.atan2(-dx, dz));
                break;
            }
        }
    }

    private boolean fleeOrWatch(CrowdState in, CrowdState out, int actor, long tick) {

        if (Math.floorMod(tick + actor, 10L) != 0L) return false;
        int world = in.worldIndex[actor];
        VisionGrid grid = perception.grid();
        int centerX = VisionGrid.cell(in.x[actor]), centerZ = VisionGrid.cell(in.z[actor]);
        int visited = 0;
        for (int offsetX = -1; offsetX <= 1; offsetX++) {
            for (int offsetZ = -1; offsetZ <= 1; offsetZ++) {
                for (int other = grid.first(centerX + offsetX, VisionGrid.worldKeyed(world, centerZ + offsetZ));
                     other >= 0 && visited < 64; other = grid.next(other)) {
                    visited++;
                    if (in.combatTargetSlot[other] < 0 && in.combatTargetPlayerId[other] < 0
                            || (in.flags[other] & CrowdState.PVP) == 0) continue;
                    double dx = in.x[actor] - in.x[other], dz = in.z[actor] - in.z[other];
                    double distance = Math.sqrt(dx * dx + dz * dz);
                    if (distance > DANGER_RADIUS || distance < 1.0e-3) continue;
                    out.flags[actor] &= ~(CrowdState.SOCIAL_HUDDLE | CrowdState.PEACE_GREETING
                            | CrowdState.CROUCHING);
                    out.socialTicks[actor] = 0;
                    if (GenomeTraits.trait(in.personalityGenome[actor], GenomeTraits.MORALE) < 128) {
                        out.targetX[actor] = in.x[actor] + dx / distance * DANGER_RADIUS;
                        out.targetY[actor] = in.y[actor];
                        out.targetZ[actor] = in.z[actor] + dz / distance * DANGER_RADIUS;
                        out.wanderPauseTicks[actor] = 0;
                        out.wanderDecisionTicks[actor] = out.wanderActionTicks[actor] = 40;
                        out.flags[actor] |= CrowdState.SPRINTING;
                    } else {
                        out.targetX[actor] = in.x[actor];
                        out.targetY[actor] = in.y[actor];
                        out.targetZ[actor] = in.z[actor];
                        out.wanderPauseTicks[actor] = out.wanderDecisionTicks[actor] = 20;
                        out.wanderLookTicks[actor] = 20;
                        out.desiredYaw[actor] = (float) Math.toDegrees(Math.atan2(dx, -dz));
                    }
                    return true;
                }
            }
        }
        return false;
    }

    private static CollisionWorldCache collisionFor(CrowdState state, int actor, CollisionWorldCache[] worlds) {
        int worldIndex = state.worldIndex[actor];
        return worlds != null && worldIndex >= 0 && worldIndex < worlds.length ? worlds[worldIndex] : null;
    }

    private static void fly(CollisionWorldCache collision, CrowdState in, CrowdState out, int actor,
                            double inputX, double inputZ, double kept) {        boolean wasGrounded = (in.flags[actor] & CrowdState.GROUNDED) != 0;
        boolean inWeb = (in.flags[actor] & CrowdState.IN_COBWEB) != 0;
        double vy = in.vy[actor] * (inWeb ? 0.05 : 1.0);
        double acceleration = (wasGrounded && vy <= 0.0 ? 0.098 : 0.0196)
                * ((in.flags[actor] & CrowdState.SPRINTING) != 0 ? 1.3 : 1.0);
        double vx = (in.knockbackVelocityX[actor] * kept + inputX * acceleration) * (inWeb ? 0.25 : 1.0);
        double vz = (in.knockbackVelocityZ[actor] * kept + inputZ * acceleration) * (inWeb ? 0.25 : 1.0);
        boolean inWater = collision != null && collision.isFluid(floorBlock(in.x[actor]),
                floorBlock(in.y[actor] + 0.4), floorBlock(in.z[actor]));

        TerrainCollision.fly(collision, in, out, actor, vx, vz, vy);
        boolean grounded = (out.flags[actor] & CrowdState.GROUNDED) != 0;
        if (out.x[actor] == in.x[actor]) vx = 0.0;
        if (out.z[actor] == in.z[actor]) vz = 0.0;
        if (vy > 0.0 && out.y[actor] == in.y[actor]) vy = 0.0;
        double drag = inWeb ? 0.25 : inWater ? 0.8 : grounded ? 0.546 : 0.91;
        vx *= drag;
        vz *= drag;
        vy = grounded ? 0.0 : inWeb ? Math.max(-0.025, (vy - 0.08) * 0.05)
                : inWater ? vy * 0.8 - 0.005 : (vy - 0.08) * 0.98;
        out.vy[actor] = (float) vy;
        trackFall(collision, in, out, actor);

        int remaining = Math.max(0, in.knockbackTicks[actor] - 1);
        if (remaining == 0 || grounded && vx * vx + vz * vz < 0.015) {

            out.vx[actor] = (float) (vx * 20.0);
            out.vz[actor] = (float) (vz * 20.0);
            out.knockbackVelocityX[actor] = out.knockbackVelocityZ[actor] = 0.0f;
            out.knockbackTicks[actor] = 0;
        } else {
            out.knockbackVelocityX[actor] = (float) vx;
            out.knockbackVelocityZ[actor] = (float) vz;
            out.knockbackTicks[actor] = (short) remaining;
        }
    }

    private static void trackFall(CollisionWorldCache collision, CrowdState in, CrowdState out, int actor) {
        double descent = Math.max(0.0, in.y[actor] - out.y[actor]);
        if (in.slowFallingTicks[actor] > 0
                || collision != null && collision.isFluid(floorBlock(out.x[actor]), floorBlock(out.y[actor]),
                floorBlock(out.z[actor]))) {
            out.fallDistance[actor] = 0.0f;
        } else if ((out.flags[actor] & CrowdState.GROUNDED) != 0) {
            float total = (float) (in.fallDistance[actor] + descent);
            if (in.jumpBoostTicks[actor] > 0) {
                total = Math.max(0.0f, total - (in.jumpBoostAmplifier[actor] + 1.0f));
            }
            if (total > 0.0f) out.landedFall[actor] = total;
            out.fallDistance[actor] = 0.0f;
        } else {
            out.fallDistance[actor] = (float) (in.fallDistance[actor] + descent);
        }
    }

    private static int floorBlock(double coordinate) {
        return (int) Math.floor(coordinate);
    }

    private static int findItemKind(CrowdState state, int actor, byte kind) {
        int base = actor * CrowdState.HOTBAR_SIZE;
        for (int slot = 0; slot < CrowdState.HOTBAR_SIZE; slot++)
            if (state.weaponKindByHotbar[base + slot] == kind) return slot;
        return -1;
    }

    private void updateWander(CrowdState in, CrowdState out, int actor, long tick, int activeCount,
                              PlayerSnapshot players, int playerCount) {        SocialBehaviorRules.advance(out, actor);
        out.wanderLookTicks[actor] = Math.max(0, in.wanderLookTicks[actor] - 1);
        out.wanderActionTicks[actor] = Math.max(0, in.wanderActionTicks[actor] - 1);
        if (out.wanderActionTicks[actor] == 0) {
            out.flags[actor] &= ~(CrowdState.SPRINTING | CrowdState.CROUCHING);
        }

        if (in.wanderPauseTicks[actor] > 0) {
            out.wanderPauseTicks[actor] = in.wanderPauseTicks[actor] - 1;
            out.targetX[actor] = in.x[actor];
            out.targetY[actor] = in.y[actor];
            out.targetZ[actor] = in.z[actor];
            return;
        }

        double dx = in.targetX[actor] - in.x[actor];
        double dz = in.targetZ[actor] - in.z[actor];
        int decisionTicks = Math.max(0, in.wanderDecisionTicks[actor] - 1);
        if (decisionTicks > 0 && dx * dx + dz * dz > 0.64) {
            out.wanderDecisionTicks[actor] = decisionTicks;
            out.targetX[actor] = in.targetX[actor];
            out.targetY[actor] = in.targetY[actor];
            out.targetZ[actor] = in.targetZ[actor];
            return;
        }

        int random = nextRandom(out, actor);
        int fidgetTrait = GenomeTraits.trait(in.personalityGenome[actor], GenomeTraits.FIDGET_ENERGY);
        int sociability = GenomeTraits.trait(in.personalityGenome[actor], GenomeTraits.SOCIABILITY);
        if ((random & 63) == 0 && sociability > 150) {
            if (nearbyWanderPartner(in, actor) >= 0) {
                SocialBehaviorRules.huddle(out, actor, 30 + ((random >>> 8) & 63));
                out.targetX[actor] = in.x[actor]; out.targetY[actor] = in.y[actor]; out.targetZ[actor] = in.z[actor];
                out.wanderPauseTicks[actor] = out.socialTicks[actor];
                return;
            }
            if (nearbyPlayer(in, actor, players, playerCount)) {
                SocialBehaviorRules.greet(out, actor, 8 + ((random >>> 10) & 15));
                out.wanderPauseTicks[actor] = out.socialTicks[actor];
                out.targetX[actor] = in.x[actor]; out.targetY[actor] = in.y[actor]; out.targetZ[actor] = in.z[actor];
                return;
            }
        }
        if ((random & 0xff) < GenomeTraits.fidgetChance(fidgetTrait)) {
            int old = in.hotbarSlot[actor] & 0xff;
            int next = (random >>> 9) % LoadoutRegistry.HOTBAR_SIZE;
            if ((random & 0x100) != 0) next = (old + ((random & 0x200) == 0 ? 1 : 8)) % LoadoutRegistry.HOTBAR_SIZE;
            if (next != old) {
                out.hotbarSlot[actor] = (byte) next;
                out.dirtyEquipmentMask[actor] |= 1;
            }
        }
        if ((random & 127) == 1) {
            if (in.hotbarSlot[actor] != 3) {
                out.hotbarSlot[actor] = 3;
                out.dirtyEquipmentMask[actor] |= 1;
            }
            out.itemUseState[actor] = 1;
            out.itemUseTicks[actor] = (byte) (12 + ((random >>> 16) & 15));
        } else if (in.itemUseTicks[actor] > 0) {
            out.itemUseTicks[actor] = (byte) (in.itemUseTicks[actor] - 1);
            if (out.itemUseTicks[actor] == 0) out.itemUseState[actor] = 0;
        }
        out.flags[actor] &= ~(CrowdState.SPRINTING | CrowdState.CROUCHING);
        if ((random & 15) == 0) {
            out.targetX[actor] = in.x[actor];
            out.targetY[actor] = in.y[actor];
            out.targetZ[actor] = in.z[actor];
            out.wanderPauseTicks[actor] = 5 + ((random >>> 8) & 15);
            out.wanderDecisionTicks[actor] = out.wanderPauseTicks[actor];
            if ((random & 0x10000) != 0) {
                out.flags[actor] |= CrowdState.CROUCHING;
                out.wanderActionTicks[actor] = 8 + ((random >>> 16) & 15);
            }
            return;
        }

        double roleRadius = switch (in.role[actor]) {
            case NpcRoleRules.SENTRY -> 0.45;
            case NpcRoleRules.SCOUT -> 1.45;
            case NpcRoleRules.TRADER -> 0.65;
            default -> 1.0;
        };
        double radius = in.wanderRadius[actor] * roleRadius;
        double radial = radius * Math.sqrt(((random >>> 8) & 0xffff) / 65_535.0);
        double angle = ((random & 0xffff) / 65_536.0) * (Math.PI * 2.0);
        out.targetX[actor] = in.wanderOriginX[actor] + Math.cos(angle) * radial;
        out.targetY[actor] = in.y[actor];
        out.targetZ[actor] = in.wanderOriginZ[actor] + Math.sin(angle) * radial;
        out.wanderDecisionTicks[actor] = 30 + ((random >>> 24) & 63);

        int action = (random >>> 20) & 7;
        if (in.role[actor] == NpcRoleRules.BUILDER && Math.floorMod(tick + actor, 48L) == 0L)
            out.flags[actor] |= CrowdState.ANIMATE_INTENT;
        if (action <= 2) {
            out.flags[actor] |= CrowdState.SPRINTING;
            out.wanderActionTicks[actor] = 24 + ((random >>> 4) & 63);
        } else if (action == 7) {
            out.flags[actor] |= CrowdState.CROUCHING;
            out.wanderActionTicks[actor] = 8 + ((random >>> 12) & 15);
        }

        if ((random & 7) == 1 && findNearbyLookTarget(in, actor, activeCount, players, playerCount)) {
            double lookDx = foundTargetX - in.x[actor];
            double lookDy = foundTargetY + 0.9 - (in.y[actor] + 1.5);
            double lookDz = foundTargetZ - in.z[actor];
            double horizontal = Math.sqrt(lookDx * lookDx + lookDz * lookDz);
            if (horizontal > 1.0e-6) {
                out.desiredYaw[actor] = (float) Math.toDegrees(Math.atan2(-lookDx, lookDz));
                out.desiredPitch[actor] = (float) -Math.toDegrees(Math.atan2(lookDy, horizontal));
                out.wanderLookTicks[actor] = 12 + ((random >>> 12) & 31);
            }
        }
    }

    private int nearbyWanderPartner(CrowdState state, int actor) {
        int centerX = actorCellX[actor], centerZ = actorCellZ[actor];
        for (int cellX = centerX - 1; cellX <= centerX + 1; cellX++) {
            for (int cellZ = centerZ - 1; cellZ <= centerZ + 1; cellZ++) {
                int bucket = locateBucket(cellX, cellZ);
                if (bucketEpoch[bucket] != currentBucketEpoch || bucketX[bucket] != cellX || bucketZ[bucket] != cellZ) continue;
                for (int other = bucketHead[bucket]; other != -1; other = nextActor[other]) {
                    if (other == actor || state.worldIndex[other] != state.worldIndex[actor]
                            || (state.flags[other] & (CrowdState.ACTIVE | CrowdState.WANDER | CrowdState.DEAD))
                            != (CrowdState.ACTIVE | CrowdState.WANDER)) continue;
                    double dx = state.x[other] - state.x[actor], dz = state.z[other] - state.z[actor];
                    if (dx * dx + dz * dz <= 9.0) return other;
                }
            }
        }
        return -1;
    }

    private static boolean nearbyPlayer(CrowdState state, int actor, PlayerSnapshot players, int playerCount) {
        if (players == null) return false;
        for (int p = 0; p < Math.min(playerCount, players.count); p++) {
            if (!players.fair(p, state.rank[actor]) || players.worldIndex[p] != state.worldIndex[actor]) continue;
            double dx = players.x[p] - state.x[actor], dz = players.z[p] - state.z[actor];
            if (dx * dx + dz * dz <= 12.25) return true;
        }
        return false;
    }

    private boolean findNearbyLookTarget(CrowdState state, int actor, int activeCount,
                                         PlayerSnapshot players, int playerCount) {        foundTargetSlot = -1;
        foundTargetPlayerId = -1;
        foundTargetX = 0.0;
        foundTargetY = state.y[actor];
        foundTargetZ = 0.0;
        double bestDistanceSquared = 64.0;
        int worldIndex = state.worldIndex[actor];
        if (players != null) {
            for (int player = 0; player < Math.min(playerCount, players.count); player++) {
                if (!players.fair(player, state.rank[actor]) || players.worldIndex[player] != worldIndex) continue;
                double dx = players.x[player] - state.x[actor];
                double dz = players.z[player] - state.z[actor];
                double distanceSquared = dx * dx + dz * dz;
                if (distanceSquared < bestDistanceSquared) {
                    bestDistanceSquared = distanceSquared;
                    foundTargetPlayerId = players.entityId[player];
                    foundTargetX = players.x[player];
                    foundTargetY = players.y[player];
                    foundTargetZ = players.z[player];
                }
            }
        }
        int centerX = actorCellX[actor];
        int centerZ = actorCellZ[actor];
        for (int cellX = centerX - 4; cellX <= centerX + 4; cellX++) {
            for (int cellZ = centerZ - 4; cellZ <= centerZ + 4; cellZ++) {
                int bucket = locateBucket(cellX, cellZ);
                if (bucketEpoch[bucket] != currentBucketEpoch || bucketX[bucket] != cellX || bucketZ[bucket] != cellZ) continue;
                for (int candidate = bucketHead[bucket]; candidate != -1; candidate = nextActor[candidate]) {
                    if (candidate == actor || state.worldIndex[candidate] != worldIndex) continue;
                    double dx = state.x[candidate] - state.x[actor];
                    double dz = state.z[candidate] - state.z[actor];
                    double distanceSquared = dx * dx + dz * dz;
                    if (distanceSquared < bestDistanceSquared) {
                        bestDistanceSquared = distanceSquared;
                        foundTargetSlot = candidate;
                        foundTargetPlayerId = -1;
                        foundTargetX = state.x[candidate];
                        foundTargetY = state.y[candidate];
                        foundTargetZ = state.z[candidate];
                    }
                }
            }
        }
        return foundTargetSlot >= 0 || foundTargetPlayerId >= 0;
    }

    private static int nextRandom(CrowdState state, int actor) {
        int value = state.randomState[actor];
        if (value == 0) value = 0x6d2b79f5 ^ (actor * 0x9e3779b9);
        value ^= value << 13;
        value ^= value >>> 17;
        value ^= value << 5;
        state.randomState[actor] = value;
        return value;
    }

    public int squadLeader(CrowdState state, int actor) {        return perception.leader(state, actor);
    }

    private static double distanceSquared(double x, double z, double tx, double tz) {
        double dx = tx - x, dz = tz - z;
        return dx * dx + dz * dz;
    }

    private void resolveNpcAttacks(CrowdState current, CrowdState next, int activeCount,
                                   CollisionWorldCache[] collisionWorlds) {
        for (int attacker = 0; attacker < activeCount; attacker++) {
            if ((next.flags[attacker] & (CrowdState.ACTIVE | CrowdState.ATTACK_INTENT))
                    != (CrowdState.ACTIVE | CrowdState.ATTACK_INTENT)) {
                next.damageEvents[attacker] &= ~(NpcDamage.EVENT_SMASH | NpcDamage.EVENT_WIND);
                continue;
            }
            if (next.combatTargetPlayerId[attacker] >= 0) continue;
            int target = next.combatTargetSlot[attacker];
            if (target < 0 || target >= activeCount || !CombatRules.canAttack(current, attacker, target)
                    || (current.flags[target] & CrowdState.ALL_IN_COBWEB) != 0) {
                next.damageEvents[attacker] &= ~(NpcDamage.EVENT_SMASH | NpcDamage.EVENT_WIND);
                continue;
            }
            double tdx = current.x[target] - current.x[attacker];
            double tdz = current.z[target] - current.z[attacker];
            double tdist = Math.hypot(tdx, tdz);
            double tvx = current.vx[target] / 20.0, tvz = current.vz[target] / 20.0;
            double approach = tdist > 1.0e-4 ? -(tvx * tdx + tvz * tdz) / tdist : 0.0;
            boolean airborne = (current.flags[target] & CrowdState.GROUNDED) == 0;
            double attackReach = CombatHitRules.effectiveMeleeReach(approach, airborne,
                    current.entityId[attacker] * 31L + ((next.swings[attacker] - 1) & 0xff));
            if (!CombatHitRules.withinReach(current.x[attacker], current.y[attacker] + 1.62, current.z[attacker],
                    current.x[target], current.y[target], current.z[target], attackReach)) {
                next.damageEvents[attacker] &= ~(NpcDamage.EVENT_SMASH | NpcDamage.EVENT_WIND);
                continue;
            }
            CollisionWorldCache collision = collisionFor(current, attacker, collisionWorlds);
            if (!Perception.canSee(collision, current.x[attacker], current.y[attacker], current.z[attacker],
                    current.x[target], current.y[target], current.z[target])) {
                next.damageEvents[attacker] &= ~(NpcDamage.EVENT_SMASH | NpcDamage.EVENT_WIND);
                continue;
            }
            int weapon = attacker * CrowdState.HOTBAR_SIZE + (next.hotbarSlot[attacker] & 0xff);
            boolean isMace = next.weaponKindByHotbar[weapon] == ItemKinds.MACE;
            if (!isMace) next.damageEvents[attacker] &= ~(NpcDamage.EVENT_SMASH | NpcDamage.EVENT_WIND);
            boolean isCrit = CombatGenomeRules.isFallingStrike(next, attacker);
            boolean isCharged = CombatGenomeRules.isChargedSwing(next, attacker);
            boolean isSprinting = (next.flags[attacker] & CrowdState.SPRINTING) != 0;
            boolean isGrounded = (next.flags[attacker] & CrowdState.GROUNDED) != 0;
            boolean allowNullSweep = next.rank[attacker] <= 0 || Math.floorMod(
                    (next.entityId[attacker] * 31L) ^ (((next.swings[attacker] - 1) & 0xffL) * 17L) ^ next.personalityGenome[attacker], 100) < 5;
            boolean isSweep = !isCrit && !isSprinting && isGrounded && isCharged && allowNullSweep
                    && next.weaponKindByHotbar[weapon] == ItemKinds.SWORD;

            float damage = CombatGenomeRules.swingDamage(next, attacker);
            float extra = CombatHitRules.extraKnockback(isSprinting && isCharged,
                    next.knockbackByHotbar[weapon] & 0xff);

            int outcome = CombatRules.meleeHit(next, target, DamageKind.PLAYER_ATTACK, damage, attacker,
                    current.x[attacker], current.z[attacker], next.yaw[attacker], extra, 0);
            if (NpcDamage.landed(outcome)) {
                if ((next.damageEvents[attacker] & NpcDamage.EVENT_SMASH) != 0 && isMace) {
                    next.fallDistance[attacker] = 0.0f;
                    int wb = next.windBurstByHotbar[weapon] & 0xff;
                    if (wb > 0) {
                        next.damageEvents[attacker] |= NpcDamage.EVENT_WIND;
                        next.windLaunch[attacker] = next.y[attacker] + 1.0;
                        double pushY = wb == 1 ? 0.85 : wb == 2 ? 1.05 : 1.25;
                        dev.smp.crowdsim.combat.KnockbackRules.push(next, attacker, 0.0, pushY, 0.0);
                    } else {
                        dev.smp.crowdsim.combat.KnockbackRules.push(next, attacker, 0.0, 0.3, 0.0);
                    }
                } else {
                    next.damageEvents[attacker] &= ~(NpcDamage.EVENT_SMASH | NpcDamage.EVENT_WIND);
                }
                next.flags[attacker] &= ~CrowdState.SPRINTING;
                NpcDamage.ignite(next, target, 80 * (next.fireAspectByHotbar[weapon] & 0xff));
                if (isCrit) next.damageEvents[attacker] |= NpcDamage.EVENT_CRIT;
                if (isSweep) {
                    next.damageEvents[attacker] |= NpcDamage.EVENT_SWEEP;
                    int sweepLvl = next.sweepingEdgeByHotbar[weapon] & 0xff;
                    float sweepDamage = 1.0f + damage * (sweepLvl > 0 ? sweepLvl / (sweepLvl + 1.0f) : 0.0f);
                    for (int other = 0; other < activeCount; other++) {
                        if (other == target || other == attacker || !CombatRules.canAttack(current, attacker, other)) continue;
                        double sdx = current.x[other] - current.x[target];
                        double sdz = current.z[other] - current.z[target];
                        double sdy = Math.abs(current.y[other] - current.y[target]);
                        if (sdx * sdx + sdz * sdz > 1.0 || sdy > 1.0) continue;
                        if (!CombatHitRules.withinReach(current.x[attacker], current.y[attacker] + 1.62,
                                current.z[attacker], current.x[other], current.y[other], current.z[other], 3.0)) continue;
                        if (!Perception.canSee(collision, current.x[attacker], current.y[attacker], current.z[attacker],
                                current.x[other], current.y[other], current.z[other])) continue;
                        CombatRules.meleeHit(next, other, DamageKind.PLAYER_ATTACK, sweepDamage, attacker,
                                current.x[attacker], current.z[attacker], next.yaw[attacker], 0.0f, 0);
                    }
                }
            } else if (outcome == NpcDamage.BLOCKED && next.weaponKindByHotbar[weapon] == ItemKinds.AXE) {
                next.damageEvents[attacker] &= ~(NpcDamage.EVENT_SMASH | NpcDamage.EVENT_WIND);
                next.shieldDisabledTicks[target] = 100;
                next.itemUseState[target] = 0;
            } else {
                next.damageEvents[attacker] &= ~(NpcDamage.EVENT_SMASH | NpcDamage.EVENT_WIND);
            }
        }
    }

    private double separationResultX;
    private double separationResultZ;
    private double separationCoreX;
    private double separationCoreZ;

    private static final double CORE = 0.7;

    private static final double CORE_PUSH = 18.0;

    private void separation(int actor, CrowdState state, int activeCount) {
        double forceX = 0.0;
        double forceZ = 0.0;
        double coreX = 0.0;
        double coreZ = 0.0;
        double radiusSquared = MIN_SEPARATION * MIN_SEPARATION;

        int lastX = floorCell(state.x[actor] + MIN_SEPARATION), lastZ = floorCell(state.z[actor] + MIN_SEPARATION);
        for (int cellX = floorCell(state.x[actor] - MIN_SEPARATION); cellX <= lastX; cellX++) {
            for (int cellZ = floorCell(state.z[actor] - MIN_SEPARATION); cellZ <= lastZ; cellZ++) {
                int slot = locateBucket(cellX, cellZ);
                if (bucketEpoch[slot] != currentBucketEpoch || bucketX[slot] != cellX || bucketZ[slot] != cellZ) {
                    continue;
                }
                for (int other = bucketHead[slot]; other != -1; other = nextActor[other]) {
                    if (other == actor || other >= activeCount) {
                        continue;
                    }

                    if (Math.abs(state.y[actor] - state.y[other]) > 1.5) {
                        continue;
                    }
                    double dx = state.x[actor] - state.x[other];
                    double dz = state.z[actor] - state.z[other];
                    double squared = dx * dx + dz * dz;
                    if (squared >= radiusSquared) {
                        continue;
                    }
                    if (squared < 1.0e-10) {
                        switch ((state.entityId[actor] * 31 + state.entityId[other]) & 3) {
                            case 0 -> { dx = 1.0; dz = 0.0; }
                            case 1 -> { dx = -1.0; dz = 0.0; }
                            case 2 -> { dx = 0.0; dz = 1.0; }
                            default -> { dx = 0.0; dz = -1.0; }
                        }
                        squared = 1.0;
                    }
                    double length = Math.sqrt(squared);
                    double weight = (MIN_SEPARATION - length) / MIN_SEPARATION;
                    forceX += dx / length * weight;
                    forceZ += dz / length * weight;
                    if (length < CORE) {
                        double inside = (CORE - length) / CORE;
                        coreX += dx / length * inside;
                        coreZ += dz / length * inside;
                    }
                }
            }
        }
        separationResultX = forceX;
        separationResultZ = forceZ;
        separationCoreX = coreX;
        separationCoreZ = coreZ;
    }

    private static void integrateSpring(float position, float velocity, float target, float omega, float dt,
                                        float[] positions, float[] velocities, int index, boolean wrap) {        if (dt == 0.0f) {
            positions[index] = position;
            velocities[index] = velocity;
            return;
        }
        float displacement = wrap ? CrowdState.wrapDegrees(position - target) : position - target;
        float decay = (float) Math.exp(-omega * dt);
        float spring = (velocity + omega * displacement) * dt;
        float updated = target + (displacement + spring) * decay;
        if (wrap) {
            updated = CrowdState.wrapDegrees(updated);
        }
        positions[index] = updated;
        velocities[index] = (velocity - omega * spring) * decay;
    }

    private static float simplex1D(double x) {
        int lattice = (int) Math.floor(x);
        double x0 = x - lattice;
        double x1 = x0 - 1.0;
        double t0 = 1.0 - x0 * x0;
        double t1 = 1.0 - x1 * x1;
        double n0 = t0 <= 0.0 ? 0.0 : t0 * t0 * t0 * t0 * gradient(lattice, x0);
        double n1 = t1 <= 0.0 ? 0.0 : t1 * t1 * t1 * t1 * gradient(lattice + 1, x1);
        return (float) (0.395 * (n0 + n1));
    }

    private static double gradient(int lattice, double x) {
        int hash = lattice * 0x45d9f3b;
        hash ^= hash >>> 16;
        return (hash & 1) == 0 ? x : -x;
    }

    private static int floorCell(double coordinate) {
        return (int) Math.floor(coordinate / CELL_SIZE);
    }

    private static int mix(int x, int z) {
        int h = x * 0x9e3779b9 + z * 0x85ebca6b;
        h ^= h >>> 16;
        h *= 0x7feb352d;
        h ^= h >>> 15;
        h *= 0x846ca68b;
        return h ^ (h >>> 16);
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    public void setSwarmLonePlayer(boolean swarm) { perception.swarmLonePlayer = swarm; }
    public boolean swarmLonePlayer() { return perception.swarmLonePlayer; }
    public void setSmartTargeting(boolean smart) { perception.smartTargeting = smart; }
    public void setMaxAttackersPerPlayer(int max) { perception.maxPerPlayer = Math.max(0, max); }
}
