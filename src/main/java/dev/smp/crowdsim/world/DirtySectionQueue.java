package dev.smp.crowdsim.world;

public final class DirtySectionQueue {
    private final int capacity;
    private final int worldCount;
    private final int hashMask;
    private final long[] sectionKeys;
    private final int[] sectionWorld;
    private final int[] sectionChunkX;
    private final int[] sectionY;
    private final int[] sectionChunkZ;
    private final int[] sectionHashGeneration;
    private final long[] chunkKeys;
    private final long[] chunkKeyByHash;
    private final int[] chunkHashGeneration;
    private final int[] worldGeneration;
    private final int[] worldPollOrder;
    private int generation = 1;
    private int sectionCount;
    private int chunkCount;
    private int sectionRead;
    private int chunkRead;
    private int worldRead;
    private int worldMarked;

    public DirtySectionQueue(int capacity, int worldCount) {
        if (capacity <= 0 || capacity > 1_000_000 || worldCount <= 0 || worldCount > 64) {
            throw new IllegalArgumentException("capacity must be 1..1000000 and worldCount must be 1..64");
        }
        this.capacity = capacity;
        this.worldCount = worldCount;
        int hashSize = 1;
        while (hashSize < capacity * 2) {
            hashSize <<= 1;
        }
        hashMask = hashSize - 1;

        sectionKeys = new long[hashSize];
        sectionWorld = new int[capacity];
        sectionChunkX = new int[capacity];
        sectionY = new int[capacity];
        sectionChunkZ = new int[capacity];
        sectionHashGeneration = new int[hashSize];
        chunkKeys = new long[capacity];
        chunkKeyByHash = new long[hashSize];
        chunkHashGeneration = new int[hashSize];
        worldGeneration = new int[worldCount];
        worldPollOrder = new int[worldCount];
    }

    public boolean markSection(int worldIndex, int chunkX, int sectionY, int chunkZ) {
        checkWorld(worldIndex);
        if (worldGeneration[worldIndex] == generation) {
            return false;
        }
        long key = sectionKey(worldIndex, chunkX, sectionY, chunkZ);
        int slot = hash(key);
        while (sectionHashGeneration[slot] == generation) {
            if (sectionKeys[slot] == key) {
                return false;
            }
            slot = (slot + 1) & hashMask;
        }
        if (sectionCount == capacity) {
            markChunk(worldIndex, chunkX, chunkZ);
            return false;
        }
        sectionHashGeneration[slot] = generation;
        sectionKeys[slot] = key;
        sectionWorld[sectionCount] = worldIndex;
        sectionChunkX[sectionCount] = chunkX;
        this.sectionY[sectionCount] = sectionY;
        sectionChunkZ[sectionCount] = chunkZ;
        sectionCount++;
        return true;
    }

    public boolean markBlock(int worldIndex, int blockX, int blockY, int blockZ) {
        return markSection(worldIndex, blockX >> 4, blockY >> 4, blockZ >> 4);
    }

    public boolean poll(Region out) {
        if (out == null) {
            throw new NullPointerException("out");
        }
        while (worldRead < worldMarked) {
            int world = worldPollOrder[worldRead++];
            if (worldGeneration[world] == generation) {
                out.set(Region.WORLD, world, 0, 0, 0);
                return true;
            }
        }
        while (sectionRead < sectionCount) {
            int index = sectionRead++;
            int world = sectionWorld[index];
            if (worldGeneration[world] != generation) {
                out.set(Region.SECTION, world, sectionChunkX[index], sectionY[index], sectionChunkZ[index]);
                return true;
            }
        }
        while (chunkRead < chunkCount) {
            long key = chunkKeys[chunkRead++];
            int world = (int) (key >>> 44);
            if (worldGeneration[world] != generation) {
                out.set(Region.CHUNK, world, signExtend((int) ((key >>> 22) & COORD_MASK), 22), 0,
                        signExtend((int) (key & COORD_MASK), 22));
                return true;
            }
        }
        advanceGeneration();
        return false;
    }

    public int queuedSectionCount() {
        return sectionCount - sectionRead;
    }

    private void markChunk(int worldIndex, int chunkX, int chunkZ) {
        if (worldGeneration[worldIndex] == generation) {
            return;
        }
        long key = chunkKey(worldIndex, chunkX, chunkZ);
        int slot = hash(key);
        while (chunkHashGeneration[slot] == generation) {
            if (chunkKeysForHash(slot) == key) {
                return;
            }
            slot = (slot + 1) & hashMask;
        }
        if (chunkCount == capacity) {
            worldGeneration[worldIndex] = generation;
            worldPollOrder[worldMarked++] = worldIndex;
            return;
        }
        chunkHashGeneration[slot] = generation;
        chunkKeyByHash[slot] = key;
        chunkKeys[chunkCount++] = key;
    }

    private long chunkKeysForHash(int slot) {
        return chunkKeyByHash[slot];
    }

    private void advanceGeneration() {
        generation++;
        if (generation <= 0) {
            java.util.Arrays.fill(sectionHashGeneration, 0);
            java.util.Arrays.fill(chunkHashGeneration, 0);
            java.util.Arrays.fill(worldGeneration, 0);
            generation = 1;
        }
        sectionCount = 0;
        chunkCount = 0;
        sectionRead = 0;
        chunkRead = 0;
        worldRead = 0;
        worldMarked = 0;
    }

    private int hash(long key) {
        long value = key ^ (key >>> 33);
        value *= 0xff51afd7ed558ccdL;
        value ^= value >>> 33;
        return (int) value & hashMask;
    }

    private void checkWorld(int worldIndex) {
        if (worldIndex < 0 || worldIndex >= worldCount) {
            throw new IndexOutOfBoundsException("world index outside configured range");
        }
    }

    private static long sectionKey(int worldIndex, int chunkX, int sectionY, int chunkZ) {
        checkCoordinate(chunkX, 22, "chunkX");
        checkCoordinate(chunkZ, 22, "chunkZ");
        checkCoordinate(sectionY, 14, "sectionY");
        return ((long) worldIndex << 58) | ((long) chunkX & COORD_MASK) << 36
                | ((long) chunkZ & COORD_MASK) << 14 | ((long) sectionY & SECTION_MASK);
    }

    private static long chunkKey(int worldIndex, int chunkX, int chunkZ) {
        checkCoordinate(chunkX, 22, "chunkX");
        checkCoordinate(chunkZ, 22, "chunkZ");
        return ((long) worldIndex << 44) | ((long) chunkX & COORD_MASK) << 22
                | ((long) chunkZ & COORD_MASK);
    }

    private static void checkCoordinate(int value, int bits, String name) {
        int half = 1 << (bits - 1);
        if (value < -half || value >= half) {
            throw new IllegalArgumentException(name + " outside packed coordinate range");
        }
    }

    private static int signExtend(int value, int bits) {
        int shift = 32 - bits;
        return (value << shift) >> shift;
    }

    private static final long COORD_MASK = (1L << 22) - 1;
    private static final long SECTION_MASK = (1L << 14) - 1;

    public static final class Region {
        public static final int SECTION = 1;
        public static final int CHUNK = 2;
        public static final int WORLD = 3;
        public int scope;
        public int worldIndex;
        public int chunkX;
        public int sectionY;
        public int chunkZ;

        private void set(int scope, int worldIndex, int chunkX, int sectionY, int chunkZ) {
            this.scope = scope;
            this.worldIndex = worldIndex;
            this.chunkX = chunkX;
            this.sectionY = sectionY;
            this.chunkZ = chunkZ;
        }
    }
}
