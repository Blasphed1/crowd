package dev.smp.crowdsim.net;

import dev.smp.crowdsim.ai.ActorSpatialGrid;
import dev.smp.crowdsim.state.CrowdState;
import dev.smp.crowdsim.combat.DeathRules;
public final class ViewerScheduler {
    private final int[] heapSlots;
    private final double[] heapScores;
    private final boolean[] selected;
    private final int[] visibleStamp;
    private int stamp;
    private int lastCandidateCount;
    private int heapSize;
    private double scoreLookX, scoreLookZ, trackingRadiusSquared;

    public ViewerScheduler(int actorCapacity) {
        if (actorCapacity <= 0 || actorCapacity > ViewerState.MAX_VISIBLE_CAP) {
            throw new IllegalArgumentException("actor capacity must be between 1 and " + ViewerState.MAX_VISIBLE_CAP);
        }
        heapSlots = new int[actorCapacity];
        heapScores = new double[actorCapacity];
        selected = new boolean[actorCapacity];
        visibleStamp = new int[actorCapacity];
    }

    public void update(ViewerState viewer, CrowdState actors, int activeCount, long tick) {
        update(viewer, actors, activeCount, null, tick);
    }

    public int lastCandidateCount() { return lastCandidateCount; }

    public void update(ViewerState viewer, CrowdState actors, int activeCount, ActorSpatialGrid grid, long tick) {
        viewer.spawnCount = viewer.removedCount = viewer.updateCount = viewer.animateCount = viewer.poseUpdateCount = 0;
        viewer.equipmentUpdateCount = viewer.itemUseUpdateCount = 0;
        viewer.budget.advance(tick);
        lastCandidateCount = 0;
        if (grid != null && viewer.visibleCap >= activeCount) {
            updateSpatialFullScene(viewer, actors, activeCount, grid, tick);
            return;
        }
        if (viewer.visibleCap >= activeCount) {
            updateFullScene(viewer, actors, activeCount, tick);
            return;
        }
        stamp++;
        if (stamp == 0) { java.util.Arrays.fill(visibleStamp, 0); stamp = 1; }
        for (int i = 0; i < viewer.visibleCount; i++) {
            int slot = viewer.visibleSlot(i);
            if (slot >= 0 && slot < actors.capacity) {
                visibleStamp[slot] = stamp;
                selected[slot] = false;
            }
        }

        configureScoring(viewer, grid);
        heapSize = 0;
        if (grid == null) {
            for (int slot = 0; slot < activeCount; slot++) scoreCandidate(viewer, actors, slot);
        } else {
            visitGridCandidates(viewer, actors, grid, activeCount);
        }
        int size = heapSize;
        boolean hasNewCandidate = false;
        for (int i = 0; i < size; i++) if (visibleStamp[heapSlots[i]] != stamp) { hasNewCandidate = true; break; }
        if (hasNewCandidate) sortByPriority(size);
        for (int i = 0; i < size; i++) selected[heapSlots[i]] = true;

        int nextCount = 0;
        for (int i = 0; i < viewer.visibleCount; i++) {
            int slot = viewer.visibleSlot(i), id = viewer.visibleEntityId(i);
            if (slot >= 0 && slot < actors.capacity && selected[slot]) {
                viewer.setNextVisible(nextCount++, slot, id);
                if (viewer.lastSentTick[slot] == Long.MIN_VALUE) viewer.lastSentTick[slot] = tick;
                emitUpdateIfDue(viewer, actors, slot, id, tick);
                continue;
            }
            if (viewer.budget.canSpend(tick, PacketByteEstimator.REMOVE_BYTES)) {
                viewer.removeEntityIds[viewer.removedCount++] = id;
                viewer.budget.spend(tick, PacketByteEstimator.REMOVE_BYTES);
            } else {
                viewer.setNextVisible(nextCount++, slot, id);
                if (slot >= 0 && slot < actors.capacity) selected[slot] = false;
            }
        }

        for (int i = 0; i < size && nextCount < viewer.visibleCap; i++) {
            int slot = heapSlots[i], id = actors.entityId[slot];
            if (visibleStamp[slot] != stamp && (viewer.budget.canSpend(tick, PacketByteEstimator.SPAWN_BYTES)
                    || huntingNow(viewer, actors, slot))) {
                viewer.setNextVisible(nextCount++, slot, id);
                viewer.spawnEntityIds[viewer.spawnCount++] = id;
                viewer.lastSentTick[slot] = tick;
                viewer.lastPose[slot] = poseState(actors, slot);
                viewer.lastHotbar[slot] = actors.hotbarSlot[slot];
                viewer.lastItemUse[slot] = actors.itemUseState[slot];
                viewer.budget.spend(tick, PacketByteEstimator.SPAWN_BYTES);
            }
        }
        for (int i = 0; i < nextCount; i++) {
            int slot = viewer.nextVisibleSlot(i);
            if (slot < 0 || slot >= viewer.actorCapacity) continue;
            byte pose = poseState(actors, slot);
            if (viewer.lastPose[slot] != pose && viewer.budget.canSpend(tick, PacketByteEstimator.POSE_BYTES)) {
                viewer.poseUpdateEntityIds[viewer.poseUpdateCount++] = viewer.nextVisibleEntityId(i);
                viewer.lastPose[slot] = pose;
                viewer.budget.spend(tick, PacketByteEstimator.POSE_BYTES);
            }
            emitEquipmentAndUse(viewer, actors, slot, viewer.nextVisibleEntityId(i), tick);
            if (slot >= 0 && (actors.flags[slot] & (CrowdState.ATTACK_INTENT | CrowdState.ANIMATE_INTENT)) != 0
                    && viewer.budget.canSpend(tick, PacketByteEstimator.ANIMATE_BYTES)) {
                viewer.animateEntityIds[viewer.animateCount++] = actors.entityId[slot];
                viewer.budget.spend(tick, PacketByteEstimator.ANIMATE_BYTES);
            }
        }
        viewer.visibleCount = nextCount;
        for (int i = 0; i < viewer.actorCapacity; i++) viewer.workingVisibleIds[i] = i < nextCount ? viewer.nextVisibleEntityId(i) : 0;
        viewer.publishVisibleIds();
        viewer.estimatedBytesPerSecond = viewer.budget.estimatedBytesPerSecond();
    }

