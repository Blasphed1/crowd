package dev.smp.crowdsim.net;

public final class NativeHitDeduplicator {
    private final int[] players, entities;
    private int size;

    public NativeHitDeduplicator(int capacity) {
        if (capacity <= 0) throw new IllegalArgumentException("capacity must be positive");
        players = new int[capacity]; entities = new int[capacity];
    }

    public void add(int playerId, int entityId) {
        if (contains(playerId, entityId)) return;
        if (size == players.length) return;
        players[size] = playerId; entities[size] = entityId; size++;
    }

    public void record(int playerId, int entityId) {
        if (size == players.length) return;
        players[size] = playerId; entities[size] = entityId; size++;
    }

    public boolean contains(int playerId, int entityId) {
        for (int i = 0; i < size; i++)
            if (players[i] == playerId && entities[i] == entityId) return true;
        return false;
    }

    public boolean remove(int playerId, int entityId) {
        for (int i = 0; i < size; i++)
            if (players[i] == playerId && entities[i] == entityId) {
                players[i] = players[--size];
                entities[i] = entities[size];
                return true;
            }
        return false;
    }

    public void clear() { size = 0; }
    public int size() { return size; }
}
