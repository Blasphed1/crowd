package dev.smp.crowdsim.world;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public final class PlacedBlocks {

    public static final long KEEP_TICKS = 36_000L;
    private record Key(UUID world, int x, int y, int z) {}
    private record Entry(UUID player, long tick) {}

    private final int cap;
    private final Map<Key, Entry> entries;

    public PlacedBlocks(int cap) {        this.cap = cap;
        this.entries = new LinkedHashMap<>(16, 0.75f, false) {
            @Override protected boolean removeEldestEntry(Map.Entry<Key, PlacedBlocks.Entry> eldest) { return size() > PlacedBlocks.this.cap; }
        };
    }

    public void record(UUID world, int x, int y, int z, UUID player, long tick) {        Key key = new Key(world, x, y, z);
        entries.remove(key);
        entries.put(key, new Entry(player, tick));
    }

    public void forget(UUID world, int x, int y, int z) { entries.remove(new Key(world, x, y, z)); }
    public UUID placer(UUID world, int x, int y, int z, long tick) { return placer(world, x, y, z, tick, KEEP_TICKS); }
    public UUID placer(UUID world, int x, int y, int z, long tick, long maxAge) {        Entry entry = entries.get(new Key(world, x, y, z));
        return entry == null || tick - entry.tick() > maxAge ? null : entry.player();
    }

    public UUID nearby(UUID world, int x, int y, int z, long tick, long maxAge) {        UUID found = placer(world, x, y, z, tick, maxAge);
        int[][] around = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int i = 0; found == null && i < around.length; i++)
            found = placer(world, x + around[i][0], y, z + around[i][1], tick, maxAge);
        return found;
    }

    public int size() { return entries.size(); }}
