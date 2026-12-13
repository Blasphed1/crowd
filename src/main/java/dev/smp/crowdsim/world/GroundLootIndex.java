package dev.smp.crowdsim.world;

import org.bukkit.entity.Item;

public final class GroundLootIndex {
    private final Item[] items;
    private final int[] worlds;
    private int size, overwrite;

    public GroundLootIndex(int capacity) {
        if (capacity <= 0) throw new IllegalArgumentException("capacity must be positive");
        items = new Item[capacity]; worlds = new int[capacity];
    }

    public void add(Item item, int worldIndex) {
        for (int i = 0; i < size; i++) if (items[i] == item) { worlds[i] = worldIndex; return; }
        int slot;
        if (size < items.length) slot = size++;
        else { slot = overwrite++; if (overwrite == items.length) overwrite = 0; }
        items[slot] = item; worlds[slot] = worldIndex;
    }

    public void remove(Item item) {
        for (int i = 0; i < size; i++) if (items[i] == item) { removeAt(i); return; }
    }

    public int nearest(int worldIndex, double x, double y, double z, double maxDistanceSquared) {
        int best = -1;
        double bestDistance = maxDistanceSquared;
        for (int i = 0; i < size; ) {
            Item item = items[i];
            if (item == null || !item.isValid() || item.isDead()) { removeAt(i); continue; }
            if (worlds[i] == worldIndex) {
                double dx = item.getX() - x, dy = item.getY() - y, dz = item.getZ() - z;
                double distance = dx * dx + dy * dy + dz * dz;
                if (distance < bestDistance) { bestDistance = distance; best = i; }
            }
            i++;
        }
        return best;
    }

    public Item itemAt(int index) { return index >= 0 && index < size ? items[index] : null; }
    public int size() { return size; }

    private void removeAt(int index) {
        int last = --size;
        items[index] = items[last]; worlds[index] = worlds[last];
        items[last] = null; worlds[last] = 0;
    }
}
