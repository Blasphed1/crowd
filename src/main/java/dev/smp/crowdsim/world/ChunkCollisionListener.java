package dev.smp.crowdsim.world;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPhysicsEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockRedstoneEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;

public final class ChunkCollisionListener implements Listener {
    private static final int MAX_WORLDS = 64;
    private final Map<UUID, CollisionWorldCache> worlds = new HashMap<>();
    private final Map<UUID, Integer> worldIndices = new HashMap<>();
    private final World[] worldsByIndex = new World[MAX_WORLDS];
    private final GroundLootIndex groundLoot = new GroundLootIndex(8_192);
    private final DirtySectionQueue dirtySections = new DirtySectionQueue(4_096, MAX_WORLDS);
    private TemporaryWaterRegistry temporaryWater;
    private final DirtySectionQueue.Region dirtyRegion = new DirtySectionQueue.Region();
    private final byte[] sectionKinds = new byte[1_024];
    private int worldCount;

    public void setTemporaryWaterRegistry(TemporaryWaterRegistry registry) {
        requireMainThread();
        temporaryWater = registry;
    }

    public void seedLoadedChunks() {
        requireMainThread();
        for (World world : Bukkit.getWorlds()) {
            for (Chunk chunk : world.getLoadedChunks()) {
                seedChunk(chunk);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChunkLoad(ChunkLoadEvent event) {
        requireMainThread();
        seedChunk(event.getChunk());
    }

    private void seedChunk(Chunk chunk) {
        World world = chunk.getWorld();
        registerWorld(world);
        int minY = world.getMinHeight();
        int maxY = world.getMaxHeight();
        BitPackedChunkCache.Builder builder = new BitPackedChunkCache.Builder(minY, maxY);
        for (int localX = 0; localX < 16; localX++) {
            for (int localZ = 0; localZ < 16; localZ++) {
                for (int y = minY; y < maxY; y++) {
                    CollisionKind kind = classify(chunk.getBlock(localX, y, localZ));
                    if (kind != CollisionKind.EMPTY) {
                        builder.set(localX, y, localZ, kind);
                    }
                }
            }
        }
        CollisionWorldCache cache = worlds.computeIfAbsent(world.getUID(), ignored -> new CollisionWorldCache());
        cache.putChunk(chunk.getX(), chunk.getZ(), builder.build());
        for (org.bukkit.entity.Entity entity : chunk.getEntities())
            if (entity instanceof org.bukkit.entity.Item item) groundLoot.add(item, registerWorld(world));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChunkUnload(ChunkUnloadEvent event) {
        requireMainThread();
        CollisionWorldCache cache = worlds.get(event.getWorld().getUID());
        if (cache != null) {
            cache.removeChunk(event.getChunk().getX(), event.getChunk().getZ());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        requireMainThread();
        markBlock(event.getBlockPlaced());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onItemSpawn(org.bukkit.event.entity.ItemSpawnEvent event) {
        requireMainThread(); groundLoot.add(event.getEntity(), registerWorld(event.getLocation().getWorld()));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onItemPickup(org.bukkit.event.entity.EntityPickupItemEvent event) {
        requireMainThread(); groundLoot.remove(event.getItem());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onItemDespawn(org.bukkit.event.entity.ItemDespawnEvent event) {
        requireMainThread(); groundLoot.remove(event.getEntity());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onItemMerge(org.bukkit.event.entity.ItemMergeEvent event) {
        requireMainThread(); groundLoot.remove(event.getEntity());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        requireMainThread();
        markBlock(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        requireMainThread();
        markBlocks(event.blockList());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        requireMainThread();
        markBlocks(event.blockList());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        requireMainThread();
        markPistonBlocks(event.getBlocks(), event.getDirection());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        requireMainThread();
        BlockFace direction = event.getDirection();
        markPistonBlocks(event.getBlocks(), direction);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFluidFlow(BlockFromToEvent event) {
        requireMainThread();
        if (temporaryWater != null) {
            Block from = event.getBlock();
            Block to = event.getToBlock();
            temporaryWater.trackFlow(registerWorld(from.getWorld()), from.getX(), from.getY(), from.getZ(),
                    to.getX(), to.getY(), to.getZ(), (short) to.getType().ordinal());
        }
        markBlock(event.getToBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockForm(BlockFormEvent event) {
        requireMainThread();
        markBlock(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockFromTo(BlockFromToEvent event) {
        requireMainThread();
        markBlock(event.getToBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockFade(BlockFadeEvent event) {
        requireMainThread();
        markBlock(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBurn(BlockBurnEvent event) {
        requireMainThread();
        markBlock(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockIgnite(BlockIgniteEvent event) {
        requireMainThread();
        markBlock(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPhysics(BlockPhysicsEvent event) {
        requireMainThread();
        markBlock(event.getBlock());
        if (event.getSourceBlock() != null) {
            markBlock(event.getSourceBlock());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityChangeBlock(EntityChangeBlockEvent event) {
        requireMainThread();
        markBlock(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerInteract(PlayerInteractEvent event) {
        requireMainThread();
        if (event.getClickedBlock() != null) {
            markBlock(event.getClickedBlock());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onBlockRedstone(BlockRedstoneEvent event) {
        requireMainThread();
        markBlock(event.getBlock());
    }

    public CollisionWorldCache cacheFor(World world) {
        registerWorld(world);
        return worlds.computeIfAbsent(world.getUID(), ignored -> new CollisionWorldCache());
    }

    public int worldIndexFor(World world) { return registerWorld(world); }
    public World worldAt(int index) { return index >= 0 && index < worldCount ? worldsByIndex[index] : null; }
    public GroundLootIndex groundLoot() { return groundLoot; }
    public CollisionWorldCache cacheAt(int index) {
        World world = index >= 0 && index < worldCount ? worldsByIndex[index] : null;
        return world == null ? null : worlds.get(world.getUID());
    }
    public int worldCount() { return worldCount; }

    public void refreshDirtySections() {
        requireMainThread();
        while (dirtySections.poll(dirtyRegion)) {
            World world = worldsByIndex[dirtyRegion.worldIndex];
            if (world == null) {
                continue;
            }
            if (dirtyRegion.scope == DirtySectionQueue.Region.WORLD) {
                for (Chunk chunk : world.getLoadedChunks()) {
                    seedChunk(chunk);
                }
            } else if (!world.isChunkLoaded(dirtyRegion.chunkX, dirtyRegion.chunkZ)) {
                continue;
            } else if (dirtyRegion.scope == DirtySectionQueue.Region.CHUNK) {
                seedChunk(world.getChunkAt(dirtyRegion.chunkX, dirtyRegion.chunkZ));
            } else {
                refreshSection(world, dirtyRegion.chunkX, dirtyRegion.sectionY, dirtyRegion.chunkZ);
            }
        }
    }

    private void refreshSection(World world, int chunkX, int sectionY, int chunkZ) {
        Chunk chunk = world.getChunkAt(chunkX, chunkZ);
        int sectionMinY = sectionY << 4;
        java.util.Arrays.fill(sectionKinds, (byte) 0);
        for (int localY = 0; localY < 16; localY++) {
            int y = sectionMinY + localY;
            if (y < world.getMinHeight() || y >= world.getMaxHeight()) {
                continue;
            }
            for (int localZ = 0; localZ < 16; localZ++) {
                for (int localX = 0; localX < 16; localX++) {
                    int blockIndex = (localY << 8) | (localZ << 4) | localX;
                    int shift = (blockIndex & 3) << 1;
                    int bits = classify(chunk.getBlock(localX, y, localZ)).bits();
                    sectionKinds[blockIndex >>> 2] |= (byte) (bits << shift);
                }
            }
        }
        cacheFor(world).replaceSection(chunkX, chunkZ, sectionMinY, sectionKinds);
    }

    private void markBlocks(java.util.List<Block> blocks) {
        for (Block block : blocks) {
            markBlock(block);
        }
    }

    private void markPistonBlocks(java.util.List<Block> blocks, BlockFace direction) {
        for (Block block : blocks) {
            markBlock(block);
            markBlock(block.getRelative(direction));
        }
    }

    private void markBlock(Block block) {
        World world = block.getWorld();
        int worldIndex = registerWorld(world);
        dirtySections.markBlock(worldIndex, block.getX(), block.getY(), block.getZ());
    }

    public void markExternalBlockChange(Block block) {
        requireMainThread(); markBlock(block);
    }

    private int registerWorld(World world) {
        UUID id = world.getUID();
        Integer known = worldIndices.get(id);
        if (known != null) {
            return known;
        }
        if (worldCount == MAX_WORLDS) {
            throw new IllegalStateException("at most 64 worlds can be cached");
        }
        int index = worldCount++;
        worldIndices.put(id, index);
        worldsByIndex[index] = world;
        return index;
    }

    private static CollisionKind classify(Block block) {
        Material material = block.getType();
        if (material.isAir()) {
            return CollisionKind.EMPTY;
        }
        if (material == Material.LAVA || material == Material.FIRE || material == Material.SOUL_FIRE
                || material == Material.POWDER_SNOW) {
            return CollisionKind.HAZARD;
        }
        if (material == Material.WATER) {
            return CollisionKind.FLUID;
        }
        org.bukkit.block.data.BlockData data = block.getBlockData();
        if (data instanceof org.bukkit.block.data.type.TrapDoor trapDoor && trapDoor.isOpen()) {
            return CollisionKind.HAZARD;
        }
        if (data instanceof org.bukkit.block.data.Openable openable && openable.isOpen()) {
            return CollisionKind.EMPTY;
        }
        if (block.isPassable() || material == Material.COBWEB) {
            return CollisionKind.EMPTY;
        }
        double maxY = 0.0;
        for (var box : block.getCollisionShape().getBoundingBoxes()) {
            if (box.getMaxY() > maxY) {
                maxY = box.getMaxY();
            }
        }
        return maxY > 0.25 ? CollisionKind.SOLID : CollisionKind.EMPTY;
    }

    private static void requireMainThread() {
        if (!Bukkit.isPrimaryThread()) {
            throw new IllegalStateException("chunk collision snapshots must be updated on the server thread");
        }
    }
}
