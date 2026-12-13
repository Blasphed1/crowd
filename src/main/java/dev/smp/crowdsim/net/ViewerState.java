package dev.smp.crowdsim.net;

import dev.smp.crowdsim.NpcRuntime;
public final class ViewerState {
    public static final int MAX_VISIBLE_CAP = NpcRuntime.MAX_CAPACITY;
    public final int actorCapacity;
    public int visibleCap;
    private double bandwidthMultiplier = 1.0;
    public int worldIndex;
    public double x, y, z;
    public double trackingRadius = 160.0;

    public int playerEntityId = -1;
    public double lookX, lookZ;
    public int visibleCount, spawnCount, removedCount, updateCount, animateCount, poseUpdateCount;
    public int equipmentUpdateCount, itemUseUpdateCount;
    public long estimatedBytesPerSecond;
    private final int[] visibleIdsA;
    private final int[] visibleIdsB;
    private volatile int[] publishedVisibleIds;
    public int[] workingVisibleIds;    private int[] visibleSlots;
    private int[] nextVisibleSlots;
    private int[] visibleEntityIds;
    private final int[] visibleIndexBySlot;
    private int[] nextVisibleEntityIds;
    public final byte[] lastPose;    public final byte[] lastHotbar, lastItemUse;    public final int[] spawnEntityIds;    public final int[] removeEntityIds;    public final int[] updateEntityIds;    public final int[] animateEntityIds;    public final int[] poseUpdateEntityIds;    public final int[] equipmentUpdateEntityIds, itemUseUpdateEntityIds;    public final byte[] equipmentHotbarSlots, itemUseStates;    public final long[] lastSentTick;    public final PacketBudget budget = new PacketBudget();
    public ViewerState(int actorCapacity) {
        if (actorCapacity <= 0 || actorCapacity > MAX_VISIBLE_CAP) {
            throw new IllegalArgumentException("actor capacity must be between 1 and " + MAX_VISIBLE_CAP);
        }
        this.actorCapacity = actorCapacity;
        visibleCap = actorCapacity;
        visibleIdsA = new int[actorCapacity];
        visibleIdsB = new int[actorCapacity];
        publishedVisibleIds = visibleIdsA;
        workingVisibleIds = visibleIdsB;
        visibleSlots = new int[actorCapacity];
        nextVisibleSlots = new int[actorCapacity];
        visibleEntityIds = new int[actorCapacity];
        visibleIndexBySlot = new int[actorCapacity];
        nextVisibleEntityIds = new int[actorCapacity];
        lastPose = new byte[actorCapacity];
        lastHotbar = new byte[actorCapacity];
        lastItemUse = new byte[actorCapacity];
        java.util.Arrays.fill(lastHotbar, (byte) -1);
        java.util.Arrays.fill(lastItemUse, (byte) -1);
        spawnEntityIds = new int[actorCapacity];
        removeEntityIds = new int[actorCapacity];
        updateEntityIds = new int[actorCapacity];
        animateEntityIds = new int[actorCapacity];
        poseUpdateEntityIds = new int[actorCapacity];
        equipmentUpdateEntityIds = new int[actorCapacity];
        itemUseUpdateEntityIds = new int[actorCapacity];
        equipmentHotbarSlots = new byte[actorCapacity];
        itemUseStates = new byte[actorCapacity];
        lastSentTick = new long[actorCapacity];
        java.util.Arrays.fill(lastSentTick, Long.MIN_VALUE);
        budget.setMaxBytesPerSecond(PacketByteEstimator.budgetForVisibleCap(visibleCap, bandwidthMultiplier));
    }

    public void setVisibleCap(int cap) {
        if (cap < 1 || cap > actorCapacity) {
            throw new IllegalArgumentException("visible cap must be between 1 and " + actorCapacity);
        }
        visibleCap = cap;
        budget.setMaxBytesPerSecond(PacketByteEstimator.budgetForVisibleCap(cap, bandwidthMultiplier));
    }

    public static boolean showNames(int visible, boolean shown, int limit) {        if (limit <= 0) return true;
        return shown ? visible <= limit : visible <= limit * 3 / 4;
    }

    public void setBandwidthMultiplier(double multiplier) {
        if (!Double.isFinite(multiplier) || multiplier < 0.25 || multiplier > 8.0)
            throw new IllegalArgumentException("bandwidth multiplier must be 0.25..8.0");
        bandwidthMultiplier = multiplier;
        budget.setMaxBytesPerSecond(PacketByteEstimator.budgetForVisibleCap(visibleCap, bandwidthMultiplier));
    }

    public boolean isVisibleEntityId(int entityId) {
        int[] ids = publishedVisibleIds;
        for (int i = 0; i < visibleCount; i++) if (ids[i] == entityId) return true;
        return false;
    }

    public boolean isVisible(int slot, int entityId) {        int index = visibleIndexBySlot[slot];
        return index < visibleCount && visibleSlots[index] == slot && visibleEntityIds[index] == entityId;
    }

    public int updatedActorId(int index) { return updateEntityIds[index]; }
    public int spawnedActorId(int index) { return spawnEntityIds[index]; }
    public int removedActorId(int index) { return removeEntityIds[index]; }
    public int animatedActorId(int index) { return animateEntityIds[index]; }
    public int poseUpdateActorId(int index) { return poseUpdateEntityIds[index]; }
    public int equipmentUpdateActorId(int index) { return equipmentUpdateEntityIds[index]; }
    public byte equipmentHotbarSlot(int index) { return equipmentHotbarSlots[index]; }
    public int itemUseUpdateActorId(int index) { return itemUseUpdateEntityIds[index]; }
    public byte itemUseState(int index) { return itemUseStates[index]; }
    public int visibleEntityId(int index) { return visibleEntityIds[index]; }
    public int visibleSlot(int index) { return visibleSlots[index]; }

    public void publishVisibleIds() {        int[] old = publishedVisibleIds;
        publishedVisibleIds = workingVisibleIds;
        workingVisibleIds = old;
        old = visibleSlots; visibleSlots = nextVisibleSlots; nextVisibleSlots = old;
        old = visibleEntityIds; visibleEntityIds = nextVisibleEntityIds; nextVisibleEntityIds = old;
        for (int i = 0; i < visibleCount; i++) visibleIndexBySlot[visibleSlots[i]] = i;
    }

    public void publishEmpty() {        visibleCount = 0;
        java.util.Arrays.fill(workingVisibleIds, 0);
        publishVisibleIds();
    }

    public void setNextVisible(int index, int slot, int entityId) {        nextVisibleSlots[index] = slot;
        nextVisibleEntityIds[index] = entityId;
        workingVisibleIds[index] = entityId;
    }
    public int nextVisibleSlot(int index) { return nextVisibleSlots[index]; }    public int nextVisibleEntityId(int index) { return nextVisibleEntityIds[index]; }}