    private void updateFullScene(ViewerState viewer, CrowdState actors, int activeCount, long tick) {
        stamp++;
        if (stamp == 0) { java.util.Arrays.fill(visibleStamp, 0); stamp = 1; }
        for (int i = 0; i < viewer.visibleCount; i++) {
            int slot = viewer.visibleSlot(i);
            if (slot >= 0 && slot < actors.capacity) visibleStamp[slot] = stamp;
        }

        int nextCount = 0;
        for (int i = 0; i < viewer.visibleCount; i++) {
            int slot = viewer.visibleSlot(i), id = viewer.visibleEntityId(i);
            boolean stillActive = slot >= 0 && slot < activeCount
                    && (actors.flags[slot] & CrowdState.ACTIVE) != 0
                    && actors.worldIndex[slot] == viewer.worldIndex;
            if (stillActive) {
                viewer.setNextVisible(nextCount++, slot, id);
                if (viewer.lastSentTick[slot] == Long.MIN_VALUE) viewer.lastSentTick[slot] = tick;
                emitUpdateIfDue(viewer, actors, slot, id, tick);
                emitPoseAnimation(viewer, actors, slot, id, tick);
                emitEquipmentAndUse(viewer, actors, slot, id, tick);
            } else if (viewer.budget.canSpend(tick, PacketByteEstimator.REMOVE_BYTES)) {
                viewer.removeEntityIds[viewer.removedCount++] = id;
                viewer.budget.spend(tick, PacketByteEstimator.REMOVE_BYTES);
            } else {
                viewer.setNextVisible(nextCount++, slot, id);
            }
        }

        for (int slot = 0; slot < activeCount && nextCount < viewer.visibleCap; slot++) {
            if ((actors.flags[slot] & CrowdState.ACTIVE) == 0 || actors.worldIndex[slot] != viewer.worldIndex
                    || visibleStamp[slot] == stamp) continue;
            if (viewer.budget.canSpend(tick, PacketByteEstimator.SPAWN_BYTES)) {
                int id = actors.entityId[slot];
                viewer.setNextVisible(nextCount++, slot, id);
                viewer.spawnEntityIds[viewer.spawnCount++] = id;
                viewer.lastSentTick[slot] = tick;
                viewer.lastPose[slot] = poseState(actors, slot);
                viewer.lastHotbar[slot] = actors.hotbarSlot[slot];
                viewer.lastItemUse[slot] = actors.itemUseState[slot];
                viewer.budget.spend(tick, PacketByteEstimator.SPAWN_BYTES);
                emitPoseAnimation(viewer, actors, slot, id, tick);
            }
        }
        publish(viewer, nextCount);
    }

