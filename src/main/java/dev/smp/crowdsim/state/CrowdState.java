package dev.smp.crowdsim.state;

import java.util.Arrays;

public final class CrowdState {
    public static final int ACTIVE = 1;
    public static final int GROUNDED = 2;
    public static final int JUMP_REQUESTED = 4;
    public static final int PVP = 8;
    public static final int HURT = 16;
    public static final int ATTACK_INTENT = 32;
    public static final int SPRINTING = 64;
    public static final int CROUCHING = 128;
    public static final int WANDER = 256;
    public static final int DEAD = 512;
    public static final int TOTEM_POP_PENDING = 1_024;
    public static final int SOCIAL_HUDDLE = 2_048;
    public static final int PEACE_GREETING = 4_096;
    public static final int ANIMATE_INTENT = 8_192;

    public static final int NEUTRAL = 16_384;
    public static final int IN_COBWEB = 32_768;
    public static final int ALL_IN_COBWEB = 65_536;
    public static final int GLIDING = 131_072;

    public static final int CALM_TICKS = 200;
    public static final int REACTION_BUFFER_SIZE = 8;
    public static final int HOTBAR_SIZE = 9;

    public final int capacity;
    public final int paddedCapacity;
    public boolean mortal = true;
    public int respawnDelayTicks = -1;

    public final double[] x;
    public final double[] y;
    public final double[] z;
    public final double[] targetX;
    public final double[] targetY;
    public final double[] targetZ;
    public final double[] wanderOriginX;
    public final double[] wanderOriginZ;
    public final double[] wanderRadius;

    public final float[] vx;
    public final float[] vy;
    public final float[] vz;
    public final float[] knockbackVelocityX;
    public final float[] knockbackVelocityZ;
    public final short[] knockbackTicks;
    public final float[] yaw;
    public final float[] pitch;
    public final float[] yawVelocity;
    public final float[] pitchVelocity;
    public final float[] desiredYaw;
    public final float[] desiredPitch;
    public final float[] delayedYaw;
    public final float[] delayedPitch;

    public final int[] entityId;
    public final int[] worldIndex;
    public final int[] flags;
    public final long[] personalityGenome;
    public final long[] combatSkillGenome;
    public final int[] scriptPc;
    public final int[] randomState;
    public final int[] targetSlot;
    public final int[] delayCursor;
    public final int[] combatTargetSlot;
    public final int[] combatTargetPlayerId;
    public final int[] shieldObservedTicks;
    public final int[] totemRestockTimer;
    public final byte[] totemCharges;
    public final byte[] totemReserve;
    public final int[] attackCooldown;

    public final int[] mealCooldown;

    public final int[] focusSlot;

    public final int[] focusPlayerId;

    public final int[] noticeTicks;

    public final int[] scanCooldown;

    public final int[] unseenTicks;
    public final double[] seenX;
    public final double[] seenY;
    public final double[] seenZ;
    public final byte[] tactic;
    public final int[] tacticTicks;

    public final float[] coverHeading;

    public final byte[] quickDraw;

    public static final byte CROSSBOW_EMPTY = 1, CROSSBOW_LOADING = 2, CROSSBOW_LOADED = 3;
    public final byte[] crossbow;

    public final int[] personas;
    public final int[] habits;

    public final byte[] strafeMemory;

    public final byte[] shieldHabit;
    public final byte[] alliesNear;

    public final int[] provokerPlayer;
    public final int[] calmTicks;
    public final byte[] enemiesNear;
    public final int[] strafeTicks;
    public final int[] hurtTicks;
    public final short[] hurtInvulnTicks;
    public final int[] deathTicks;
    public final int[] wanderPauseTicks;
    public final int[] wanderActionTicks;
    public final int[] wanderDecisionTicks;
    public final int[] wanderLookTicks;
    public final short[] socialTicks;

    public final int[] dirtyEquipmentMask;
    public final byte[] itemUseState;
    public final short[] loadoutId;
    public final byte[] hotbarSlot;
    public final byte[] itemUseTicks;
    public final float[] health;
    public final float[] attackDamage;
    public final float[] armorPoints;
    public final float[] armorToughness;
    public final float[] protectionEpf;
    public final float[] armorKnockbackResistance;
    public final short[] armorDurability;
    public final byte[] armorUnbreaking;
    public final byte[] armorBrokenMask;
    public final byte[] armorJustBrokeMask;
    public final byte[] armorBreakable;
    public final float[] weaponDamageByHotbar;
    public final short[] weaponCooldownByHotbar;

    public final float[] weaponCritBonusByHotbar;
    public final byte[] fireAspectByHotbar;
    public final byte[] knockbackByHotbar;
    public final byte[] sweepingEdgeByHotbar;
    public final byte[] densityByHotbar;
    public final byte[] windBurstByHotbar;
    public final byte[] weaponKindByHotbar;
    public final short[] attackCooldownPeriod;
    public final byte[] strafeSide;
    public final short[] team;
    public final byte[] role;
    public final int[] scavengedItems;
    public final short[] pose;
    public final short[] reactionTicks;
    public final float[] lastHurt;
    public final float[] fallDistance;
    public final float[] landedFall;
    public final float[] absorption;
    public final float[] fireEpf;
    public final float[] blastEpf;
    public final float[] projectileEpf;
    public final float[] featherFallingEpf;
    public final float[] explosionKnockbackResistance;
    public final int[] fireTicks;
    public final int[] airSupply;
    public final int[] frozenTicks;
    public final int[] fireResistTicks;
    public final int[] regenTicks;
    public final int[] poisonTicks;
    public final int[] witherTicks;
    public final int[] resistanceTicks;
    public final int[] absorptionTicks;
    public final int[] shieldDisabledTicks;
    public final int[] damageEvents;

