package dev.smp.crowdsim.combat;

import dev.smp.crowdsim.ai.ActorSpatialGrid;
import dev.smp.crowdsim.world.CollisionWorldCache;
import dev.smp.crowdsim.state.CrowdState;
import dev.smp.crowdsim.NpcRuntime;
import dev.smp.crowdsim.world.PlacedBlocks;
import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent;
import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;
import java.util.ArrayList;
import net.kyori.adventure.text.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball;
import net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball;
import net.minecraft.world.entity.projectile.hurtingprojectile.windcharge.AbstractWindCharge;
import net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.bukkit.Material;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.entity.CraftEntity;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.bukkit.event.entity.FireworkExplodeEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.event.weather.LightningStrikeEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

public final class WorldDamageRouter implements Listener {
    private static final int INITIAL_TRACKED = 1_024;
    private static final int MAX_PIERCED = 8;

    private static final int FULL_RAYS = 6_000, REDUCED_RAYS = 12_000, MAX_RAYS = 20_000;
    private static final double MINECART_SHOVE = 0.25;
    private final NpcRuntime runtime;
    private Entity[] tracked = new Entity[INITIAL_TRACKED];
    private double[] lastX = new double[INITIAL_TRACKED], lastY = new double[INITIAL_TRACKED], lastZ = new double[INITIAL_TRACKED];
    private boolean[] spent = new boolean[INITIAL_TRACKED];
    private long[] sweptTick = new long[INITIAL_TRACKED];

    private int[] pierced = new int[INITIAL_TRACKED * MAX_PIERCED];
    private int trackedCount;
    private final java.util.IdentityHashMap<Entity, Integer> trackedIndex = new java.util.IdentityHashMap<>();
    private long serverTick;
    private int rays;
    private final ArrayList<Prime> primes = new ArrayList<>();
    private final java.util.WeakHashMap<org.bukkit.entity.Entity, org.bukkit.entity.Entity> igniters =
            new java.util.WeakHashMap<>();
    private Vec3 forcedImpact;

    private record Prime(org.bukkit.entity.Entity source, Vec3 center, org.bukkit.World world, float radius) { }
    private record CartRule(int spare, float power, boolean breakBlocks) { }
    private final java.util.WeakHashMap<org.bukkit.entity.Entity, CartRule> cartRules =
            new java.util.WeakHashMap<>();

    public void tagMinecart(org.bukkit.entity.minecart.ExplosiveMinecart cart, int spare, float power, boolean breakBlocks) {
        if (cart != null) cartRules.put(cart, new CartRule(spare, power, breakBlocks));
    }

    public final LivingHazards living;
    public WorldDamageRouter(NpcRuntime runtime) {        this.runtime = runtime;
        this.living = new LivingHazards(runtime);
    }

