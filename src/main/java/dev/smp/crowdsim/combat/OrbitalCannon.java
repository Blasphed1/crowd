package dev.smp.crowdsim.combat;

import dev.smp.crowdsim.scene.Summoning;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.WitherSkull;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

public final class OrbitalCannon implements Listener {

    public enum Mode { CINEMATIC, GAMEPLAY, DESTRUCTIVE }
    public record Shot(double x, double z, int delay) { }
    public static final int MAX_SHOTS = 300, MAX_MOBS = 40;    private static final int TICKS_PER_RING = 3, MOB_LIFE_TICKS = 600;
    private static final Set<EntityType> PAYLOADS = Set.of(EntityType.WARDEN, EntityType.WITHER_SKELETON,
            EntityType.CREEPER, EntityType.ZOMBIE, EntityType.SKELETON, EntityType.RAVAGER, EntityType.VINDICATOR,
            EntityType.PIGLIN_BRUTE, EntityType.BLAZE, EntityType.WITHER, EntityType.IRON_GOLEM);

    private record Pending(long due, World world, double x, double y, double z, Mode mode) { }

    private static final class Dropped {
        public final LivingEntity mob;        public final long until;        public boolean landed;
        public Dropped(LivingEntity mob, long until) {            this.mob = mob;
            this.until = until;
        }
    }

    private final Plugin plugin;
    private final NamespacedKey key;
    private final ArrayDeque<Pending> pending = new ArrayDeque<>();
    private final List<Dropped> mobs = new ArrayList<>();
    private final List<WitherSkull> falling = new ArrayList<>();
    private static final Vector FALL = new Vector(0.0, -1.7, 0.0);
    private final java.util.function.Consumer<Block> changed;
    private long now;

    public OrbitalCannon(Plugin plugin, java.util.function.Consumer<Block> changed) {        this.plugin = plugin;
        this.changed = changed;
        key = new NamespacedKey(plugin, "orbital");
    }

    public static List<Shot> pattern(int count, double spacing) {        List<Shot> shots = new ArrayList<>(count);
        shots.add(new Shot(0.0, 0.0, 0));
        for (int ring = 1; shots.size() < count; ring++) {
            int places = Math.min((int) Math.floor(2.0 * Math.PI * ring), count - shots.size());
            for (int i = 0; i < places; i++) {
                double angle = 2.0 * Math.PI * i / places;
                shots.add(new Shot(Math.cos(angle) * ring * spacing, Math.sin(angle) * ring * spacing,
                        ring * TICKS_PER_RING));
            }
        }
        return shots;
    }

    private double height() { return plugin.getConfig().getDouble("cannon.height", 70.0); }

    public void fireSkulls(Location aim, int count, Mode mode) {        World world = aim.getWorld();
        beam(aim);
        double y = Math.min(world.getMaxHeight() - 2, aim.getY() + height());
        int warning = plugin.getConfig().getInt("cannon.warning-ticks", 30);
        for (Shot shot : pattern(Math.min(count, MAX_SHOTS), plugin.getConfig().getDouble("cannon.spacing", 3.0)))
            pending.add(new Pending(now + warning + shot.delay, world, aim.getX() + shot.x, y, aim.getZ() + shot.z, mode));
        world.playSound(aim, Sound.BLOCK_BEACON_ACTIVATE, 4.0f, 0.5f);
    }

    public static EntityType payload(String name) {        try {
            EntityType type = EntityType.valueOf(name.toUpperCase(Locale.ROOT));
            return PAYLOADS.contains(type) ? type : null;
        } catch (IllegalArgumentException unknown) {
            return null;
        }
    }

    public static List<String> payloadNames() {        return PAYLOADS.stream().map(type -> type.name().toLowerCase(Locale.ROOT)).sorted().toList();
    }

