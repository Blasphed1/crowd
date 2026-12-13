package dev.smp.crowdsim;

import java.util.function.IntFunction;

final class Ground {
    static final int NONE = Integer.MIN_VALUE;

    enum Block { OPEN, LEAVES, LOG, SOLID }

    private Ground() { }

    static int standingY(IntFunction<Block> column, int top, int bottom) {
        boolean canopy = false;
        for (int y = top; y >= bottom; y--) {
            Block block = column.apply(y);
            if (block == Block.LEAVES) canopy = true;

            if (block == Block.OPEN || block == Block.LEAVES || block == Block.LOG && canopy) continue;
            return column.apply(y + 1) == Block.OPEN && column.apply(y + 2) == Block.OPEN ? y + 1 : NONE;
        }
        return NONE;
    }
}
