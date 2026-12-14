package dev.smp.crowdsim.world;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.FluidState;

public final class EnvironmentSampler {

    public static final int UNLOADED = -1;    private static final double HALF_WIDTH = 0.3, HEIGHT = 1.8, EYE = 1.62, TOUCH = 0.07;
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

    public int sample(ServerLevel level, double x, double y, double z, boolean moving, boolean grounded, boolean crouching) {        int centerX = floor(x), centerZ = floor(z);
        if (level.getChunkIfLoaded(centerX >> 4, centerZ >> 4) == null) return UNLOADED;
        int contacts = 0;
        int minY = floor(y - TOUCH), maxY = floor(y + HEIGHT + TOUCH);
        int bodyCells = 0, webCells = 0;
        for (int blockX = floor(x - HALF_WIDTH - TOUCH); blockX <= floor(x + HALF_WIDTH + TOUCH); blockX++) {
            for (int blockZ = floor(z - HALF_WIDTH - TOUCH); blockZ <= floor(z + HALF_WIDTH + TOUCH); blockZ++) {
                LevelChunk chunk = level.getChunkIfLoaded(blockX >> 4, blockZ >> 4);
                if (chunk == null) continue;
                for (int blockY = minY; blockY <= maxY; blockY++) {
                    BlockState block = chunk.getBlockState(cursor.set(blockX, blockY, blockZ));
                    boolean bodyCell = x + HALF_WIDTH - 1.0e-4 > blockX && x - HALF_WIDTH + 1.0e-4 < blockX + 1
                            && z + HALF_WIDTH - 1.0e-4 > blockZ && z - HALF_WIDTH + 1.0e-4 < blockZ + 1
                            && y + HEIGHT - 0.05 > blockY && y + 0.05 < blockY + 1;
                    if (bodyCell) {
                        bodyCells++;
                        if (block.is(Blocks.COBWEB)) webCells++;
                    }
                    if (block.isAir()) continue;

                    if (block.is(Blocks.CACTUS)) contacts |= EnvironmentRules.CACTUS;
                    else if (block.getBlock() instanceof CampfireBlock && block.getValue(CampfireBlock.LIT)
                            && x + HALF_WIDTH > blockX && x - HALF_WIDTH < blockX + 1
                            && z + HALF_WIDTH > blockZ && z - HALF_WIDTH < blockZ + 1
                            && y <= blockY + 1.0 + TOUCH && y + HEIGHT > blockY)
                        contacts |= block.is(Blocks.SOUL_CAMPFIRE)
                                ? EnvironmentRules.ON_SOUL_CAMPFIRE : EnvironmentRules.ON_CAMPFIRE;
                    boolean overlaps = x + HALF_WIDTH > blockX && x - HALF_WIDTH < blockX + 1
                            && z + HALF_WIDTH > blockZ && z - HALF_WIDTH < blockZ + 1
                            && y + HEIGHT > blockY && y < blockY + 1;
                    if (!overlaps) continue;
                    FluidState fluid = block.getFluidState();
                    if (fluid.is(FluidTags.LAVA)) contacts |= EnvironmentRules.IN_LAVA;
                    else if (fluid.is(FluidTags.WATER)) contacts |= EnvironmentRules.IN_WATER;
                    if (block.is(Blocks.FIRE)) contacts |= EnvironmentRules.IN_FIRE;
                    else if (block.is(Blocks.SOUL_FIRE)) contacts |= EnvironmentRules.IN_SOUL_FIRE;
                    else if (block.is(Blocks.COBWEB)) contacts |= EnvironmentRules.COBWEB;
                    else if (block.is(Blocks.POWDER_SNOW)) contacts |= EnvironmentRules.POWDER_SNOW;
                    else if (moving && block.is(Blocks.SWEET_BERRY_BUSH) && block.getValue(SweetBerryBushBlock.AGE) > 0)
                        contacts |= EnvironmentRules.BERRY_BUSH;
                    if (block.is(Blocks.WITHER_ROSE)) contacts |= EnvironmentRules.WITHER_ROSE;
                    if (block.is(BlockTags.CLIMBABLE)) contacts |= EnvironmentRules.CLIMBABLE;
                }
            }
        }
        LevelChunk center = level.getChunkIfLoaded(centerX >> 4, centerZ >> 4);
        BlockState below = center.getBlockState(cursor.set(centerX, floor(y - 0.2), centerZ));
        if (below.is(Blocks.MAGMA_BLOCK)) {
            if (grounded && !crouching) contacts |= EnvironmentRules.HOT_FLOOR;
        } else if (below.is(Blocks.POINTED_DRIPSTONE)
                && below.getValue(PointedDripstoneBlock.TIP_DIRECTION) == net.minecraft.core.Direction.UP
                && below.getValue(PointedDripstoneBlock.THICKNESS)
                == net.minecraft.world.level.block.state.properties.SpeleothemThickness.TIP) {
            contacts |= EnvironmentRules.ON_STALAGMITE;
        } else if (below.is(Blocks.HAY_BLOCK)) contacts |= EnvironmentRules.ON_HAY;
        else if (below.is(BlockTags.BEDS)) contacts |= EnvironmentRules.ON_BED;
        else if (below.is(Blocks.SLIME_BLOCK)) contacts |= EnvironmentRules.ON_SLIME;
        BlockState eye = center.getBlockState(cursor.set(centerX, floor(y + EYE), centerZ));
        if (!eye.isAir()) {
            if (eye.getFluidState().is(FluidTags.WATER) && !eye.is(Blocks.BUBBLE_COLUMN))
                contacts |= EnvironmentRules.EYE_IN_WATER;
            if (eye.isSuffocating(level, cursor)) contacts |= EnvironmentRules.IN_WALL;
        }
        if (bodyCells > 0 && webCells == bodyCells) contacts |= EnvironmentRules.ALL_COBWEB;
        return contacts;
    }

    private static int floor(double value) {
        return (int) Math.floor(value);
    }
}