    public int fireMobs(Location aim, EntityType type, int count, Mode mode) {        World world = aim.getWorld();
        beam(aim);
        double y = Math.min(world.getMaxHeight() - 4, aim.getY() + height() / 2.0);
        double[][] spots = Summoning.spots(aim.getX(), aim.getZ(), Math.min(count, MAX_MOBS),
                1.5 * Math.sqrt(Math.min(count, MAX_MOBS)));
        for (double[] spot : spots) {
            Entity entity = world.spawnEntity(new Location(world, spot[0], y, spot[1]), type);
            if (!(entity instanceof LivingEntity mob)) {
                entity.remove();
                continue;
            }
            mob.setPersistent(false);
            mob.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);

            mob.setInvulnerable(true);
            if (mode == Mode.CINEMATIC) mob.setAI(false);
            mobs.add(new Dropped(mob, mode == Mode.CINEMATIC ? now + MOB_LIFE_TICKS : Long.MAX_VALUE));
        }
        world.playSound(aim, Sound.ENTITY_WITHER_SPAWN, 4.0f, 0.6f);
        return spots.length;
    }

    private void beam(Location aim) {
        for (double up = 0.0; up < height(); up += 1.0)
            aim.getWorld().spawnParticle(Particle.END_ROD, aim.getX(), aim.getY() + up, aim.getZ(), 2, 0.1, 0.4, 0.1,
                    0.0, null, true);
    }

    public void tick(long tick) {        now = tick;
        for (var it = pending.iterator(); it.hasNext(); ) {
            Pending shot = it.next();
            if (shot.due > tick) continue;
            it.remove();
            if (!shot.world.isChunkLoaded((int) Math.floor(shot.x) >> 4, (int) Math.floor(shot.z) >> 4)) continue;
            falling.add(shot.world.spawn(new Location(shot.world, shot.x, shot.y, shot.z), WitherSkull.class, skull -> {
                skull.setCharged(true);
                skull.setPersistent(false);
                skull.setVelocity(FALL);
                skull.getPersistentDataContainer().set(key, PersistentDataType.STRING, shot.mode.name());
            }));
        }

        falling.removeIf(skull -> !skull.isValid());
        for (WitherSkull skull : falling) skull.setVelocity(FALL);
        for (var it = mobs.iterator(); it.hasNext(); ) {
            Dropped dropped = it.next();
            if (!dropped.mob.isValid() || tick >= dropped.until) {
                dropped.mob.remove();
                it.remove();
                continue;
            }
            if (dropped.landed) continue;

            if (!dropped.mob.hasAI() && !dropped.mob.isOnGround()) {
                Location at = dropped.mob.getLocation();
                Location lower = at.clone().subtract(0.0, 1.2, 0.0);
                if (!lower.getBlock().isPassable()) {
                    at.setY(Math.floor(lower.getY()) + 1.0);
                    dropped.landed = true;
                    thud(at);
                } else at = lower;
                dropped.mob.teleport(at);
                continue;
            }
            if (!dropped.mob.isOnGround()) continue;
            dropped.mob.setFallDistance(0.0f);
            dropped.mob.setInvulnerable(false);
            dropped.landed = true;
            thud(dropped.mob.getLocation());
        }
    }

    private static void thud(Location at) {
        at.getWorld().spawnParticle(Particle.EXPLOSION, at, 3, 0.5, 0.2, 0.5, 0.0);
        at.getWorld().playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 1.5f, 0.6f);
    }

    private Mode modeOf(Entity entity) {

        var data = entity.getPersistentDataContainer();
        return data.has(key, PersistentDataType.STRING) ? Mode.valueOf(data.get(key, PersistentDataType.STRING)) : null;
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onPrime(ExplosionPrimeEvent event) {
        Mode mode = modeOf(event.getEntity());
        if (mode == null) return;
        if (mode == Mode.CINEMATIC) {

            event.setCancelled(true);
            thud(event.getEntity().getLocation());
            event.getEntity().remove();
            return;
        }
        event.setRadius((float) plugin.getConfig().getDouble("cannon.power", 4.0));
        event.setFire(false);

        if (mode == Mode.DESTRUCTIVE) scour(event.getEntity().getLocation().getBlock());
    }

    private void scour(Block centre) {
        int reach = (int) Math.ceil(plugin.getConfig().getDouble("cannon.power", 4.0));
        for (int x = -reach; x <= reach; x++) for (int y = -reach; y <= reach; y++) for (int z = -reach; z <= reach; z++) {
            if (x * x + y * y + z * z > reach * reach) continue;
            Block block = centre.getRelative(x, y, z);
            Material type = block.getType();
            if (type != Material.WATER && type != Material.LAVA && type != Material.OBSIDIAN
                    && type != Material.CRYING_OBSIDIAN) continue;
            block.setType(Material.AIR, false);
            changed.accept(block);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onExplode(EntityExplodeEvent event) {
        Mode mode = modeOf(event.getEntity());
        if (mode != null && !breaksTerrain(mode)) event.blockList().clear();
    }

    private boolean breaksTerrain(Mode mode) {
        return mode == Mode.DESTRUCTIVE
                || mode == Mode.GAMEPLAY && plugin.getConfig().getBoolean("cannon.terrain-damage", true);
    }

    public void clear() {        pending.clear();
        falling.forEach(Entity::remove);
        falling.clear();
        for (Dropped dropped : mobs) dropped.mob.remove();
        mobs.clear();
    }
}