    private void updateSpatialFullScene(ViewerState viewer, CrowdState actors, int activeCount,
                                        ActorSpatialGrid grid, long tick) {        stamp++;
        if (stamp == 0) { java.util.Arrays.fill(visibleStamp, 0); stamp = 1; }
        for (int i = 0; i < viewer.visibleCount; i++) {
            int slot = viewer.visibleSlot(i);
            if (slot >= 0 && slot < actors.capacity) {
                visibleStamp[slot] = stamp;
                selected[slot] = false;
            }
        }
        heapSize = 0;
        collectGridCandidates(viewer, actors, activeCount, grid);

        int nextCount = 0;
        for (int i = 0; i < viewer.visibleCount; i++) {
            int slot = viewer.visibleSlot(i), id = viewer.visibleEntityId(i);
            if (slot >= 0 && slot < actors.capacity && selected[slot]) {
                viewer.setNextVisible(nextCount++, slot, id);
                if (viewer.lastSentTick[slot] == Long.MIN_VALUE) viewer.lastSentTick[slot] = tick;
                emitUpdateIfDue(viewer, actors, slot, id, tick);
                emitPoseAnimation(viewer, actors, slot, id, tick);
                emitEquipmentAndUse(viewer, actors, slot, id, tick);
            } else if (viewer.budget.canSpend(tick, PacketByteEstimator.REMOVE_BYTES)) {
                viewer.removeEntityIds[viewer.removedCount++] = id;
                viewer.budget.spend(tick, PacketByteEstimator.REMOVE_BYTES);
            } else {
                viewer.setNextVisible(nextCount++, slot, id);
            }
        }

        for (int i = 0; i < heapSize && nextCount < viewer.visibleCap; i++) {
            int slot = heapSlots[i];
            if (visibleStamp[slot] == stamp || !viewer.budget.canSpend(tick, PacketByteEstimator.SPAWN_BYTES)) continue;
            int id = actors.entityId[slot];
            viewer.setNextVisible(nextCount++, slot, id);
            viewer.spawnEntityIds[viewer.spawnCount++] = id;
            viewer.lastSentTick[slot] = tick;
            viewer.lastPose[slot] = poseState(actors, slot);
            viewer.lastHotbar[slot] = actors.hotbarSlot[slot];
            viewer.lastItemUse[slot] = actors.itemUseState[slot];
            viewer.budget.spend(tick, PacketByteEstimator.SPAWN_BYTES);
            emitPoseAnimation(viewer, actors, slot, id, tick);
        }
        for (int i = 0; i < nextCount; i++) {
            int slot = viewer.nextVisibleSlot(i);
            if (slot < 0 || slot >= viewer.actorCapacity) continue;
            byte pose = poseState(actors, slot);
            if (viewer.lastPose[slot] != pose && viewer.budget.canSpend(tick, PacketByteEstimator.POSE_BYTES)) {
                viewer.poseUpdateEntityIds[viewer.poseUpdateCount++] = viewer.nextVisibleEntityId(i);
                viewer.lastPose[slot] = pose;
                viewer.budget.spend(tick, PacketByteEstimator.POSE_BYTES);
            }
            emitEquipmentAndUse(viewer, actors, slot, viewer.nextVisibleEntityId(i), tick);
        }
        publish(viewer, nextCount);
    }

    private void configureScoring(ViewerState viewer, ActorSpatialGrid grid) {
        double lx = viewer.lookX, lz = viewer.lookZ;
        double length = Math.sqrt(lx * lx + lz * lz);
        if (length < 1.0e-9) { lx = 0.0; lz = 1.0; length = 1.0; }
        scoreLookX = lx / length;
        scoreLookZ = lz / length;
        trackingRadiusSquared = grid == null ? Double.POSITIVE_INFINITY : viewer.trackingRadius * viewer.trackingRadius;
    }