    public final byte[] potsUsed;

    public final byte[] potTimer;

    public final byte[] swings;

    public final byte[] pearlsUsed;
    public final byte[] websUsed;

    public final byte[] pearlTimer;

    public final byte[] cartsUsed;
    public final byte[] cartTimer;

    public final byte[] regearing;
    public final short[] regearTimer;
    public final short[] regearCooldown;

    public final byte[] feintTimer, feintCooldown;

    public final byte[] chunkWait;
    public final short[] webCooldown;

    public final byte[] digTimer, digStuck, digCharged;
    public final int[] digX, digY, digZ;
    public final byte[] regearCount;

    public final byte[] creeperTimer, creeperMove, creepersUsed, creepersCarried;
    public final double[] creeperX, creeperY, creeperZ;

    public final byte[] potsCarried;
    public final byte[] websCarried;
    public final byte[] foodCarried;
    public final byte[] mealsUsed;

    public final byte[] rank;

    public final int[] formation;

    public final int[] commandedBy;

    public final int[] shakenTicks;
    public final byte[] windCarried;
    public final int[] windUsed;

    public final int[] windTimer;
    public final byte[] crystalsCarried;
    public final byte[] anchorsCarried;
    public final int[] anchorsUsed;

    public final byte[] blastKind;

    public final byte[] scripted;
    public final int[] crystalsUsed;

    public final int[] crystalTimer;

    public final float[] crystalX, crystalY, crystalZ;
    public final byte[] pearlsCarried;
    public final byte[] cartsCarried;
    public final byte[] arrowsCarried;
    public final byte[] blocksCarried;
    public final byte[] blocksUsed;
    public final byte[] pillarTimer;
    public final double[] pillarX;
    public final double[] pillarY;
    public final double[] pillarZ;

    public final byte[] skillTier;

    public final byte[] arrowsUsed;
    public final byte[] bowTimer;
    public final double[] shotX;
    public final double[] shotY;
    public final double[] shotZ;
    public final double[] cartX;
    public final double[] cartY;
    public final double[] cartZ;
    public final double[] pearlX;
    public final double[] pearlY;
    public final double[] pearlZ;

    public final byte[] hitStreak;
    public final byte[] streakTicks;
    public final int[] attackerSlot;
    public final int[] cloudCooldown;
    public final byte[] poisonAmplifier;
    public final byte[] witherAmplifier;
    public final byte[] regenAmplifier;
    public final double[] spawnX;
    public final double[] spawnY;
    public final double[] spawnZ;

    public static final int BUFF_STRENGTH = 1, BUFF_SPEED = 2, BUFF_FIRE = 4;
    public final byte[] buffMask, buffsCarried, buffKind;
    public final int[] buffsUsed, buffTimer, strengthTicks, speedTicks;
    public final byte[] strengthAmplifier, speedAmplifier;
    public final int[] slownessTicks, weaknessTicks, jumpBoostTicks, hasteTicks, miningFatigueTicks, slowFallingTicks, blindnessTicks;
    public final byte[] slownessAmplifier, weaknessAmplifier, jumpBoostAmplifier, hasteAmplifier, miningFatigueAmplifier;

    public final int[] guarding;

    public final byte[] huntsFliers;
    public final byte[] flameBow;
    public final byte[] invisible, innateInvis, stunSlamPending, rocketBoostTicks;

    public final byte[] rocketsCarried;
    public final int[] rocketsUsed;

    public final int[] diveTimer;

    public final double[] windLaunch;
    public final byte[] damageKind;
    public final byte[] resistanceAmplifier;
    public final byte[] hasShield;
    public final byte[] freezeImmune;
    public final byte[] fireProtectionLevel;
    public final byte[] respirationLevel;
    public final float[] pathGoalX, pathGoalY, pathGoalZ;
    public final byte[] pathTicks, stuckTicks;
    public final byte[] maceReactTicks, cartReactTicks;
    public final int[] cartThreatId;

    public CrowdState(int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be positive");
        }
        this.capacity = capacity;
        this.paddedCapacity = roundUp(capacity, 32);

        x = new double[paddedCapacity];
        y = new double[paddedCapacity];
        z = new double[paddedCapacity];
        targetX = new double[paddedCapacity];
        targetY = new double[paddedCapacity];
        targetZ = new double[paddedCapacity];
        wanderOriginX = new double[paddedCapacity];
        wanderOriginZ = new double[paddedCapacity];
        wanderRadius = new double[paddedCapacity];

        vx = new float[paddedCapacity];
        vy = new float[paddedCapacity];
        vz = new float[paddedCapacity];
        knockbackVelocityX = new float[paddedCapacity];
        knockbackVelocityZ = new float[paddedCapacity];
        knockbackTicks = new short[paddedCapacity];
        yaw = new float[paddedCapacity];
        pitch = new float[paddedCapacity];
        yawVelocity = new float[paddedCapacity];
        pitchVelocity = new float[paddedCapacity];
        desiredYaw = new float[paddedCapacity];
        desiredPitch = new float[paddedCapacity];
        delayedYaw = new float[paddedCapacity * REACTION_BUFFER_SIZE];
        delayedPitch = new float[paddedCapacity * REACTION_BUFFER_SIZE];

