package dev.smp.crowdsim.world;

import java.util.concurrent.atomic.AtomicReferenceArray;

public final class CollisionWorldCache {
    private static final int TABLE_SIZE = 8_192;
    private static final int TABLE_MASK = TABLE_SIZE - 1;
    private static final Entry TOMBSTONE = new Entry(0L, null, true);
    private final AtomicReferenceArray<Entry> chunks = new AtomicReferenceArray<>(TABLE_SIZE);

    public void putChunk(int chunkX, int chunkZ, BitPackedChunkCache cache) {
        put(chunkKey(chunkX, chunkZ), cache);
    }

    public void removeChunk(int chunkX, int chunkZ) {
        long key = chunkKey(chunkX, chunkZ);
        int slot = find(key);
        if (slot >= 0) {
            chunks.set(slot, TOMBSTONE);
        }
    }

    public BitPackedChunkCache chunk(int chunkX, int chunkZ) {
        int slot = find(chunkKey(chunkX, chunkZ));
        Entry entry = slot < 0 ? null : chunks.get(slot);
        return entry == null ? null : entry.cache;
    }

    public CollisionKind getBlock(int worldX, int y, int worldZ) {
        BitPackedChunkCache chunk = chunk(worldX >> 4, worldZ >> 4);
        return chunk == null ? null : chunk.get(worldX & 15, y, worldZ & 15);
    }

    public boolean isSolid(int worldX, int y, int worldZ) {
        return getBlock(worldX, y, worldZ) == CollisionKind.SOLID;
    }

    public boolean isHazard(int worldX, int y, int worldZ) {
        return getBlock(worldX, y, worldZ) == CollisionKind.HAZARD;
    }

    public boolean isFluid(int worldX, int y, int worldZ) {
        return getBlock(worldX, y, worldZ) == CollisionKind.FLUID;
    }

    public void replaceSection(int chunkX, int chunkZ, int sectionMinY, byte[] sectionKinds) {
        long key = chunkKey(chunkX, chunkZ);
        int slot = find(key);
        Entry entry = slot < 0 ? null : chunks.get(slot);
        if (entry == null || sectionMinY >= entry.cache.maxYExclusive()
                || sectionMinY + 16 <= entry.cache.minY()) {
            return;
        }
        chunks.set(slot, new Entry(key, entry.cache.withSection(sectionMinY, sectionKinds), false));
    }

    public void updateBlock(int worldX, int y, int worldZ, CollisionKind kind) {
        int chunkX = worldX >> 4;
        int chunkZ = worldZ >> 4;
        long key = chunkKey(chunkX, chunkZ);
        int slot = find(key);
        Entry entry = slot < 0 ? null : chunks.get(slot);
        BitPackedChunkCache old = entry == null ? null : entry.cache;
        if (old != null && y >= old.minY() && y < old.maxYExclusive()) {
            chunks.set(slot, new Entry(key, old.withBlock(worldX & 15, y, worldZ & 15, kind), false));
        }
    }

    public int heightAt(int worldX, int worldZ) {
        BitPackedChunkCache chunk = chunk(worldX >> 4, worldZ >> 4);
        return chunk == null ? Integer.MIN_VALUE : chunk.heightAt(worldX & 15, worldZ & 15);
    }

    public int surfaceHeightAt(int worldX, int worldZ) {
        BitPackedChunkCache chunk = chunk(worldX >> 4, worldZ >> 4);
        if (chunk == null) return Integer.MIN_VALUE;
        int height = chunk.heightAt(worldX & 15, worldZ & 15);
        return height < chunk.minY() ? Integer.MIN_VALUE : height;
    }

    public boolean clearLine(double x0, double y0, double z0, double x1, double y1, double z1) {
        double dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        int steps = (int) Math.ceil(Math.sqrt(dx * dx + dy * dy + dz * dz) * 4.0);
        for (int step = 1; step < steps; step++) {
            double t = (double) step / steps;
            int x = (int) Math.floor(x0 + dx * t), z = (int) Math.floor(z0 + dz * t);
            if (chunk(x >> 4, z >> 4) == null || isSolid(x, (int) Math.floor(y0 + dy * t), z)) return false;
        }
        return true;
    }

    public int chunkCount() {
        int count = 0;
        for (int i = 0; i < TABLE_SIZE; i++) {
            Entry entry = chunks.get(i);
            if (entry != null && !entry.tombstone) {
                count++;
            }
        }
        return count;
    }

    private static long chunkKey(int chunkX, int chunkZ) {
        return ((long) chunkX << 32) ^ (chunkZ & 0xffff_ffffL);
    }

    private int find(long key) {
        int slot = hash(key) & TABLE_MASK;
        for (int probes = 0; probes < TABLE_SIZE; probes++) {
            Entry entry = chunks.get(slot);
            if (entry == null) {
                return -1;
            }
            if (!entry.tombstone && entry.key == key) {
                return slot;
            }
            slot = (slot + 1) & TABLE_MASK;
        }
        return -1;
    }

    private void put(long key, BitPackedChunkCache cache) {
        int slot = hash(key) & TABLE_MASK;
        int firstTombstone = -1;
        for (int probes = 0; probes < TABLE_SIZE; probes++) {
            Entry entry = chunks.get(slot);
            if (entry == null) {
                int destination = firstTombstone >= 0 ? firstTombstone : slot;
                chunks.set(destination, new Entry(key, cache, false));
                return;
            }
            if (!entry.tombstone && entry.key == key) {
                chunks.set(slot, new Entry(key, cache, false));
                return;
            }
            if (entry == TOMBSTONE && firstTombstone < 0) {
                firstTombstone = slot;
            }
            slot = (slot + 1) & TABLE_MASK;
        }
        if (firstTombstone >= 0) {
            chunks.set(firstTombstone, new Entry(key, cache, false));
            return;
        }
        throw new IllegalStateException("collision cache table is full");
    }

    private static int hash(long key) {
        int value = (int) (key ^ (key >>> 32));
        value ^= value >>> 16;
        value *= 0x7feb352d;
        value ^= value >>> 15;
        return value;
    }

    private static final class Entry {
        private final long key;
        private final BitPackedChunkCache cache;
        private final boolean tombstone;

        private Entry(long key, BitPackedChunkCache cache, boolean tombstone) {
            this.key = key;
            this.cache = cache;
            this.tombstone = tombstone;
        }
    }
}