    private void scoreCandidate(ViewerState viewer, CrowdState actors, int slot) {
        if ((actors.flags[slot] & CrowdState.ACTIVE) == 0 || actors.worldIndex[slot] != viewer.worldIndex) return;

        if ((actors.flags[slot] & CrowdState.DEAD) != 0
                && DeathRules.bodyGone(actors.deathTicks[slot], actors.respawnDelayTicks)) return;
        double dx = actors.x[slot] - viewer.x, dz = actors.z[slot] - viewer.z;
        double distanceSquared = dx * dx + dz * dz;
        if (distanceSquared > trackingRadiusSquared) return;
        lastCandidateCount++;

        double weighed = visibleStamp[slot] == stamp ? distanceSquared * 0.7 : distanceSquared;

        if (hunting(viewer, actors, slot, distanceSquared)) weighed = distanceSquared * 1.0e-4;
        double score = -weighed;
        if (heapSize < viewer.visibleCap) {
            heapSlots[heapSize] = slot;
            heapScores[heapSize] = score;
            siftUp(heapSize++);
        } else if (score > heapScores[0]) {
            heapSlots[0] = slot;
            heapScores[0] = score;
            siftDownLimit(0, viewer.visibleCap);
        }
    }

    public static final double THREAT_RANGE = 40.0;
    private static boolean hunting(ViewerState viewer, CrowdState actors, int slot, double distanceSquared) {
        return viewer.playerEntityId >= 0 && actors.focusPlayerId[slot] == viewer.playerEntityId
                && (actors.flags[slot] & CrowdState.DEAD) == 0 && distanceSquared <= THREAT_RANGE * THREAT_RANGE;
    }

    private static boolean huntingNow(ViewerState viewer, CrowdState actors, int slot) {
        double dx = actors.x[slot] - viewer.x, dz = actors.z[slot] - viewer.z;
        return hunting(viewer, actors, slot, dx * dx + dz * dz);
    }

    private void visitGridCandidates(ViewerState viewer, CrowdState actors, ActorSpatialGrid grid, int activeCount) {
        double radius = viewer.trackingRadius;
        int minX = ActorSpatialGrid.cell(viewer.x - radius), maxX = ActorSpatialGrid.cell(viewer.x + radius);
        int minZ = ActorSpatialGrid.cell(viewer.z - radius), maxZ = ActorSpatialGrid.cell(viewer.z + radius);
        for (int cellX = minX; cellX <= maxX; cellX++) {
            for (int cellZ = minZ; cellZ <= maxZ; cellZ++) {
                for (int slot = grid.firstInCell(viewer.worldIndex, cellX, cellZ); slot >= 0;
                     slot = grid.nextInCell(slot)) {
                    if (slot < activeCount) scoreCandidate(viewer, actors, slot);
                }
            }
        }
    }

    private void collectGridCandidates(ViewerState viewer, CrowdState actors, int activeCount, ActorSpatialGrid grid) {
        double radius = viewer.trackingRadius, radiusSquared = radius * radius;
        int minX = ActorSpatialGrid.cell(viewer.x - radius), maxX = ActorSpatialGrid.cell(viewer.x + radius);
        int minZ = ActorSpatialGrid.cell(viewer.z - radius), maxZ = ActorSpatialGrid.cell(viewer.z + radius);
        for (int cellX = minX; cellX <= maxX; cellX++) {
            for (int cellZ = minZ; cellZ <= maxZ; cellZ++) {
                for (int actor = grid.firstInCell(viewer.worldIndex, cellX, cellZ); actor >= 0;
                     actor = grid.nextInCell(actor)) {
                    if (actor >= activeCount || (actors.flags[actor] & CrowdState.ACTIVE) == 0) continue;
                    double dx = actors.x[actor] - viewer.x, dz = actors.z[actor] - viewer.z;
                    if (dx * dx + dz * dz > radiusSquared) continue;
                    selected[actor] = true;
                    heapSlots[heapSize++] = actor;
                    lastCandidateCount++;
                }
            }
        }
    }

    private static void emitPoseAnimation(ViewerState viewer, CrowdState actors, int slot, int id, long tick) {
        byte pose = poseState(actors, slot);
        if (viewer.lastPose[slot] != pose && viewer.budget.canSpend(tick, PacketByteEstimator.POSE_BYTES)) {
            viewer.poseUpdateEntityIds[viewer.poseUpdateCount++] = id;
            viewer.lastPose[slot] = pose;
            viewer.budget.spend(tick, PacketByteEstimator.POSE_BYTES);
        }
        if ((actors.flags[slot] & (CrowdState.ATTACK_INTENT | CrowdState.ANIMATE_INTENT)) != 0
                && viewer.budget.canSpend(tick, PacketByteEstimator.ANIMATE_BYTES)) {
            viewer.animateEntityIds[viewer.animateCount++] = id;
            viewer.budget.spend(tick, PacketByteEstimator.ANIMATE_BYTES);
        }
    }