        entityId = new int[paddedCapacity];
        worldIndex = new int[paddedCapacity];
        flags = new int[paddedCapacity];
        personalityGenome = new long[paddedCapacity];
        combatSkillGenome = new long[paddedCapacity];
        scriptPc = new int[paddedCapacity];
        randomState = new int[paddedCapacity];
        targetSlot = new int[paddedCapacity];
        delayCursor = new int[paddedCapacity];
        combatTargetSlot = new int[paddedCapacity];
        combatTargetPlayerId = new int[paddedCapacity];
        shieldObservedTicks = new int[paddedCapacity];
        totemRestockTimer = new int[paddedCapacity];
        totemCharges = new byte[paddedCapacity];
        totemReserve = new byte[paddedCapacity];
        Arrays.fill(combatTargetSlot, -1);
        Arrays.fill(combatTargetPlayerId, -1);
        attackCooldown = new int[paddedCapacity];
        mealCooldown = new int[paddedCapacity];
        focusSlot = new int[paddedCapacity];
        focusPlayerId = new int[paddedCapacity];
        noticeTicks = new int[paddedCapacity];
        scanCooldown = new int[paddedCapacity];
        unseenTicks = new int[paddedCapacity];
        seenX = new double[paddedCapacity];
        seenY = new double[paddedCapacity];
        seenZ = new double[paddedCapacity];
        tactic = new byte[paddedCapacity];
        tacticTicks = new int[paddedCapacity];
        coverHeading = new float[paddedCapacity];
        quickDraw = new byte[paddedCapacity];
        crossbow = new byte[paddedCapacity];
        personas = new int[paddedCapacity];
        habits = new int[paddedCapacity];
        Arrays.fill(coverHeading, Float.NaN);
        strafeMemory = new byte[paddedCapacity];
        shieldHabit = new byte[paddedCapacity];
        alliesNear = new byte[paddedCapacity];
        provokerPlayer = new int[paddedCapacity];
        calmTicks = new int[paddedCapacity];
        enemiesNear = new byte[paddedCapacity];
        Arrays.fill(focusSlot, -1);
        Arrays.fill(focusPlayerId, -1);
        attackCooldownPeriod = new short[paddedCapacity];
        Arrays.fill(attackCooldownPeriod, (short) 12);
        strafeTicks = new int[paddedCapacity];
        hurtTicks = new int[paddedCapacity];
        hurtInvulnTicks = new short[paddedCapacity];
        deathTicks = new int[paddedCapacity];
        wanderPauseTicks = new int[paddedCapacity];
        wanderActionTicks = new int[paddedCapacity];
        wanderDecisionTicks = new int[paddedCapacity];
        wanderLookTicks = new int[paddedCapacity];
        socialTicks = new short[paddedCapacity];
        dirtyEquipmentMask = new int[paddedCapacity];
        itemUseState = new byte[paddedCapacity];
        loadoutId = new short[paddedCapacity];
        Arrays.fill(loadoutId, (short) -1);
        hotbarSlot = new byte[paddedCapacity];
        itemUseTicks = new byte[paddedCapacity];
        health = new float[paddedCapacity];
        attackDamage = new float[paddedCapacity];
        armorPoints = new float[paddedCapacity];
        armorToughness = new float[paddedCapacity];
        protectionEpf = new float[paddedCapacity];
        armorKnockbackResistance = new float[paddedCapacity];
        armorDurability = new short[paddedCapacity * 4];
        armorUnbreaking = new byte[paddedCapacity * 4];
        armorBrokenMask = new byte[paddedCapacity];
        armorJustBrokeMask = new byte[paddedCapacity];
        armorBreakable = new byte[paddedCapacity];
        weaponDamageByHotbar = new float[paddedCapacity * HOTBAR_SIZE];
        weaponCooldownByHotbar = new short[paddedCapacity * HOTBAR_SIZE];
        weaponCritBonusByHotbar = new float[paddedCapacity * HOTBAR_SIZE];
        fireAspectByHotbar = new byte[paddedCapacity * HOTBAR_SIZE];
        knockbackByHotbar = new byte[paddedCapacity * HOTBAR_SIZE];
        sweepingEdgeByHotbar = new byte[paddedCapacity * HOTBAR_SIZE];
        densityByHotbar = new byte[paddedCapacity * HOTBAR_SIZE];
        windBurstByHotbar = new byte[paddedCapacity * HOTBAR_SIZE];
        weaponKindByHotbar = new byte[paddedCapacity * HOTBAR_SIZE];
        strafeSide = new byte[paddedCapacity];
        team = new short[paddedCapacity];
        role = new byte[paddedCapacity];
        scavengedItems = new int[paddedCapacity];
        pose = new short[paddedCapacity];
        reactionTicks = new short[paddedCapacity];
        lastHurt = new float[paddedCapacity];
        fallDistance = new float[paddedCapacity];
        landedFall = new float[paddedCapacity];
        absorption = new float[paddedCapacity];
        fireEpf = new float[paddedCapacity];
        blastEpf = new float[paddedCapacity];
        projectileEpf = new float[paddedCapacity];
        featherFallingEpf = new float[paddedCapacity];
        explosionKnockbackResistance = new float[paddedCapacity];
        fireTicks = new int[paddedCapacity];
        airSupply = new int[paddedCapacity];
        frozenTicks = new int[paddedCapacity];
        fireResistTicks = new int[paddedCapacity];
        regenTicks = new int[paddedCapacity];
        poisonTicks = new int[paddedCapacity];
        witherTicks = new int[paddedCapacity];
        resistanceTicks = new int[paddedCapacity];
        absorptionTicks = new int[paddedCapacity];
        shieldDisabledTicks = new int[paddedCapacity];
        damageEvents = new int[paddedCapacity];
        potsUsed = new byte[paddedCapacity];
        potTimer = new byte[paddedCapacity];
        swings = new byte[paddedCapacity];
        pearlsUsed = new byte[paddedCapacity];
        websUsed = new byte[paddedCapacity];
        pearlTimer = new byte[paddedCapacity];
        cartsUsed = new byte[paddedCapacity];
        cartTimer = new byte[paddedCapacity];
        regearing = new byte[paddedCapacity];
        regearTimer = new short[paddedCapacity];
        regearCooldown = new short[paddedCapacity];
        feintTimer = new byte[paddedCapacity];
        chunkWait = new byte[paddedCapacity];
        feintCooldown = new byte[paddedCapacity];
        webCooldown = new short[paddedCapacity];
        digTimer = new byte[paddedCapacity];
        digStuck = new byte[paddedCapacity];
        digCharged = new byte[paddedCapacity];
        digX = new int[paddedCapacity];
        digY = new int[paddedCapacity];
        digZ = new int[paddedCapacity];
        regearCount = new byte[paddedCapacity];
        creeperTimer = new byte[paddedCapacity];
        creeperMove = new byte[paddedCapacity];
        creepersUsed = new byte[paddedCapacity];
        creepersCarried = new byte[paddedCapacity];
        creeperX = new double[paddedCapacity];
        creeperY = new double[paddedCapacity];
        creeperZ = new double[paddedCapacity];
        potsCarried = new byte[paddedCapacity];
        websCarried = new byte[paddedCapacity];
        foodCarried = new byte[paddedCapacity];
        mealsUsed = new byte[paddedCapacity];
        rank = new byte[paddedCapacity];
        formation = new int[paddedCapacity];
        commandedBy = new int[paddedCapacity];
        shakenTicks = new int[paddedCapacity];
        windCarried = new byte[paddedCapacity];
        windUsed = new int[paddedCapacity];
        windTimer = new int[paddedCapacity];
        guarding = new int[paddedCapacity];
        huntsFliers = new byte[paddedCapacity];
        buffMask = new byte[paddedCapacity];
        buffsCarried = new byte[paddedCapacity];
        buffKind = new byte[paddedCapacity];
        buffsUsed = new int[paddedCapacity];
        buffTimer = new int[paddedCapacity];
        strengthTicks = new int[paddedCapacity];
        speedTicks = new int[paddedCapacity];
        strengthAmplifier = new byte[paddedCapacity];
        speedAmplifier = new byte[paddedCapacity];
        slownessTicks = new int[paddedCapacity];
        weaknessTicks = new int[paddedCapacity];
        jumpBoostTicks = new int[paddedCapacity];
        hasteTicks = new int[paddedCapacity];
        miningFatigueTicks = new int[paddedCapacity];
        slowFallingTicks = new int[paddedCapacity];
        blindnessTicks = new int[paddedCapacity];
        slownessAmplifier = new byte[paddedCapacity];
        weaknessAmplifier = new byte[paddedCapacity];
        jumpBoostAmplifier = new byte[paddedCapacity];
        hasteAmplifier = new byte[paddedCapacity];
        miningFatigueAmplifier = new byte[paddedCapacity];
        rocketsCarried = new byte[paddedCapacity];
        rocketsUsed = new int[paddedCapacity];
        diveTimer = new int[paddedCapacity];
        crystalsCarried = new byte[paddedCapacity];
        anchorsCarried = new byte[paddedCapacity];
        anchorsUsed = new int[paddedCapacity];
        blastKind = new byte[paddedCapacity];
        scripted = new byte[paddedCapacity];
        crystalsUsed = new int[paddedCapacity];
        crystalTimer = new int[paddedCapacity];
        crystalX = new float[paddedCapacity];
        crystalY = new float[paddedCapacity];
        crystalZ = new float[paddedCapacity];
        pearlsCarried = new byte[paddedCapacity];
        cartsCarried = new byte[paddedCapacity];
        arrowsCarried = new byte[paddedCapacity];
        blocksCarried = new byte[paddedCapacity];
        blocksUsed = new byte[paddedCapacity];
        pillarTimer = new byte[paddedCapacity];
        pillarX = new double[paddedCapacity];
        pillarY = new double[paddedCapacity];
        pillarZ = new double[paddedCapacity];
        skillTier = new byte[paddedCapacity];
        arrowsUsed = new byte[paddedCapacity];
        bowTimer = new byte[paddedCapacity];
        shotX = new double[paddedCapacity];
        shotY = new double[paddedCapacity];
        shotZ = new double[paddedCapacity];
        cartX = new double[paddedCapacity];
        cartY = new double[paddedCapacity];
        cartZ = new double[paddedCapacity];
        pearlX = new double[paddedCapacity];
        pearlY = new double[paddedCapacity];
        pearlZ = new double[paddedCapacity];
        hitStreak = new byte[paddedCapacity];
        streakTicks = new byte[paddedCapacity];
        attackerSlot = new int[paddedCapacity];
        cloudCooldown = new int[paddedCapacity];
        poisonAmplifier = new byte[paddedCapacity];
        witherAmplifier = new byte[paddedCapacity];
        regenAmplifier = new byte[paddedCapacity];
        spawnX = new double[paddedCapacity];
        spawnY = new double[paddedCapacity];
        spawnZ = new double[paddedCapacity];
        windLaunch = new double[paddedCapacity];
        damageKind = new byte[paddedCapacity];
        resistanceAmplifier = new byte[paddedCapacity];
        hasShield = new byte[paddedCapacity];
        freezeImmune = new byte[paddedCapacity];
        fireProtectionLevel = new byte[paddedCapacity];
        respirationLevel = new byte[paddedCapacity];
        flameBow = new byte[paddedCapacity];
        invisible = new byte[paddedCapacity];
        innateInvis = new byte[paddedCapacity];
        stunSlamPending = new byte[paddedCapacity];
        rocketBoostTicks = new byte[paddedCapacity];
        pathGoalX = new float[paddedCapacity];
        pathGoalY = new float[paddedCapacity];
        pathGoalZ = new float[paddedCapacity];
        pathTicks = new byte[paddedCapacity];
        stuckTicks = new byte[paddedCapacity];
        maceReactTicks = new byte[paddedCapacity];
        cartReactTicks = new byte[paddedCapacity];
        cartThreatId = new int[paddedCapacity];
        Arrays.fill(attackerSlot, -1);
        Arrays.fill(airSupply, 300);
    }

    public void copyFrom(CrowdState source) {
        copyFrom(source, capacity);
    }

    public void copyFrom(CrowdState source, int slots) {
        if (source.capacity != capacity) {
            throw new IllegalArgumentException("state capacities differ");
        }
        int used = Math.min(paddedCapacity, roundUp(slots, 32));
        System.arraycopy(source.x, 0, x, 0, used);
        System.arraycopy(source.y, 0, y, 0, used);
        System.arraycopy(source.z, 0, z, 0, used);
        System.arraycopy(source.targetX, 0, targetX, 0, used);
        System.arraycopy(source.targetY, 0, targetY, 0, used);
        System.arraycopy(source.targetZ, 0, targetZ, 0, used);
        System.arraycopy(source.wanderOriginX, 0, wanderOriginX, 0, used);
        System.arraycopy(source.wanderOriginZ, 0, wanderOriginZ, 0, used);
        System.arraycopy(source.wanderRadius, 0, wanderRadius, 0, used);
        System.arraycopy(source.vx, 0, vx, 0, used);
        System.arraycopy(source.vy, 0, vy, 0, used);
        System.arraycopy(source.vz, 0, vz, 0, used);
        System.arraycopy(source.knockbackVelocityX, 0, knockbackVelocityX, 0, used);
        System.arraycopy(source.knockbackVelocityZ, 0, knockbackVelocityZ, 0, used);
        System.arraycopy(source.knockbackTicks, 0, knockbackTicks, 0, used);
        System.arraycopy(source.yaw, 0, yaw, 0, used);
        System.arraycopy(source.pitch, 0, pitch, 0, used);
        System.arraycopy(source.yawVelocity, 0, yawVelocity, 0, used);
        System.arraycopy(source.pitchVelocity, 0, pitchVelocity, 0, used);
        System.arraycopy(source.desiredYaw, 0, desiredYaw, 0, used);
        System.arraycopy(source.desiredPitch, 0, desiredPitch, 0, used);
        System.arraycopy(source.delayedYaw, 0, delayedYaw, 0, delayedYaw.length / paddedCapacity * used);
        System.arraycopy(source.delayedPitch, 0, delayedPitch, 0, delayedPitch.length / paddedCapacity * used);
        System.arraycopy(source.entityId, 0, entityId, 0, used);
        System.arraycopy(source.worldIndex, 0, worldIndex, 0, used);
        System.arraycopy(source.flags, 0, flags, 0, used);
        System.arraycopy(source.personalityGenome, 0, personalityGenome, 0, used);
        System.arraycopy(source.combatSkillGenome, 0, combatSkillGenome, 0, used);
        mortal = source.mortal;
        respawnDelayTicks = source.respawnDelayTicks;
        System.arraycopy(source.scriptPc, 0, scriptPc, 0, used);
        System.arraycopy(source.randomState, 0, randomState, 0, used);
        System.arraycopy(source.targetSlot, 0, targetSlot, 0, used);
        System.arraycopy(source.delayCursor, 0, delayCursor, 0, used);
        System.arraycopy(source.combatTargetSlot, 0, combatTargetSlot, 0, used);
        System.arraycopy(source.combatTargetPlayerId, 0, combatTargetPlayerId, 0, used);
        System.arraycopy(source.shieldObservedTicks, 0, shieldObservedTicks, 0, used);
        System.arraycopy(source.totemRestockTimer, 0, totemRestockTimer, 0, used);
        System.arraycopy(source.totemCharges, 0, totemCharges, 0, used);
        System.arraycopy(source.totemReserve, 0, totemReserve, 0, used);
        System.arraycopy(source.attackCooldown, 0, attackCooldown, 0, used);
        System.arraycopy(source.mealCooldown, 0, mealCooldown, 0, used);
        System.arraycopy(source.focusSlot, 0, focusSlot, 0, used);
        System.arraycopy(source.focusPlayerId, 0, focusPlayerId, 0, used);
        System.arraycopy(source.noticeTicks, 0, noticeTicks, 0, used);
        System.arraycopy(source.scanCooldown, 0, scanCooldown, 0, used);
        System.arraycopy(source.unseenTicks, 0, unseenTicks, 0, used);
        System.arraycopy(source.seenX, 0, seenX, 0, used);
        System.arraycopy(source.seenY, 0, seenY, 0, used);
        System.arraycopy(source.seenZ, 0, seenZ, 0, used);
        System.arraycopy(source.tactic, 0, tactic, 0, used);
        System.arraycopy(source.tacticTicks, 0, tacticTicks, 0, used);
        System.arraycopy(source.coverHeading, 0, coverHeading, 0, used);
        System.arraycopy(source.quickDraw, 0, quickDraw, 0, used);
        System.arraycopy(source.crossbow, 0, crossbow, 0, used);
        System.arraycopy(source.personas, 0, personas, 0, used);
        System.arraycopy(source.habits, 0, habits, 0, used);
        System.arraycopy(source.strafeMemory, 0, strafeMemory, 0, used);
        System.arraycopy(source.shieldHabit, 0, shieldHabit, 0, used);
        System.arraycopy(source.alliesNear, 0, alliesNear, 0, used);
        System.arraycopy(source.provokerPlayer, 0, provokerPlayer, 0, used);
        System.arraycopy(source.calmTicks, 0, calmTicks, 0, used);
        System.arraycopy(source.enemiesNear, 0, enemiesNear, 0, used);
        System.arraycopy(source.attackCooldownPeriod, 0, attackCooldownPeriod, 0, used);
        System.arraycopy(source.strafeTicks, 0, strafeTicks, 0, used);
        System.arraycopy(source.hurtTicks, 0, hurtTicks, 0, used);
        System.arraycopy(source.hurtInvulnTicks, 0, hurtInvulnTicks, 0, used);
        System.arraycopy(source.deathTicks, 0, deathTicks, 0, used);
        System.arraycopy(source.wanderPauseTicks, 0, wanderPauseTicks, 0, used);
        System.arraycopy(source.wanderActionTicks, 0, wanderActionTicks, 0, used);
        System.arraycopy(source.wanderDecisionTicks, 0, wanderDecisionTicks, 0, used);
        System.arraycopy(source.wanderLookTicks, 0, wanderLookTicks, 0, used);
        System.arraycopy(source.socialTicks, 0, socialTicks, 0, used);
        System.arraycopy(source.dirtyEquipmentMask, 0, dirtyEquipmentMask, 0, used);
        System.arraycopy(source.itemUseState, 0, itemUseState, 0, used);
        System.arraycopy(source.loadoutId, 0, loadoutId, 0, used);
        System.arraycopy(source.hotbarSlot, 0, hotbarSlot, 0, used);
        System.arraycopy(source.itemUseTicks, 0, itemUseTicks, 0, used);
        System.arraycopy(source.health, 0, health, 0, used);
        System.arraycopy(source.attackDamage, 0, attackDamage, 0, used);
        System.arraycopy(source.armorPoints, 0, armorPoints, 0, used);
        System.arraycopy(source.armorToughness, 0, armorToughness, 0, used);
        System.arraycopy(source.protectionEpf, 0, protectionEpf, 0, used);
        System.arraycopy(source.armorKnockbackResistance, 0, armorKnockbackResistance, 0, used);
        System.arraycopy(source.armorDurability, 0, armorDurability, 0, used * 4);
        System.arraycopy(source.armorUnbreaking, 0, armorUnbreaking, 0, used * 4);
        System.arraycopy(source.armorBrokenMask, 0, armorBrokenMask, 0, used);
        System.arraycopy(source.armorJustBrokeMask, 0, armorJustBrokeMask, 0, used);
        System.arraycopy(source.armorBreakable, 0, armorBreakable, 0, used);
        System.arraycopy(source.weaponDamageByHotbar, 0, weaponDamageByHotbar, 0, weaponDamageByHotbar.length / paddedCapacity * used);
        System.arraycopy(source.weaponCooldownByHotbar, 0, weaponCooldownByHotbar, 0, weaponCooldownByHotbar.length / paddedCapacity * used);
        System.arraycopy(source.weaponCritBonusByHotbar, 0, weaponCritBonusByHotbar, 0, weaponCritBonusByHotbar.length / paddedCapacity * used);
        System.arraycopy(source.fireAspectByHotbar, 0, fireAspectByHotbar, 0, fireAspectByHotbar.length / paddedCapacity * used);
        System.arraycopy(source.knockbackByHotbar, 0, knockbackByHotbar, 0, knockbackByHotbar.length / paddedCapacity * used);
        System.arraycopy(source.sweepingEdgeByHotbar, 0, sweepingEdgeByHotbar, 0, sweepingEdgeByHotbar.length / paddedCapacity * used);
        System.arraycopy(source.densityByHotbar, 0, densityByHotbar, 0, densityByHotbar.length / paddedCapacity * used);
        System.arraycopy(source.windBurstByHotbar, 0, windBurstByHotbar, 0, windBurstByHotbar.length / paddedCapacity * used);
        System.arraycopy(source.weaponKindByHotbar, 0, weaponKindByHotbar, 0, weaponKindByHotbar.length / paddedCapacity * used);
        System.arraycopy(source.strafeSide, 0, strafeSide, 0, used);
        System.arraycopy(source.team, 0, team, 0, used);
        System.arraycopy(source.role, 0, role, 0, used);
        System.arraycopy(source.scavengedItems, 0, scavengedItems, 0, used);
        System.arraycopy(source.pose, 0, pose, 0, used);
        System.arraycopy(source.reactionTicks, 0, reactionTicks, 0, used);
        System.arraycopy(source.lastHurt, 0, lastHurt, 0, used);
        System.arraycopy(source.fallDistance, 0, fallDistance, 0, used);
        System.arraycopy(source.landedFall, 0, landedFall, 0, used);
        System.arraycopy(source.absorption, 0, absorption, 0, used);
        System.arraycopy(source.fireEpf, 0, fireEpf, 0, used);
        System.arraycopy(source.blastEpf, 0, blastEpf, 0, used);
        System.arraycopy(source.projectileEpf, 0, projectileEpf, 0, used);
        System.arraycopy(source.featherFallingEpf, 0, featherFallingEpf, 0, used);
        System.arraycopy(source.explosionKnockbackResistance, 0, explosionKnockbackResistance, 0, used);
        System.arraycopy(source.fireTicks, 0, fireTicks, 0, used);
        System.arraycopy(source.airSupply, 0, airSupply, 0, used);
        System.arraycopy(source.frozenTicks, 0, frozenTicks, 0, used);
        System.arraycopy(source.fireResistTicks, 0, fireResistTicks, 0, used);
        System.arraycopy(source.regenTicks, 0, regenTicks, 0, used);
        System.arraycopy(source.poisonTicks, 0, poisonTicks, 0, used);
        System.arraycopy(source.witherTicks, 0, witherTicks, 0, used);
        System.arraycopy(source.resistanceTicks, 0, resistanceTicks, 0, used);
        System.arraycopy(source.absorptionTicks, 0, absorptionTicks, 0, used);
        System.arraycopy(source.shieldDisabledTicks, 0, shieldDisabledTicks, 0, used);
        System.arraycopy(source.damageEvents, 0, damageEvents, 0, used);
        System.arraycopy(source.potsUsed, 0, potsUsed, 0, used);
        System.arraycopy(source.potTimer, 0, potTimer, 0, used);
        System.arraycopy(source.swings, 0, swings, 0, used);
        System.arraycopy(source.pearlsUsed, 0, pearlsUsed, 0, used);
        System.arraycopy(source.websUsed, 0, websUsed, 0, used);
        System.arraycopy(source.pearlTimer, 0, pearlTimer, 0, used);
        System.arraycopy(source.cartsUsed, 0, cartsUsed, 0, used);
        System.arraycopy(source.cartTimer, 0, cartTimer, 0, used);
        System.arraycopy(source.regearing, 0, regearing, 0, used);
        System.arraycopy(source.regearTimer, 0, regearTimer, 0, used);
        System.arraycopy(source.regearCooldown, 0, regearCooldown, 0, used);
        System.arraycopy(source.feintTimer, 0, feintTimer, 0, used);
        System.arraycopy(source.chunkWait, 0, chunkWait, 0, used);
        System.arraycopy(source.feintCooldown, 0, feintCooldown, 0, used);
        System.arraycopy(source.webCooldown, 0, webCooldown, 0, used);
        System.arraycopy(source.digTimer, 0, digTimer, 0, used);
        System.arraycopy(source.digStuck, 0, digStuck, 0, used);
        System.arraycopy(source.digCharged, 0, digCharged, 0, used);
        System.arraycopy(source.digX, 0, digX, 0, used);
        System.arraycopy(source.digY, 0, digY, 0, used);
        System.arraycopy(source.digZ, 0, digZ, 0, used);
        System.arraycopy(source.regearCount, 0, regearCount, 0, used);
        System.arraycopy(source.creeperTimer, 0, creeperTimer, 0, used);
        System.arraycopy(source.creeperMove, 0, creeperMove, 0, used);
        System.arraycopy(source.creepersUsed, 0, creepersUsed, 0, used);
        System.arraycopy(source.creepersCarried, 0, creepersCarried, 0, used);
        System.arraycopy(source.creeperX, 0, creeperX, 0, used);
        System.arraycopy(source.creeperY, 0, creeperY, 0, used);
        System.arraycopy(source.creeperZ, 0, creeperZ, 0, used);
        System.arraycopy(source.potsCarried, 0, potsCarried, 0, used);
        System.arraycopy(source.websCarried, 0, websCarried, 0, used);
        System.arraycopy(source.foodCarried, 0, foodCarried, 0, used);
        System.arraycopy(source.mealsUsed, 0, mealsUsed, 0, used);
        System.arraycopy(source.rank, 0, rank, 0, used);
        System.arraycopy(source.formation, 0, formation, 0, used);
        System.arraycopy(source.commandedBy, 0, commandedBy, 0, used);
        System.arraycopy(source.shakenTicks, 0, shakenTicks, 0, used);
        System.arraycopy(source.windCarried, 0, windCarried, 0, used);
        System.arraycopy(source.windUsed, 0, windUsed, 0, used);
        System.arraycopy(source.windTimer, 0, windTimer, 0, used);
        System.arraycopy(source.guarding, 0, guarding, 0, used);
        System.arraycopy(source.huntsFliers, 0, huntsFliers, 0, used);
        System.arraycopy(source.buffMask, 0, buffMask, 0, used);
        System.arraycopy(source.buffsCarried, 0, buffsCarried, 0, used);
        System.arraycopy(source.buffKind, 0, buffKind, 0, used);
        System.arraycopy(source.buffsUsed, 0, buffsUsed, 0, used);
        System.arraycopy(source.buffTimer, 0, buffTimer, 0, used);
        System.arraycopy(source.strengthTicks, 0, strengthTicks, 0, used);
        System.arraycopy(source.speedTicks, 0, speedTicks, 0, used);
        System.arraycopy(source.strengthAmplifier, 0, strengthAmplifier, 0, used);
        System.arraycopy(source.speedAmplifier, 0, speedAmplifier, 0, used);
        System.arraycopy(source.slownessTicks, 0, slownessTicks, 0, used);
        System.arraycopy(source.weaknessTicks, 0, weaknessTicks, 0, used);
        System.arraycopy(source.jumpBoostTicks, 0, jumpBoostTicks, 0, used);
        System.arraycopy(source.hasteTicks, 0, hasteTicks, 0, used);
        System.arraycopy(source.miningFatigueTicks, 0, miningFatigueTicks, 0, used);
        System.arraycopy(source.slowFallingTicks, 0, slowFallingTicks, 0, used);
        System.arraycopy(source.blindnessTicks, 0, blindnessTicks, 0, used);
        System.arraycopy(source.slownessAmplifier, 0, slownessAmplifier, 0, used);
        System.arraycopy(source.weaknessAmplifier, 0, weaknessAmplifier, 0, used);
        System.arraycopy(source.jumpBoostAmplifier, 0, jumpBoostAmplifier, 0, used);
        System.arraycopy(source.hasteAmplifier, 0, hasteAmplifier, 0, used);
        System.arraycopy(source.miningFatigueAmplifier, 0, miningFatigueAmplifier, 0, used);
        System.arraycopy(source.rocketsCarried, 0, rocketsCarried, 0, used);
        System.arraycopy(source.rocketsUsed, 0, rocketsUsed, 0, used);
        System.arraycopy(source.diveTimer, 0, diveTimer, 0, used);
        System.arraycopy(source.crystalsCarried, 0, crystalsCarried, 0, used);
        System.arraycopy(source.anchorsCarried, 0, anchorsCarried, 0, used);
        System.arraycopy(source.anchorsUsed, 0, anchorsUsed, 0, used);
        System.arraycopy(source.blastKind, 0, blastKind, 0, used);
        System.arraycopy(source.scripted, 0, scripted, 0, used);
        System.arraycopy(source.crystalsUsed, 0, crystalsUsed, 0, used);
        System.arraycopy(source.crystalTimer, 0, crystalTimer, 0, used);
        System.arraycopy(source.crystalX, 0, crystalX, 0, used);
        System.arraycopy(source.crystalY, 0, crystalY, 0, used);
        System.arraycopy(source.crystalZ, 0, crystalZ, 0, used);
        System.arraycopy(source.pearlsCarried, 0, pearlsCarried, 0, used);
        System.arraycopy(source.cartsCarried, 0, cartsCarried, 0, used);
        System.arraycopy(source.arrowsCarried, 0, arrowsCarried, 0, used);
        System.arraycopy(source.blocksCarried, 0, blocksCarried, 0, used);
        System.arraycopy(source.blocksUsed, 0, blocksUsed, 0, used);
        System.arraycopy(source.pillarTimer, 0, pillarTimer, 0, used);
        System.arraycopy(source.pillarX, 0, pillarX, 0, used);
        System.arraycopy(source.pillarY, 0, pillarY, 0, used);
        System.arraycopy(source.pillarZ, 0, pillarZ, 0, used);
        System.arraycopy(source.skillTier, 0, skillTier, 0, used);
        System.arraycopy(source.arrowsUsed, 0, arrowsUsed, 0, used);
        System.arraycopy(source.bowTimer, 0, bowTimer, 0, used);
        System.arraycopy(source.shotX, 0, shotX, 0, used);
        System.arraycopy(source.shotY, 0, shotY, 0, used);
        System.arraycopy(source.shotZ, 0, shotZ, 0, used);
        System.arraycopy(source.cartX, 0, cartX, 0, used);
        System.arraycopy(source.cartY, 0, cartY, 0, used);
        System.arraycopy(source.cartZ, 0, cartZ, 0, used);
        System.arraycopy(source.pearlX, 0, pearlX, 0, used);
        System.arraycopy(source.pearlY, 0, pearlY, 0, used);
        System.arraycopy(source.pearlZ, 0, pearlZ, 0, used);
        System.arraycopy(source.hitStreak, 0, hitStreak, 0, used);
        System.arraycopy(source.streakTicks, 0, streakTicks, 0, used);
        System.arraycopy(source.attackerSlot, 0, attackerSlot, 0, used);
        System.arraycopy(source.cloudCooldown, 0, cloudCooldown, 0, used);
        System.arraycopy(source.poisonAmplifier, 0, poisonAmplifier, 0, used);
        System.arraycopy(source.witherAmplifier, 0, witherAmplifier, 0, used);
        System.arraycopy(source.regenAmplifier, 0, regenAmplifier, 0, used);
        System.arraycopy(source.spawnX, 0, spawnX, 0, used);
        System.arraycopy(source.spawnY, 0, spawnY, 0, used);
        System.arraycopy(source.spawnZ, 0, spawnZ, 0, used);
        System.arraycopy(source.windLaunch, 0, windLaunch, 0, used);
        System.arraycopy(source.damageKind, 0, damageKind, 0, used);
        System.arraycopy(source.resistanceAmplifier, 0, resistanceAmplifier, 0, used);
        System.arraycopy(source.hasShield, 0, hasShield, 0, used);
        System.arraycopy(source.freezeImmune, 0, freezeImmune, 0, used);
        System.arraycopy(source.fireProtectionLevel, 0, fireProtectionLevel, 0, used);
        System.arraycopy(source.respirationLevel, 0, respirationLevel, 0, used);
        System.arraycopy(source.flameBow, 0, flameBow, 0, used);
        System.arraycopy(source.invisible, 0, invisible, 0, used);
        System.arraycopy(source.innateInvis, 0, innateInvis, 0, used);
        System.arraycopy(source.stunSlamPending, 0, stunSlamPending, 0, used);
        System.arraycopy(source.rocketBoostTicks, 0, rocketBoostTicks, 0, used);
        System.arraycopy(source.pathGoalX, 0, pathGoalX, 0, used);
        System.arraycopy(source.pathGoalY, 0, pathGoalY, 0, used);
        System.arraycopy(source.pathGoalZ, 0, pathGoalZ, 0, used);
        System.arraycopy(source.pathTicks, 0, pathTicks, 0, used);
        System.arraycopy(source.stuckTicks, 0, stuckTicks, 0, used);
        System.arraycopy(source.maceReactTicks, 0, maceReactTicks, 0, used);
        System.arraycopy(source.cartReactTicks, 0, cartReactTicks, 0, used);
        System.arraycopy(source.cartThreatId, 0, cartThreatId, 0, used);
    }

    public static float wrapDegrees(float degrees) {
        float wrapped = degrees % 360.0f;
        if (wrapped >= 180.0f) {
            wrapped -= 360.0f;
        }
        if (wrapped < -180.0f) {
            wrapped += 360.0f;
        }
        return wrapped;
    }

    private static int roundUp(int value, int multiple) {
        return (value + multiple - 1) & -multiple;
    }

    public void provoke(int slot, int playerEntityId) {
        provokerPlayer[slot] = playerEntityId;
        calmTicks[slot] = CALM_TICKS;
    }
}
