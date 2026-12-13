package dev.smp.crowdsim.world;

public final class BitPackedChunkCache {
    private final int minY;
    private final int maxYExclusive;
    private final byte[] packed;
    private final short[] heightField;

    private BitPackedChunkCache(int minY, int maxYExclusive, byte[] packed, short[] heightField) {
        this.minY = minY;
        this.maxYExclusive = maxYExclusive;
        this.packed = packed;
        this.heightField = heightField;
    }

    public static BitPackedChunkCache empty(int minY, int maxYExclusive) {
        return new Builder(minY, maxYExclusive).build();
    }

    public Builder toBuilder() {
        return new Builder(minY, maxYExclusive, packed.clone(), heightField.clone());
    }

    public BitPackedChunkCache withBlock(int localX, int y, int localZ, CollisionKind kind) {
        Builder builder = toBuilder();
        builder.set(localX, y, localZ, kind);
        return builder.build();
    }

    public BitPackedChunkCache withSection(int sectionMinY, byte[] sectionKinds) {
        if ((sectionMinY & 15) != 0 || sectionKinds == null || sectionKinds.length != 1_024) {
            throw new IllegalArgumentException("section must be 16-block aligned and contain 1024 packed bytes");
        }
        byte[] nextPacked = packed.clone();
        short[] nextHeight = heightField.clone();
        int sectionMaxY = sectionMinY + 16;
        for (int localZ = 0; localZ < 16; localZ++) {
            for (int localX = 0; localX < 16; localX++) {
                int column = (localZ << 4) | localX;
                int previousHeight = heightField[column];
                int newSolidHeight = minY - 1;
                for (int localY = 0; localY < 16; localY++) {
                    int y = sectionMinY + localY;
                    if (y < minY || y >= maxYExclusive) {
                        continue;
                    }
                    int sectionIndex = (localY << 8) | (localZ << 4) | localX;
                    int sectionShift = (sectionIndex & 3) << 1;
                    int bits = (sectionKinds[sectionIndex >>> 2] >>> sectionShift) & 3;
                    int blockIndex = ((y - minY) << 8) | column;
                    int shift = (blockIndex & 3) << 1;
                    int mask = 3 << shift;
                    nextPacked[blockIndex >>> 2] = (byte) ((nextPacked[blockIndex >>> 2] & ~mask)
                            | (bits << shift));
                    if (bits == CollisionKind.SOLID.bits() && y > newSolidHeight) {
                        newSolidHeight = y;
                    }
                }
                boolean previousTopInSection = previousHeight >= sectionMinY && previousHeight < sectionMaxY;
                if (previousTopInSection || newSolidHeight > previousHeight) {
                    int height = minY - 1;
                    for (int y = maxYExclusive - 1; y >= minY; y--) {
                        int blockIndex = ((y - minY) << 8) | column;
                        int shift = (blockIndex & 3) << 1;
                        if (((nextPacked[blockIndex >>> 2] >>> shift) & 3) == CollisionKind.SOLID.bits()) {
                            height = y;
                            break;
                        }
                    }
                    nextHeight[column] = (short) height;
                }
            }
        }
        return new BitPackedChunkCache(minY, maxYExclusive, nextPacked, nextHeight);
    }

    public CollisionKind get(int localX, int y, int localZ) {
        if (!contains(localX, y, localZ)) {
            return CollisionKind.EMPTY;
        }
        int blockIndex = ((y - minY) << 8) | (localZ << 4) | localX;
        int shift = (blockIndex & 3) << 1;
        return CollisionKind.fromBits((packed[blockIndex >>> 2] >>> shift) & 3);
    }

    public int heightAt(int localX, int localZ) {
        if ((localX | localZ) < 0 || localX > 15 || localZ > 15) {
            return minY - 1;
        }
        return heightField[(localZ << 4) | localX];
    }

    public int minY() {
        return minY;
    }

    public int maxYExclusive() {
        return maxYExclusive;
    }

    private boolean contains(int x, int y, int z) {
        return x >= 0 && x < 16 && z >= 0 && z < 16 && y >= minY && y < maxYExclusive;
    }

    public static final class Builder {
        private final int minY;
        private final int maxYExclusive;
        private final byte[] packed;
        private final short[] heightField;
        private boolean built;

        public Builder(int minY, int maxYExclusive) {
            if (maxYExclusive <= minY || minY < Short.MIN_VALUE || maxYExclusive > Short.MAX_VALUE) {
                throw new IllegalArgumentException("invalid world height range");
            }
            this.minY = minY;
            this.maxYExclusive = maxYExclusive;
            int volume = Math.multiplyExact(maxYExclusive - minY, 256);
            packed = new byte[(volume + 3) >>> 2];
            heightField = new short[256];
            java.util.Arrays.fill(heightField, (short) (minY - 1));
        }

        private Builder(int minY, int maxYExclusive, byte[] packed, short[] heightField) {
            this.minY = minY;
            this.maxYExclusive = maxYExclusive;
            this.packed = packed;
            this.heightField = heightField;
        }

        public void set(int localX, int y, int localZ, CollisionKind kind) {
            if (built) {
                throw new IllegalStateException("builder is already published");
            }
            if (kind == null) {
                throw new NullPointerException("kind");
            }
            if (localX < 0 || localX > 15 || localZ < 0 || localZ > 15 || y < minY || y >= maxYExclusive) {
                throw new IndexOutOfBoundsException("block outside chunk cache");
            }
            int blockIndex = ((y - minY) << 8) | (localZ << 4) | localX;
            int byteIndex = blockIndex >>> 2;
            int shift = (blockIndex & 3) << 1;
            int mask = 3 << shift;
            packed[byteIndex] = (byte) ((packed[byteIndex] & ~mask) | (kind.bits() << shift));

            int column = (localZ << 4) | localX;
            if (kind == CollisionKind.SOLID && y > heightField[column]) {
                heightField[column] = (short) y;
            } else if (kind != CollisionKind.SOLID && y == heightField[column]) {
                int newHeight = minY - 1;
                for (int scanY = y - 1; scanY >= minY; scanY--) {
                    if (get(localX, scanY, localZ) == CollisionKind.SOLID) {
                        newHeight = scanY;
                        break;
                    }
                }
                heightField[column] = (short) newHeight;
            }
        }

        public BitPackedChunkCache build() {
            if (built) {
                throw new IllegalStateException("builder is already published");
            }
            built = true;
            return new BitPackedChunkCache(minY, maxYExclusive, packed, heightField);
        }

        private CollisionKind get(int x, int y, int z) {
            int blockIndex = ((y - minY) << 8) | (z << 4) | x;
            int shift = (blockIndex & 3) << 1;
            return CollisionKind.fromBits((packed[blockIndex >>> 2] >>> shift) & 3);
        }
    }
}