    private static byte poseState(CrowdState actors, int slot) {
        int flags = actors.flags[slot];
        if ((flags & CrowdState.DEAD) != 0) return 2;
        if ((flags & CrowdState.GLIDING) != 0) return 3;
        return (byte) ((flags & CrowdState.CROUCHING) != 0 ? 1 : 0);
    }

    private static void emitEquipmentAndUse(ViewerState viewer, CrowdState actors, int slot, int id, long tick) {
        byte hotbar = actors.hotbarSlot[slot];
        if (viewer.lastHotbar[slot] != hotbar && viewer.budget.canSpend(tick, PacketByteEstimator.EQUIPMENT_BYTES)) {
            int index = viewer.equipmentUpdateCount++;
            viewer.equipmentUpdateEntityIds[index] = id;
            viewer.equipmentHotbarSlots[index] = hotbar;
            viewer.lastHotbar[slot] = hotbar;
            viewer.budget.spend(tick, PacketByteEstimator.EQUIPMENT_BYTES);
        }
        byte use = actors.itemUseState[slot];
        if (viewer.lastItemUse[slot] != use && viewer.budget.canSpend(tick, PacketByteEstimator.ITEM_USE_BYTES)) {
            int index = viewer.itemUseUpdateCount++;
            viewer.itemUseUpdateEntityIds[index] = id;
            viewer.itemUseStates[index] = use;
            viewer.lastItemUse[slot] = use;
            viewer.budget.spend(tick, PacketByteEstimator.ITEM_USE_BYTES);
        }
    }

    private static void emitUpdateIfDue(ViewerState viewer, CrowdState actors, int slot, int id, long tick) {
        double dx = actors.x[slot] - viewer.x, dz = actors.z[slot] - viewer.z;
        double distanceSquared = dx * dx + dz * dz;
        double lookX = viewer.lookX, lookZ = viewer.lookZ;
        double lookLengthSquared = lookX * lookX + lookZ * lookZ;
        if (lookLengthSquared < 1.0e-18) { lookX = 0.0; lookZ = 1.0; lookLengthSquared = 1.0; }
        double dot = dx * lookX + dz * lookZ;
        boolean inCone = dot > 0.0 && dot * dot >= 0.4225 * distanceSquared * lookLengthSquared;

        boolean hunter = hunting(viewer, actors, slot, distanceSquared);
        boolean airborne = (actors.flags[slot] & CrowdState.GLIDING) != 0
                || actors.diveTimer[slot] > 0
                || (actors.rocketBoostTicks[slot] & 0xff) > 0
                || ((actors.flags[slot] & CrowdState.GROUNDED) == 0 && Math.abs(actors.vy[slot]) > 0.05f);
        boolean smooth = hunter || airborne || viewer.visibleCount <= 128;
        long cadence = smooth ? 1 : UpdateCadence.ticks(distanceSquared, inCone);
        if (tick - viewer.lastSentTick[slot] >= cadence
                && (hunter || airborne || viewer.budget.canSpend(tick, PacketByteEstimator.MOVE_AND_HEAD_BYTES))) {
            viewer.updateEntityIds[viewer.updateCount++] = id;
            viewer.budget.spend(tick, PacketByteEstimator.MOVE_AND_HEAD_BYTES);
            viewer.lastSentTick[slot] = tick;
        }
    }

    private static void publish(ViewerState viewer, int nextCount) {
        viewer.visibleCount = nextCount;
        viewer.publishVisibleIds();
        viewer.estimatedBytesPerSecond = viewer.budget.estimatedBytesPerSecond();
    }

    private void siftUp(int index) {
        while (index > 0) {
            int parent = (index - 1) >>> 1;
            if (heapScores[parent] <= heapScores[index]) break;
            swap(parent, index); index = parent;
        }
    }
    private void swap(int a, int b) {
        int si = heapSlots[a]; heapSlots[a] = heapSlots[b]; heapSlots[b] = si;
        double sd = heapScores[a]; heapScores[a] = heapScores[b]; heapScores[b] = sd;
    }
    private void sortByPriority(int size) {
        for (int end = size - 1; end > 0; end--) {
            swap(0, end);
            siftDownLimit(0, end);
        }
    }
    private void siftDownLimit(int index, int limit) {
        while (true) {
            int left = index * 2 + 1;
            if (left >= limit) return;
            int smallest = left, right = left + 1;
            if (right < limit && heapScores[right] < heapScores[left]) smallest = right;
            if (heapScores[index] <= heapScores[smallest]) return;
            swap(index, smallest); index = smallest;
        }
    }
}