    public void trackExisting() {        for (org.bukkit.World world : org.bukkit.Bukkit.getWorlds())
            for (org.bukkit.entity.Entity entity : world.getEntities()) track(((CraftEntity) entity).getHandle());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntityAdd(EntityAddToWorldEvent event) {
        track(((CraftEntity) event.getEntity()).getHandle());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntityRemove(EntityRemoveFromWorldEvent event) {
        Entity entity = ((CraftEntity) event.getEntity()).getHandle();
        if (entity instanceof net.minecraft.world.entity.item.FallingBlockEntity falling) landed(falling);
        living.forget(entity);
        if (!isRelevant(entity)) return;
        Integer index = trackedIndex.get(entity);
        if (index != null) untrack(index);
    }

    private void track(Entity entity) {
        if (!isRelevant(entity)) return;
        if (trackedIndex.containsKey(entity)) return;
        if (trackedCount == tracked.length) grow();
        tracked[trackedCount] = entity;
        trackedIndex.put(entity, trackedCount);
        lastX[trackedCount] = entity.getX();
        lastY[trackedCount] = entity.getY();
        lastZ[trackedCount] = entity.getZ();
        spent[trackedCount] = false;
        sweptTick[trackedCount] = serverTick;
        java.util.Arrays.fill(pierced, trackedCount * MAX_PIERCED, (trackedCount + 1) * MAX_PIERCED, -1);
        trackedCount++;
    }

    private static boolean isRelevant(Entity entity) {
        return entity instanceof Projectile || entity instanceof AbstractMinecart || entity instanceof AreaEffectCloud
                || entity instanceof net.minecraft.world.entity.Mob
                || entity instanceof net.minecraft.world.entity.projectile.EvokerFangs;
    }

    private void grow() {
        int length = tracked.length * 2;
        tracked = java.util.Arrays.copyOf(tracked, length);
        lastX = java.util.Arrays.copyOf(lastX, length);
        lastY = java.util.Arrays.copyOf(lastY, length);
        lastZ = java.util.Arrays.copyOf(lastZ, length);
        spent = java.util.Arrays.copyOf(spent, length);
        sweptTick = java.util.Arrays.copyOf(sweptTick, length);
        pierced = java.util.Arrays.copyOf(pierced, length * MAX_PIERCED);
    }

    private void untrack(int index) {
        int last = --trackedCount;
        trackedIndex.remove(tracked[index]);
        tracked[index] = tracked[last];
        if (index != last) trackedIndex.put(tracked[index], index);
        lastX[index] = lastX[last];
        lastY[index] = lastY[last];
        lastZ[index] = lastZ[last];
        spent[index] = spent[last];
        sweptTick[index] = sweptTick[last];
        System.arraycopy(pierced, last * MAX_PIERCED, pierced, index * MAX_PIERCED, MAX_PIERCED);
        tracked[last] = null;
    }

    public void tick() {        serverTick++;
        rays = 0;

        for (int i = 0; i < primes.size(); i++) {
            Prime prime = primes.get(i);
            explode(prime.source(), prime.world(), prime.center(), prime.radius());
        }
        primes.clear();
        if (runtime.actorSlots() == 0) return;
        living.players(serverTick);
        for (int i = trackedCount - 1; i >= 0; i--) {
            Entity entity = tracked[i];
            if (i >= trackedCount || entity == null) continue;
            if (entity.isRemoved()) {
                untrack(i);
                continue;
            }
            if (!(entity.level() instanceof ServerLevel level)) continue;
            if (entity instanceof AbstractMinecart cart) minecart(level, cart);
            else if (entity instanceof AreaEffectCloud cloud) cloud(level, cloud);
            else if (entity instanceof Projectile projectile && !spent[i]) sweep(level, projectile, i);
            else if (entity instanceof net.minecraft.world.entity.Mob mob) living.mob(level, mob, serverTick, i);
            else if (entity instanceof net.minecraft.world.entity.projectile.EvokerFangs fangs && !spent[i]
                    && ((org.bukkit.entity.EvokerFangs) fangs.getBukkitEntity()).getAttackDelay() <= -8) {
                spent[i] = true;
                fangs(level, fangs);
            }
        }
    }

    private void minecart(ServerLevel level, AbstractMinecart cart) {
        CrowdState state = runtime.state();
        ActorSpatialGrid grid = runtime.grid();
        int world = runtime.worldIndex(level);
        double x = cart.getX(), y = cart.getY(), z = cart.getZ();
        for (int cellX = ActorSpatialGrid.cell(x - 1); cellX <= ActorSpatialGrid.cell(x + 1); cellX++) {
            for (int cellZ = ActorSpatialGrid.cell(z - 1); cellZ <= ActorSpatialGrid.cell(z + 1); cellZ++) {
                for (int slot = grid.firstInCell(world, cellX, cellZ); slot >= 0; slot = grid.nextInCell(slot)) {
                    if ((state.flags[slot] & (CrowdState.ACTIVE | CrowdState.DEAD)) != CrowdState.ACTIVE) continue;
                    double dx = state.x[slot] - x, dz = state.z[slot] - z;

                    if (Math.abs(dx) >= 0.99 || Math.abs(dz) >= 0.99
                            || state.y[slot] >= y + 0.7 || state.y[slot] + 1.8 <= y) continue;
                    double length = Math.sqrt(dx * dx + dz * dz);
                    if (length < 1.0e-4) continue;
                    if (state.knockbackTicks[slot] > 0) {
                        state.knockbackVelocityX[slot] += (float) (dx / length * MINECART_SHOVE / 20.0);
                        state.knockbackVelocityZ[slot] += (float) (dz / length * MINECART_SHOVE / 20.0);
                    } else {
                        state.vx[slot] += (float) (dx / length * MINECART_SHOVE);
                        state.vz[slot] += (float) (dz / length * MINECART_SHOVE);
                    }
                    cart.push(-dx / length * 0.05, 0.0, -dz / length * 0.05);
                }
            }
        }
    }

    private void sweep(ServerLevel level, Projectile projectile, int index) {
        if (projectile instanceof AbstractArrow arrow && (arrow.isInGround() || arrow.isNoPhysics())) return;

        if (projectile.getBukkitEntity().getScoreboardTags().contains(NpcRuntime.ARROW_TAG)) return;
        Vec3 position = projectile.position();
        Vec3 velocity = projectile.getDeltaMovement();

        boolean continuous = sweptTick[index] == serverTick - 1;
        sweptTick[index] = serverTick;
        double x0 = continuous ? lastX[index] : position.x, y0 = continuous ? lastY[index] : position.y,
                z0 = continuous ? lastZ[index] : position.z;
        double x1 = position.x + velocity.x, y1 = position.y + velocity.y, z1 = position.z + velocity.z;
        lastX[index] = position.x;
        lastY[index] = position.y;
        lastZ[index] = position.z;
        if (Math.abs(x1 - x0) > 32 || Math.abs(y1 - y0) > 32 || Math.abs(z1 - z0) > 32) return;

        CrowdState state = runtime.state();
        ActorSpatialGrid grid = runtime.grid();
        int world = runtime.worldIndex(level);
        int hit = -1;
        double best = Double.MAX_VALUE;
        for (int cellX = ActorSpatialGrid.cell(Math.min(x0, x1) - 1); cellX <= ActorSpatialGrid.cell(Math.max(x0, x1) + 1); cellX++) {
            for (int cellZ = ActorSpatialGrid.cell(Math.min(z0, z1) - 1); cellZ <= ActorSpatialGrid.cell(Math.max(z0, z1) + 1); cellZ++) {
                for (int slot = grid.firstInCell(world, cellX, cellZ); slot >= 0; slot = grid.nextInCell(slot)) {
                    if ((state.flags[slot] & (CrowdState.ACTIVE | CrowdState.DEAD)) != CrowdState.ACTIVE
                            || alreadyTouched(index, state.entityId[slot])) continue;
                    double t = ExplosionRules.segmentHit(x0, y0, z0, x1, y1, z1,
                            state.x[slot], state.y[slot], state.z[slot], 0.3);
                    if (t >= 0 && t < best) {
                        best = t;
                        hit = slot;
                    }
                }
            }
        }
        if (hit < 0) return;
        Vec3 point = new Vec3(x0 + (x1 - x0) * best, y0 + (y1 - y0) * best, z0 + (z1 - z0) * best);
        Vec3 start = new Vec3(x0, y0, z0);
        if (start.distanceToSqr(point) > 1.0e-6 && blocked(level, start, point)) return;

        if (realEntityInTheWay(level, projectile, start, point)) return;
        touch(index, state.entityId[hit]);

        if (projectile instanceof ThrownTrident trident) {
            trident(level, trident, state, hit);
            spent[index] = true;
        } else if (projectile instanceof AbstractArrow arrow) {
            arrow(level, arrow, state, hit);
        } else if (projectile instanceof SmallFireball) {
            if (NpcDamage.landed(strike(projectile, state, hit, DamageKind.FIREBALL, 5.0f)))
                NpcDamage.ignite(state, hit, 100);
            runtime.flush(hit);
            projectile.discard();
        } else if (projectile instanceof AbstractWindCharge) {
            strike(projectile, state, hit, DamageKind.WIND_CHARGE, 1.0f);
            Vec3 windPoint = new Vec3(point.x, Math.min(point.y, state.y[hit] + 0.65) - 0.25, point.z);
            impact(level, projectile, windPoint, index);
        } else if (projectile instanceof net.minecraft.world.entity.projectile.hurtingprojectile.WitherSkull) {
            boolean owned = projectile.getOwner() instanceof net.minecraft.world.entity.LivingEntity;
            int difficulty = level.getDifficulty().getId();
            int outcome = strike(projectile, state, hit, owned ? DamageKind.WITHER_SKULL : DamageKind.MAGIC,
                    owned ? 8.0f : 5.0f);
            if (NpcDamage.landed(outcome) && difficulty > 1) {
                state.witherAmplifier[hit] = 1;
                state.witherTicks[hit] = Math.max(state.witherTicks[hit], difficulty == 2 ? 200 : 800);
            }
            runtime.flush(hit);
            impact(level, projectile, point, index);
        } else if (projectile instanceof net.minecraft.world.entity.projectile.ShulkerBullet
                || projectile instanceof net.minecraft.world.entity.projectile.LlamaSpit) {
            strike(projectile, state, hit, DamageKind.MOB_PROJECTILE,
                    projectile instanceof net.minecraft.world.entity.projectile.LlamaSpit ? 1.0f : 4.0f);
            runtime.flush(hit);
            projectile.discard();
        } else if (projectile instanceof net.minecraft.world.entity.projectile.hurtingprojectile.DragonFireball) {
            impact(level, projectile, point, index);
        } else if (projectile instanceof AbstractThrownPotion || projectile instanceof FireworkRocketEntity firework
                && !firework.getItem().getOrDefault(net.minecraft.core.component.DataComponents.FIREWORKS,
                new net.minecraft.world.item.component.Fireworks(0, java.util.List.of())).explosions().isEmpty()) {
            impact(level, projectile, point, index);
        } else if (projectile instanceof LargeFireball) {

            strike(projectile, state, hit, DamageKind.FIREBALL, 6.0f);
            runtime.flush(hit);
            impact(level, projectile, point, index);
        }

    }

    private boolean alreadyTouched(int index, int entityId) {
        for (int i = index * MAX_PIERCED; i < (index + 1) * MAX_PIERCED; i++) if (pierced[i] == entityId) return true;
        return false;
    }

    private int touchedCount(Projectile projectile) {
        Integer index = trackedIndex.get(projectile);
        int count = 0;
        if (index != null)
            for (int i = index * MAX_PIERCED; i < (index + 1) * MAX_PIERCED; i++) if (pierced[i] != -1) count++;
        return count;
    }

    private void touch(int index, int entityId) {
        for (int i = index * MAX_PIERCED; i < (index + 1) * MAX_PIERCED; i++)
            if (pierced[i] == -1) {
                pierced[i] = entityId;
                return;
            }
    }

    private static boolean realEntityInTheWay(ServerLevel level, Projectile projectile, Vec3 start, Vec3 end) {
        net.minecraft.world.phys.AABB path = new net.minecraft.world.phys.AABB(start, end).inflate(0.3);
        for (Entity other : level.getEntities(projectile, path)) {
            if (!(other instanceof net.minecraft.world.entity.LivingEntity) || !other.canBeHitByProjectile()) continue;
            if (other == projectile.getOwner() && projectile.tickCount < 5) continue;
            net.minecraft.world.phys.AABB box = other.getBoundingBox().inflate(0.3);
            if (box.contains(start) || box.clip(start, end).isPresent()) return true;
        }
        return false;
    }

    private void impact(ServerLevel level, Projectile projectile, Vec3 point, int index) {
        spent[index] = true;
        forcedImpact = point;
        try {
            projectile.setPos(point.x, point.y, point.z);
            projectile.preHitTargetOrDeflectSelf(
                    new BlockHitResult(point, Direction.UP, BlockPos.containing(point), false));
        } finally {
            forcedImpact = null;
        }
    }

    private void arrow(ServerLevel level, AbstractArrow arrow, CrowdState state, int slot) {
        org.bukkit.entity.AbstractArrow bukkit = (org.bukkit.entity.AbstractArrow) arrow.getBukkitEntity();
        Vec3 velocity = arrow.getDeltaMovement();
        org.bukkit.inventory.ItemStack bow = bukkit.getWeapon();
        int power = bow == null ? 0 : bow.getEnchantmentLevel(Enchantment.POWER);
        float damage = ExplosionRules.arrowDamage(velocity.length(), bukkit.getDamage(), power);
        if (arrow.isCritArrow()) damage += level.getRandom().nextInt((int) damage / 2 + 2);
        float before = state.health[slot];
        int outcome = strike(arrow, state, slot, DamageKind.ARROW, damage);
        if (outcome == NpcDamage.REJECTED || outcome == NpcDamage.BLOCKED) {
            arrow.setDeltaMovement(velocity.scale(-0.1));
            runtime.flush(slot);
            return;
        }
        if (NpcDamage.knocksBack(outcome)) {
            int punch = bow == null ? 0 : bow.getEnchantmentLevel(Enchantment.PUNCH);
            double scale = punch * 0.6 * (1.0 - state.armorKnockbackResistance[slot]);
            double horizontal = Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z);
            if (scale > 0.0 && horizontal > 1.0e-6)
                KnockbackRules.push(state, slot, velocity.x / horizontal * scale, 0.1, velocity.z / horizontal * scale);
        }
        if (arrow.getRemainingFireTicks() > 0) NpcDamage.ignite(state, slot, 100);
        if (bukkit instanceof org.bukkit.entity.Arrow tipped) {
            if (tipped.getBasePotionType() != null)
                for (PotionEffect effect : tipped.getBasePotionType().getPotionEffects())
                    applyEffect(state, slot, effect, 1.0, effect.getDuration() / 8, tipped.getShooter());
            for (PotionEffect effect : tipped.getCustomEffects())
                applyEffect(state, slot, effect, 1.0, effect.getDuration() / 8, tipped.getShooter());
        }
        runtime.flush(slot);
        level.playSound(null, state.x[slot], state.y[slot] + 1.0, state.z[slot], SoundEvents.ARROW_HIT,
                SoundSource.NEUTRAL, 1.0f, 1.2f / (level.getRandom().nextFloat() * 0.2f + 0.9f));
        if (before > state.health[slot] && arrow.getOwner() instanceof ServerPlayer owner)
            owner.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.PLAY_ARROW_HIT_SOUND, 0.0f));
        if (touchedCount(arrow) > arrow.getPierceLevel()) arrow.discard();
    }

    private void trident(ServerLevel level, ThrownTrident trident, CrowdState state, int slot) {
        Vec3 velocity = trident.getDeltaMovement();
        strike(trident, state, slot, DamageKind.TRIDENT, 8.0f);
        runtime.flush(slot);
        trident.setDeltaMovement(velocity.multiply(-0.02, -0.2, -0.02));
        level.playSound(null, state.x[slot], state.y[slot] + 1.0, state.z[slot], SoundEvents.TRIDENT_HIT,
                SoundSource.NEUTRAL, 1.0f, 1.0f);
    }

    private int strike(Projectile projectile, CrowdState state, int slot, DamageKind kind, float amount) {
        Entity owner = projectile.getOwner();
        boolean mob = owner instanceof net.minecraft.world.entity.LivingEntity
                && !(owner instanceof net.minecraft.world.entity.player.Player);
        float damage = ExplosionRules.difficultyScaled(amount, kind, mob, projectile.level().getDifficulty().getId());
        boolean pierces = projectile instanceof AbstractArrow arrow && arrow.getPierceLevel() > 0;
        int outcome = NpcDamage.hurt(state, slot, kind, damage, NpcDamage.EXTERNAL,
                !pierces, projectile.getX(), projectile.getZ(), 0);
        if (outcome != NpcDamage.REJECTED && owner instanceof ServerPlayer shooter) state.provoke(slot, shooter.getId());
        if (outcome == NpcDamage.REJECTED || outcome == NpcDamage.BLOCKED) return outcome;

        runtime.attribute(slot, name((owner != null ? owner : projectile).getBukkitEntity()), null,
                owner instanceof net.minecraft.world.entity.LivingEntity);
        if (NpcDamage.knocksBack(outcome)) {
            Vec3 velocity = projectile.getDeltaMovement();
            KnockbackRules.hit(state, slot, 0.4, -velocity.x, -velocity.z);
        }
        return outcome;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSplash(PotionSplashEvent event) {
        if (runtime.actorSlots() == 0) return;
        var potion = event.getPotion();
        var handle = ((CraftEntity) potion).getHandle();
        if (!(handle.level() instanceof ServerLevel level)) return;

        if (potion.getItem().getType() == Material.LINGERING_POTION) return;
        Vec3 at = forcedImpact;
        if (at == null) {
            Vec3 from = handle.position();
            Vec3 to = from.add(handle.getDeltaMovement());
            HitResult hit = loaded(level, from, to) ? clip(level, from, to) : null;
            at = hit == null || hit.getType() == HitResult.Type.MISS ? from : hit.getLocation();
        }
        boolean water = potion.getEffects().isEmpty();
        CrowdState state = runtime.state();
        ActorSpatialGrid grid = runtime.grid();
        int world = runtime.worldIndex(level);
        for (int cellX = ActorSpatialGrid.cell(at.x - 5); cellX <= ActorSpatialGrid.cell(at.x + 5); cellX++) {
            for (int cellZ = ActorSpatialGrid.cell(at.z - 5); cellZ <= ActorSpatialGrid.cell(at.z + 5); cellZ++) {
                for (int slot = grid.firstInCell(world, cellX, cellZ); slot >= 0; slot = grid.nextInCell(slot)) {
                    if ((state.flags[slot] & (CrowdState.ACTIVE | CrowdState.DEAD)) != CrowdState.ACTIVE) continue;

                    double gapX = Math.max(0.0, Math.abs(at.x - state.x[slot]) - 0.725);
                    double gapZ = Math.max(0.0, Math.abs(at.z - state.z[slot]) - 0.725);
                    double gapY = Math.max(0.0, Math.max(state.y[slot] - 0.3 - (at.y + 0.25),
                            at.y - (state.y[slot] + 2.1)));
                    double squared = gapX * gapX + gapY * gapY + gapZ * gapZ;
                    if (squared >= 16.0) continue;
                    if (water) {
                        state.fireTicks[slot] = 0;
                        continue;
                    }
                    double intensity = 1.0 - Math.sqrt(squared) / 4.0;
                    for (PotionEffect effect : potion.getEffects()) {
                        int duration = (int) (intensity * effect.getDuration() + 0.5);
                        if (effect.getType().isInstant() || duration > 20)
                            applyEffect(state, slot, effect, intensity, duration, potion.getShooter());
                    }
                    runtime.flush(slot);
                }
            }
        }
    }

    private void cloud(ServerLevel level, AreaEffectCloud cloud) {
        if (cloud.tickCount % 5 != 0 || cloud.tickCount < cloud.getWaitTime()) return;
        org.bukkit.entity.AreaEffectCloud bukkit = (org.bukkit.entity.AreaEffectCloud) cloud.getBukkitEntity();
        CrowdState state = runtime.state();
        ActorSpatialGrid grid = runtime.grid();
        int world = runtime.worldIndex(level);
        double x = cloud.getX(), y = cloud.getY(), z = cloud.getZ(), radius = cloud.getRadius();
        java.util.List<PotionEffect> base = bukkit.getBasePotionType() == null
                ? java.util.List.of() : bukkit.getBasePotionType().getPotionEffects();
        java.util.List<PotionEffect> custom = bukkit.getCustomEffects();
        if (base.isEmpty() && custom.isEmpty()) return;
        for (int cellX = ActorSpatialGrid.cell(x - radius); cellX <= ActorSpatialGrid.cell(x + radius); cellX++) {
            for (int cellZ = ActorSpatialGrid.cell(z - radius); cellZ <= ActorSpatialGrid.cell(z + radius); cellZ++) {
                for (int slot = grid.firstInCell(world, cellX, cellZ); slot >= 0; slot = grid.nextInCell(slot)) {
                    if ((state.flags[slot] & (CrowdState.ACTIVE | CrowdState.DEAD)) != CrowdState.ACTIVE
                            || state.cloudCooldown[slot] > 0
                            || state.y[slot] > y + 0.5 || state.y[slot] + 1.8 < y) continue;
                    double dx = state.x[slot] - x, dz = state.z[slot] - z;
                    if (dx * dx + dz * dz > radius * radius) continue;
                    for (PotionEffect effect : base)
                        applyEffect(state, slot, effect, 0.5, effect.getDuration() / 4, bukkit.getSource());
                    for (PotionEffect effect : custom)
                        applyEffect(state, slot, effect, 0.5, effect.getDuration() / 4, bukkit.getSource());
                    state.cloudCooldown[slot] = 20;
                    runtime.flush(slot);
                    float shrunk = cloud.getRadius() + bukkit.getRadiusOnUse();
                    if (shrunk < 0.5f) {
                        cloud.discard();
                        return;
                    }
                    cloud.setRadius(shrunk);
                }
            }
        }
    }

    private void applyEffect(CrowdState state, int slot, PotionEffect effect, double intensity, int duration,
                             Object source) {
        PotionEffectType type = effect.getType();
        int amplifier = Math.max(0, Math.min(30, effect.getAmplifier()));
        if (type.equals(PotionEffectType.INSTANT_DAMAGE)) {
            float amount = (int) (intensity * (6 << Math.min(amplifier, 20)) + 0.5);
            int outcome = NpcDamage.hurt(state, slot, DamageKind.INDIRECT_MAGIC, amount, NpcDamage.EXTERNAL);
            if (outcome > NpcDamage.BLOCKED)
                runtime.attribute(slot, source instanceof org.bukkit.entity.Entity entity ? name(entity) : null, null,
                        source instanceof LivingEntity);
        } else if (type.equals(PotionEffectType.INSTANT_HEALTH)) {
            state.health[slot] = Math.min(NpcDamage.MAX_HEALTH,
                    state.health[slot] + (int) (intensity * (4 << Math.min(amplifier, 20)) + 0.5));
        } else if (type.equals(PotionEffectType.POISON)) {
            state.poisonAmplifier[slot] = (byte) amplifier;
            state.poisonTicks[slot] = Math.max(state.poisonTicks[slot], duration);
        } else if (type.equals(PotionEffectType.WITHER)) {
            state.witherAmplifier[slot] = (byte) amplifier;
            state.witherTicks[slot] = Math.max(state.witherTicks[slot], duration);
        } else if (type.equals(PotionEffectType.REGENERATION)) {
            state.regenAmplifier[slot] = (byte) amplifier;
            state.regenTicks[slot] = Math.max(state.regenTicks[slot], duration);
        } else if (type.equals(PotionEffectType.RESISTANCE)) {
            state.resistanceAmplifier[slot] = (byte) amplifier;
            state.resistanceTicks[slot] = Math.max(state.resistanceTicks[slot], duration);
        } else if (type.equals(PotionEffectType.FIRE_RESISTANCE)) {
            state.fireResistTicks[slot] = Math.max(state.fireResistTicks[slot], duration);
        } else if (type.equals(PotionEffectType.SPEED)) {
            if (duration >= state.speedTicks[slot] || amplifier > state.speedAmplifier[slot]) {
                state.speedAmplifier[slot] = (byte) amplifier;
            }
            state.speedTicks[slot] = Math.max(state.speedTicks[slot], duration);
        } else if (type.equals(PotionEffectType.SLOWNESS)) {
            if (duration >= state.slownessTicks[slot] || amplifier > state.slownessAmplifier[slot]) {
                state.slownessAmplifier[slot] = (byte) amplifier;
            }
            state.slownessTicks[slot] = Math.max(state.slownessTicks[slot], duration);
        } else if (type.equals(PotionEffectType.STRENGTH)) {
            if (duration >= state.strengthTicks[slot] || amplifier > state.strengthAmplifier[slot]) {
                state.strengthAmplifier[slot] = (byte) amplifier;
            }
            state.strengthTicks[slot] = Math.max(state.strengthTicks[slot], duration);
        } else if (type.equals(PotionEffectType.WEAKNESS)) {
            if (duration >= state.weaknessTicks[slot] || amplifier > state.weaknessAmplifier[slot]) {
                state.weaknessAmplifier[slot] = (byte) amplifier;
            }
            state.weaknessTicks[slot] = Math.max(state.weaknessTicks[slot], duration);
        } else if (type.equals(PotionEffectType.JUMP_BOOST)) {
            if (duration >= state.jumpBoostTicks[slot] || amplifier > state.jumpBoostAmplifier[slot]) {
                state.jumpBoostAmplifier[slot] = (byte) amplifier;
            }
            state.jumpBoostTicks[slot] = Math.max(state.jumpBoostTicks[slot], duration);
        } else if (type.equals(PotionEffectType.HASTE)) {
            if (duration >= state.hasteTicks[slot] || amplifier > state.hasteAmplifier[slot]) {
                state.hasteAmplifier[slot] = (byte) amplifier;
            }
            state.hasteTicks[slot] = Math.max(state.hasteTicks[slot], duration);
        } else if (type.equals(PotionEffectType.MINING_FATIGUE)) {
            if (duration >= state.miningFatigueTicks[slot] || amplifier > state.miningFatigueAmplifier[slot]) {
                state.miningFatigueAmplifier[slot] = (byte) amplifier;
            }
            state.miningFatigueTicks[slot] = Math.max(state.miningFatigueTicks[slot], duration);
        } else if (type.equals(PotionEffectType.SLOW_FALLING)) {
            state.slowFallingTicks[slot] = Math.max(state.slowFallingTicks[slot], duration);
        } else if (type.equals(PotionEffectType.BLINDNESS)) {
            state.blindnessTicks[slot] = Math.max(state.blindnessTicks[slot], duration);
        } else if (type.equals(PotionEffectType.ABSORPTION)) {
            float absorb = 4.0f * (amplifier + 1);
            if (absorb > state.absorption[slot]) state.absorption[slot] = absorb;
            state.absorptionTicks[slot] = Math.max(state.absorptionTicks[slot], duration);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCartPrimeRule(ExplosionPrimeEvent event) {
        CartRule rule = cartRules.get(event.getEntity());
        if (rule != null) event.setRadius(rule.power());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCartExplodeRule(EntityExplodeEvent event) {
        CartRule rule = cartRules.get(event.getEntity());
        if (rule != null && !rule.breakBlocks()) event.blockList().clear();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerResurrect(org.bukkit.event.entity.EntityResurrectEvent event) {
        if (event.getEntity() instanceof Player player) {
            runtime.notePlayerPop(((org.bukkit.craftbukkit.entity.CraftPlayer) player).getHandle().getId());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPrime(ExplosionPrimeEvent event) {
        if (runtime.actorSlots() == 0) return;
        org.bukkit.Location at = event.getEntity().getLocation();
        primes.add(new Prime(event.getEntity(), new Vec3(at.getX(), at.getY(), at.getZ()),
                event.getEntity().getWorld(), event.getRadius()));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        if (runtime.actorSlots() == 0) return;
        org.bukkit.entity.Entity source = event.getEntity();
        org.bukkit.Location location = event.getLocation();
        Vec3 center = new Vec3(location.getX(), location.getY(), location.getZ());
        Prime prime = null;
        for (int i = 0; i < primes.size(); i++)
            if (primes.get(i).source() == source) {
                prime = primes.remove(i);
                break;
            }
        CartRule rule = cartRules.remove(source);
        int prevSpare = spare;
        if (rule != null) spare = rule.spare();
        try {
            if (source instanceof org.bukkit.entity.AbstractWindCharge) {
                boolean breeze = source instanceof org.bukkit.entity.BreezeWindCharge;
                blast(source, location.getWorld(), center, breeze ? 3.0f : 1.5f, false, breeze ? 1.15 : 1.35);
            } else if (prime != null) {

                if (source instanceof org.bukkit.entity.TNTPrimed) center = center.add(0.0, 0.98 * 0.0625, 0.0);
                explode(source, location.getWorld(), center, prime.radius());
            }
        } finally {
            spare = prevSpare;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onBlockExplode(BlockExplodeEvent event) {
        if (runtime.actorSlots() == 0 || event.getExplodedBlockState() == null) return;
        Material type = event.getExplodedBlockState().getType();
        if (type != Material.RESPAWN_ANCHOR && !org.bukkit.Tag.BEDS.isTagged(type)) return;
        org.bukkit.block.Block block = event.getBlock();
        java.util.UUID world = block.getWorld().getUID();
        java.util.UUID by = clicked.nearby(world, block.getX(), block.getY(), block.getZ(), serverTick, 4);
        if (by == null) by = placedBlocks.placer(world, block.getX(), block.getY(), block.getZ(), serverTick);
        blastCause = by == null ? null : org.bukkit.Bukkit.getPlayer(by);
        try {
            blast(null, block.getWorld(), new Vec3(block.getX() + 0.5, block.getY() + 0.5, block.getZ() + 0.5),
                    5.0f, true, 1.0);
        } finally { blastCause = null; }
    }

    public void cartBlast(org.bukkit.World world, double x, double y, double z, float radius) {        if (runtime.actorSlots() > 0) blast(null, world, new Vec3(x, y, z), radius, true, 1.0, DamageKind.EXPLOSION);
    }

    public void cartBlast(org.bukkit.World world, double x, double y, double z, float radius, int layer) {        spare = layer;
        try { cartBlast(world, x, y, z, radius); }
        finally { spare = -1; }
    }

    private int spare = -1;

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onExplosiveDamaged(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof EnderCrystal
                || event.getEntity() instanceof org.bukkit.entity.minecart.ExplosiveMinecart)) return;
        org.bukkit.entity.Entity damager = event.getDamager();
        if (damager instanceof org.bukkit.entity.Projectile projectile
                && projectile.getShooter() instanceof org.bukkit.entity.Entity shooter) damager = shooter;
        org.bukkit.entity.Entity root = rootCause(damager);
        igniters.put(event.getEntity(), root != null ? root : damager);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLitByHand(org.bukkit.event.player.PlayerInteractEntityEvent event) {
        if (!(event.getRightClicked() instanceof org.bukkit.entity.minecart.ExplosiveMinecart cart)) return;
        org.bukkit.Material held = event.getPlayer().getInventory().getItem(event.getHand()).getType();
        if (held == org.bukkit.Material.FLINT_AND_STEEL || held == org.bukkit.Material.FIRE_CHARGE) igniters.put(cart, event.getPlayer());
    }

    private org.bukkit.entity.Entity rootCause(org.bukkit.entity.Entity start) {
        return CauseChain.root(start, e -> {
            org.bukkit.entity.Entity by = e instanceof org.bukkit.entity.TNTPrimed tnt ? tnt.getSource() : igniters.get(e);
            return by != null ? by : placerOf(e);
        }, e -> e instanceof Player, e -> e instanceof LivingEntity);
    }

    private final java.util.WeakHashMap<org.bukkit.entity.Entity, java.util.UUID> placedEntities = new java.util.WeakHashMap<>();
    private final PlacedBlocks placedBlocks = new PlacedBlocks(8_192);

    private final PlacedBlocks clicked = new PlacedBlocks(256);

    private org.bukkit.entity.Entity blastCause;

    private Player placerOf(org.bukkit.entity.Entity entity) {
        java.util.UUID id = placedEntities.get(entity);
        return id == null ? null : org.bukkit.Bukkit.getPlayer(id);
    }

    private static boolean remembered(Material type) {
        return type == Material.TNT || type == Material.RESPAWN_ANCHOR || org.bukkit.Tag.BEDS.isTagged(type);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityPlacementGuard(org.bukkit.event.entity.EntityPlaceEvent event) {
        if (runtime.actorSlots() == 0) return;
        org.bukkit.entity.Entity entity = event.getEntity();
        int worldIndex = runtime.worldIndex(((CraftWorld) entity.getWorld()).getHandle());
        if (entity instanceof EnderCrystal) {
            int bx = (int) Math.floor(entity.getX());
            int by = (int) Math.floor(entity.getY());
            int bz = (int) Math.floor(entity.getZ());
            if (overlapsActiveNpc(worldIndex, bx, by, bz, bx + 1.0, by + 1.0, bz + 1.0)) {
                event.setCancelled(true);
            }
            return;
        }
        if (!(entity instanceof org.bukkit.entity.ArmorStand || entity instanceof org.bukkit.entity.Boat)) return;
        org.bukkit.util.BoundingBox box = entity.getBoundingBox();
        if (overlapsActiveNpc(worldIndex, box.getMinX(), box.getMinY(), box.getMinZ(),
                box.getMaxX(), box.getMaxY(), box.getMaxZ())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCreatureSpawn(org.bukkit.event.entity.CreatureSpawnEvent event) {
        if (runtime.actorSlots() == 0) return;
        if (event.getEntity() instanceof org.bukkit.entity.Creeper creeper) {
            creeper.setMaxFuseTicks(20);
            creeper.setFuseTicks(0);
            creeper.ignite();
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockPlacementGuard(org.bukkit.event.block.BlockPlaceEvent event) {
        if (runtime.actorSlots() == 0) return;
        org.bukkit.block.Block placed = event.getBlockPlaced();
        int worldIndex = runtime.worldIndex(((CraftWorld) placed.getWorld()).getHandle());
        if (overlapsBlockShape(worldIndex, placed)) {
            event.setCancelled(true);
            return;
        }
        if (event instanceof org.bukkit.event.block.BlockMultiPlaceEvent multi) {
            for (org.bukkit.block.BlockState replaced : multi.getReplacedBlockStates()) {
                org.bukkit.block.Block other = replaced.getBlock();
                if (other.getX() == placed.getX() && other.getY() == placed.getY()
                        && other.getZ() == placed.getZ()) continue;
                if (overlapsBlockShape(worldIndex, other)) {
                    event.setCancelled(true);
                    return;
                }
            }
        }
        if (placed.getType() == Material.TNT) {
            placed.setType(Material.AIR, false);
            org.bukkit.Location center = placed.getLocation().add(0.5, 0.0, 0.5);
            org.bukkit.entity.TNTPrimed tnt = placed.getWorld().spawn(center, org.bukkit.entity.TNTPrimed.class, spawned -> {
                spawned.setFuseTicks(20);
                spawned.setSource(event.getPlayer());
            });
            placedEntities.put(tnt, event.getPlayer().getUniqueId());
            placed.getWorld().playSound(center, org.bukkit.Sound.ENTITY_TNT_PRIMED, 1.0f, 1.0f);
        }
    }

    private boolean overlapsBlockShape(int worldIndex, org.bukkit.block.Block block) {
        java.util.Collection<org.bukkit.util.BoundingBox> boxes = block.getCollisionShape().getBoundingBoxes();
        if (boxes.isEmpty()) return false;
        int bx = block.getX(), by = block.getY(), bz = block.getZ();
        for (org.bukkit.util.BoundingBox box : boxes) {
            if (overlapsActiveNpc(worldIndex, bx + box.getMinX(), by + box.getMinY(), bz + box.getMinZ(),
                    bx + box.getMaxX(), by + box.getMaxY(), bz + box.getMaxZ())) {
                return true;
            }
        }
        return false;
    }

    private boolean overlapsActiveNpc(int worldIndex, double minX, double minY, double minZ,
                                      double maxX, double maxY, double maxZ) {
        if (worldIndex < 0) return false;
        CrowdState state = runtime.state();
        ActorSpatialGrid grid = runtime.grid();
        for (int cellX = ActorSpatialGrid.cell(minX - 0.5); cellX <= ActorSpatialGrid.cell(maxX + 0.5); cellX++) {
            for (int cellZ = ActorSpatialGrid.cell(minZ - 0.5); cellZ <= ActorSpatialGrid.cell(maxZ + 0.5); cellZ++) {
                for (int slot = grid.firstInCell(worldIndex, cellX, cellZ); slot >= 0; slot = grid.nextInCell(slot)) {
                    if ((state.flags[slot] & (CrowdState.ACTIVE | CrowdState.DEAD)) != CrowdState.ACTIVE) continue;
                    if (state.x[slot] + 0.3 > minX && state.x[slot] - 0.3 < maxX
                            && state.y[slot] + 1.8 > minY && state.y[slot] < maxY
                            && state.z[slot] + 0.3 > minZ && state.z[slot] - 0.3 < maxZ) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityPlaced(org.bukkit.event.entity.EntityPlaceEvent event) {
        if (event.getPlayer() != null) placedEntities.put(event.getEntity(), event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPlaced(org.bukkit.event.block.BlockPlaceEvent event) {
        org.bukkit.block.Block block = event.getBlockPlaced();
        if (remembered(block.getType())) placedBlocks.record(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ(),
                event.getPlayer().getUniqueId(), serverTick);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onBlockClicked(org.bukkit.event.player.PlayerInteractEvent event) {
        org.bukkit.block.Block block = event.getClickedBlock();
        if (block == null || event.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK || !remembered(block.getType())
                || block.getType() == Material.TNT) return;
        clicked.record(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ(), event.getPlayer().getUniqueId(), serverTick);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBroken(org.bukkit.event.block.BlockBreakEvent event) {
        org.bukkit.block.Block block = event.getBlock();
        placedBlocks.forget(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTntPrimed(org.bukkit.event.entity.EntitySpawnEvent event) {
        if (!(event.getEntity() instanceof org.bukkit.entity.TNTPrimed tnt)) return;
        if (runtime.actorSlots() > 0 && tnt.getFuseTicks() > 20) tnt.setFuseTicks(20);
        if (tnt.getSource() != null) return;
        org.bukkit.Location at = tnt.getLocation();
        java.util.UUID id = placedBlocks.placer(at.getWorld().getUID(), at.getBlockX(), at.getBlockY(), at.getBlockZ(), serverTick);
        if (id != null) placedEntities.put(tnt, id);
    }

    private void explode(org.bukkit.entity.Entity source, org.bukkit.World world, Vec3 center, float radius) {
        blast(source, world, center, radius, true, 1.0);
    }

    private void blast(org.bukkit.entity.Entity source, org.bukkit.World world, Vec3 center, float radius,
                       boolean damages, double knockbackMultiplier) {        blast(source, world, center, radius, damages, knockbackMultiplier,

                source == null && blastCause == null ? DamageKind.BAD_RESPAWN_POINT : DamageKind.EXPLOSION);
    }

    private void blast(org.bukkit.entity.Entity source, org.bukkit.World world, Vec3 center, float radius,
                       boolean damages, double knockbackMultiplier, DamageKind kind) {        ServerLevel level = ((CraftWorld) world).getHandle();
        CrowdState state = runtime.state();
        ActorSpatialGrid grid = runtime.grid();
        int worldIndex = runtime.worldIndex(level);
        org.bukkit.entity.Entity cause = source == null ? blastCause : rootCause(source);
        Component killer = name(cause);
        int difficulty = level.getDifficulty().getId();
        double reach = radius * 2.0;
        for (int cellX = ActorSpatialGrid.cell(center.x - reach - 1); cellX <= ActorSpatialGrid.cell(center.x + reach + 1); cellX++) {
            for (int cellZ = ActorSpatialGrid.cell(center.z - reach - 1); cellZ <= ActorSpatialGrid.cell(center.z + reach + 1); cellZ++) {
                for (int slot = grid.firstInCell(worldIndex, cellX, cellZ); slot >= 0; slot = grid.nextInCell(slot)) {
                    if ((state.flags[slot] & (CrowdState.ACTIVE | CrowdState.DEAD)) != CrowdState.ACTIVE) continue;

                    if (spare >= 0 && slot != spare && state.rank[slot] > 0) continue;
                    double dx = state.x[slot] - center.x, dy = state.y[slot] - center.y, dz = state.z[slot] - center.z;
                    double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    if (distance > reach || level.getChunkIfLoaded(
                            (int) Math.floor(state.x[slot]) >> 4, (int) Math.floor(state.z[slot]) >> 4) == null) continue;
                    double seen = exposure(level, center, state.x[slot], state.y[slot], state.z[slot]);
                    int outcome = NpcDamage.REJECTED;
                    if (damages) {
                        float damage = ExplosionRules.difficultyScaled(
                                ExplosionRules.damage(radius, distance, seen), kind, false, difficulty);
                        outcome = NpcDamage.hurt(state, slot, kind, damage, NpcDamage.EXTERNAL,
                                true, center.x, center.z, 0);
                        if (outcome > NpcDamage.BLOCKED) runtime.attribute(slot, killer, null);
                    }

                    boolean wind = source instanceof org.bukkit.entity.AbstractWindCharge;
                    double resistance = wind ? 0.0 : state.explosionKnockbackResistance[slot];
                    double blastScale = wind ? knockbackMultiplier
                            : (damages && outcome == NpcDamage.BLOCKED ? knockbackMultiplier * 0.35 : knockbackMultiplier * 1.35);
                    double power = ExplosionRules.knockback(radius, distance, seen, resistance) * blastScale;
                    double eyeY = wind ? Math.max(dy + 1.62, 0.85) : Math.max(dy + 1.62, 0.70);
                    double length = Math.sqrt(dx * dx + eyeY * eyeY + dz * dz);
                    if (power > 0.0 && length > 1.0e-6) {
                        if (wind) state.windLaunch[slot] = state.y[slot] + 1.0;
                        double pushY = Math.max(eyeY / length * power, Math.min(0.45, power * 0.42));
                        KnockbackRules.push(state, slot, dx / length * power, pushY, dz / length * power);
                    }
                    runtime.flush(slot);
                }
            }
        }
    }

    private double exposure(ServerLevel level, Vec3 center, double x, double y, double z) {

        if (rays >= MAX_RAYS) {
            CollisionWorldCache cache = runtime.collisionFor(level);
            return cache != null && cache.clearLine(x, y + 0.9, z, center.x, center.y, center.z) ? 1.0 : 0.0;
        }
        if (rays >= REDUCED_RAYS) return blocked(level, new Vec3(x, y + 0.9, z), center) ? 0.0 : 1.0;
        if (rays >= FULL_RAYS) {
            int open = 0;
            for (double height = 0.1; height < 1.8; height += 0.8)
                if (!blocked(level, new Vec3(x, y + height, z), center)) open++;
            return open / 3.0;
        }
        double stepX = 1.0 / (0.6 * 2.0 + 1.0), stepY = 1.0 / (1.8 * 2.0 + 1.0), stepZ = stepX;
        double offsetX = (1.0 - Math.floor(1.0 / stepX) * stepX) / 2.0, offsetZ = offsetX;
        int seen = 0, total = 0;
        for (double fx = 0.0; fx <= 1.0; fx += stepX) {
            for (double fy = 0.0; fy <= 1.0; fy += stepY) {
                for (double fz = 0.0; fz <= 1.0; fz += stepZ) {
                    Vec3 point = new Vec3(x - 0.3 + fx * 0.6 + offsetX, y + 0.05 + fy * 1.75, z - 0.3 + fz * 0.6 + offsetZ);
                    if (!blocked(level, point, center)) seen++;
                    total++;
                }
            }
        }
        return total == 0 ? 0.0 : (double) seen / total;
    }

    private boolean blocked(ServerLevel level, Vec3 from, Vec3 to) {
        rays++;
        return !loaded(level, from, to) || clip(level, from, to).getType() != HitResult.Type.MISS;
    }

    private static boolean loaded(ServerLevel level, Vec3 from, Vec3 to) {
        for (int chunkX = (int) Math.floor(Math.min(from.x, to.x)) >> 4;
             chunkX <= (int) Math.floor(Math.max(from.x, to.x)) >> 4; chunkX++)
            for (int chunkZ = (int) Math.floor(Math.min(from.z, to.z)) >> 4;
                 chunkZ <= (int) Math.floor(Math.max(from.z, to.z)) >> 4; chunkZ++)
                if (level.getChunkIfLoaded(chunkX, chunkZ) == null) return false;
        return true;
    }

    private static HitResult clip(ServerLevel level, Vec3 from, Vec3 to) {
        return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                CollisionContext.empty()));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFirework(FireworkExplodeEvent event) {
        if (runtime.actorSlots() == 0) return;
        var rocket = event.getEntity();
        int stars = rocket.getFireworkMeta().getEffects().size();
        if (stars == 0) return;
        FireworkRocketEntity handle = (FireworkRocketEntity) ((CraftEntity) rocket).getHandle();
        if (!(handle.level() instanceof ServerLevel level)) return;
        float strength = 5.0f + stars * 2;
        Vec3 center = handle.position();
        Entity owner = handle.getOwner();
        CrowdState state = runtime.state();
        ActorSpatialGrid grid = runtime.grid();
        int world = runtime.worldIndex(level);
        for (int cellX = ActorSpatialGrid.cell(center.x - 6); cellX <= ActorSpatialGrid.cell(center.x + 6); cellX++) {
            for (int cellZ = ActorSpatialGrid.cell(center.z - 6); cellZ <= ActorSpatialGrid.cell(center.z + 6); cellZ++) {
                for (int slot = grid.firstInCell(world, cellX, cellZ); slot >= 0; slot = grid.nextInCell(slot)) {
                    if ((state.flags[slot] & (CrowdState.ACTIVE | CrowdState.DEAD)) != CrowdState.ACTIVE) continue;
                    double dx = state.x[slot] - center.x, dy = state.y[slot] - center.y, dz = state.z[slot] - center.z;
                    double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    if (distance > 5.0
                            || blocked(level, center, new Vec3(state.x[slot], state.y[slot], state.z[slot]))
                            && blocked(level, center, new Vec3(state.x[slot], state.y[slot] + 0.9, state.z[slot])))
                        continue;
                    float damage = strength * (float) Math.sqrt((5.0 - distance) / 5.0);
                    int outcome = NpcDamage.hurt(state, slot, DamageKind.FIREWORKS, damage, NpcDamage.EXTERNAL,
                            true, center.x, center.z, 0);
                    if (outcome > NpcDamage.BLOCKED)
                        runtime.attribute(slot, name(owner == null ? null : owner.getBukkitEntity()), null);
                    if (NpcDamage.knocksBack(outcome)) KnockbackRules.hit(state, slot, 0.4, -dx, -dz);
                    runtime.flush(slot);
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLightning(LightningStrikeEvent event) {
        if (runtime.actorSlots() == 0 || event.getLightning().isEffect()) return;
        org.bukkit.Location at = event.getLightning().getLocation();
        CrowdState state = runtime.state();
        ActorSpatialGrid grid = runtime.grid();
        int world = runtime.worldIndex(((CraftWorld) at.getWorld()).getHandle());
        for (int cellX = ActorSpatialGrid.cell(at.getX() - 4); cellX <= ActorSpatialGrid.cell(at.getX() + 4); cellX++) {
            for (int cellZ = ActorSpatialGrid.cell(at.getZ() - 4); cellZ <= ActorSpatialGrid.cell(at.getZ() + 4); cellZ++) {
                for (int slot = grid.firstInCell(world, cellX, cellZ); slot >= 0; slot = grid.nextInCell(slot)) {
                    if (Math.abs(state.x[slot] - at.getX()) > 3.3 || Math.abs(state.z[slot] - at.getZ()) > 3.3
                            || state.y[slot] > at.getY() + 9 || state.y[slot] + 1.8 < at.getY() - 3) continue;
                    NpcDamage.ignite(state, slot, 160);
                    NpcDamage.hurt(state, slot, DamageKind.LIGHTNING, 5.0f, -1);
                    runtime.flush(slot);
                }
            }
        }
    }

    private void landed(net.minecraft.world.entity.item.FallingBlockEntity block) {
        if (runtime.actorSlots() == 0 || block.getRemovalReason() != Entity.RemovalReason.DISCARDED
                || !(block.level() instanceof ServerLevel level)) return;
        var bukkit = (org.bukkit.entity.FallingBlock) block.getBukkitEntity();
        org.bukkit.Location origin = bukkit.getOrigin();
        if (!bukkit.canHurtEntities() || origin == null) return;
        float damage = HazardRules.fallingBlockDamage(origin.getY() - block.getY(), bukkit.getDamagePerBlock(),
                bukkit.getMaxDamage());
        if (!(damage > 0.0f)) return;
        Material type = bukkit.getBlockData().getMaterial();
        DamageKind kind = org.bukkit.Tag.ANVIL.isTagged(type) ? DamageKind.FALLING_ANVIL
                : type == Material.POINTED_DRIPSTONE ? DamageKind.FALLING_STALACTITE : DamageKind.FALLING_BLOCK;
        CrowdState state = runtime.state();
        ActorSpatialGrid grid = runtime.grid();
        int world = runtime.worldIndex(level);
        double x = block.getX(), y = block.getY(), z = block.getZ();
        for (int cellX = ActorSpatialGrid.cell(x - 1); cellX <= ActorSpatialGrid.cell(x + 1); cellX++)
            for (int cellZ = ActorSpatialGrid.cell(z - 1); cellZ <= ActorSpatialGrid.cell(z + 1); cellZ++)
                for (int slot = grid.firstInCell(world, cellX, cellZ); slot >= 0; slot = grid.nextInCell(slot)) {
                    if ((state.flags[slot] & (CrowdState.ACTIVE | CrowdState.DEAD)) != CrowdState.ACTIVE
                            || Math.abs(state.x[slot] - x) >= 0.79 || Math.abs(state.z[slot] - z) >= 0.79
                            || state.y[slot] >= y + 0.98 || state.y[slot] + 1.8 <= y) continue;
                    NpcDamage.hurt(state, slot, kind, damage, -1);
                    runtime.flush(slot);
                }
    }

    private void fangs(ServerLevel level, net.minecraft.world.entity.projectile.EvokerFangs fangs) {
        net.minecraft.world.entity.LivingEntity owner = fangs.getOwner();
        CrowdState state = runtime.state();
        ActorSpatialGrid grid = runtime.grid();
        int world = runtime.worldIndex(level);
        double x = fangs.getX(), y = fangs.getY(), z = fangs.getZ();
        for (int cellX = ActorSpatialGrid.cell(x - 1); cellX <= ActorSpatialGrid.cell(x + 1); cellX++)
            for (int cellZ = ActorSpatialGrid.cell(z - 1); cellZ <= ActorSpatialGrid.cell(z + 1); cellZ++)
                for (int slot = grid.firstInCell(world, cellX, cellZ); slot >= 0; slot = grid.nextInCell(slot)) {
                    if ((state.flags[slot] & (CrowdState.ACTIVE | CrowdState.DEAD)) != CrowdState.ACTIVE
                            || Math.abs(state.x[slot] - x) >= 0.75 || Math.abs(state.z[slot] - z) >= 0.75
                            || state.y[slot] >= y + 0.8 || state.y[slot] + 1.8 <= y) continue;
                    int outcome = NpcDamage.hurt(state, slot,
                            owner == null ? DamageKind.MAGIC : DamageKind.INDIRECT_MAGIC, 6.0f, NpcDamage.EXTERNAL);
                    if (outcome > NpcDamage.BLOCKED)
                        runtime.attribute(slot, name((owner == null ? fangs : owner).getBukkitEntity()), null);
                    runtime.flush(slot);
                }
    }

    private static Component name(org.bukkit.entity.Entity entity) {
        if (entity == null) return null;
        if (entity instanceof Player player) return player.displayName();

        Component custom = entity.customName();
        return custom != null ? custom : Component.translatable(entity.getType());
    }
}
