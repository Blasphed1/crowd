package dev.smp.crowdsim.combat;

import dev.smp.crowdsim.ai.ActorSpatialGrid;
import dev.smp.crowdsim.world.CollisionWorldCache;
import dev.smp.crowdsim.state.CrowdState;
import dev.smp.crowdsim.NpcRuntime;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketType;
import net.minecraft.network.protocol.game.ServerGamePacketListener;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.monster.breeze.Breeze;
import net.minecraft.world.entity.monster.illager.Evoker;
import net.minecraft.world.entity.monster.illager.Pillager;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.entity.monster.skeleton.Bogged;
import net.minecraft.world.entity.monster.skeleton.WitherSkeleton;
import net.minecraft.world.entity.monster.spider.CaveSpider;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.monster.zombie.Drowned;
import net.minecraft.world.entity.monster.zombie.ZombifiedPiglin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.AttackRange;
import net.minecraft.world.item.component.KineticWeapon;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;
import org.bukkit.util.Vector;

public final class LivingHazards {
    private static final int THINK_INTERVAL = 5, MELEE_COOLDOWN = 20, RANGED_COOLDOWN = 40;
    private static final double MAX_SIGHT = 24.0;
    private final NpcRuntime runtime;
    private final java.util.IdentityHashMap<Mob, Long> nextAttack = new java.util.IdentityHashMap<>();

    private final java.util.HashMap<Long, Long> touched = new java.util.HashMap<>();
    public boolean mobsAttack = true;
    public LivingHazards(NpcRuntime runtime) { this.runtime = runtime; }
    private static boolean alive(CrowdState state, int slot) {
        return (state.flags[slot] & (CrowdState.ACTIVE | CrowdState.DEAD)) == CrowdState.ACTIVE;
    }

    public void forget(Entity entity) {        if (entity instanceof Mob mob) nextAttack.remove(mob);
    }

    private static boolean hostile(Mob mob) {

        if (mob instanceof EnderMan || mob instanceof ZombifiedPiglin || mob instanceof Piglin) return false;
        if (mob instanceof Spider && mob.level().getMaxLocalRawBrightness(mob.blockPosition()) >= 12) return false;
        return mob instanceof Enemy;
    }

    private static boolean ranged(Mob mob) {
        return mob instanceof Blaze || mob instanceof Ghast || mob instanceof Guardian || mob instanceof Shulker
                || mob instanceof Witch || mob instanceof Breeze || mob instanceof Evoker || mob instanceof Pillager
                || mob instanceof AbstractSkeleton && mob.getMainHandItem().is(Items.BOW)
                || mob instanceof Drowned && mob.getMainHandItem().is(Items.TRIDENT);
    }

    public void mob(ServerLevel level, Mob mob, long tick, int index) {        if (!mobsAttack || (tick + index) % THINK_INTERVAL != 0 || level.getDifficulty().getId() == 0
                || mob.isNoAi() || mob.getTarget() != null || !mob.isAlive() || !hostile(mob)) return;
        CrowdState state = runtime.state();
        var follow = mob.getAttribute(Attributes.FOLLOW_RANGE);
        double sight = Math.min(MAX_SIGHT, follow == null ? 16.0 : follow.getValue());
        int slot = nearest(level, mob.getX(), mob.getY(), mob.getZ(), sight);
        if (slot < 0) return;
        double dx = state.x[slot] - mob.getX(), dy = state.y[slot] - mob.getY(), dz = state.z[slot] - mob.getZ();
        double flat = Math.sqrt(dx * dx + dz * dz);
        CollisionWorldCache cache = runtime.collisionFor(level);
        boolean seen = cache == null || cache.clearLine(mob.getX(), mob.getEyeY(), mob.getZ(),
                state.x[slot], state.y[slot] + 1.62, state.z[slot]);
        mob.getLookControl().setLookAt(state.x[slot], state.y[slot] + 1.62, state.z[slot]);
        boolean ready = tick >= nextAttack.getOrDefault(mob, 0L);

        if (mob instanceof Creeper creeper) {
            if (flat < 3.0 && Math.abs(dy) < 3.0 && seen) {
                creeper.maxSwell = 20;
                creeper.ignite();
            } else {
                mob.getNavigation().moveTo(state.x[slot], state.y[slot], state.z[slot], 1.0);
            }
            return;
        }
        if (mob instanceof Warden && seen && flat > 3.0 && flat < 15.0 && ready) {
            nextAttack.put(mob, tick + RANGED_COOLDOWN);
            direct(mob, state, slot, DamageKind.SONIC_BOOM, 10.0f);
            return;
        }
        if (ranged(mob)) {
            if (flat > 12.0 || !seen) mob.getNavigation().moveTo(state.x[slot], state.y[slot], state.z[slot], 1.0);
            if (seen && ready) {
                nextAttack.put(mob, tick + RANGED_COOLDOWN);
                shoot(level, mob, state, slot);
            }
            return;
        }
        double reach = mob.getBbWidth() * 0.5 + 0.3 + 0.9;
        if (flat > reach || Math.abs(dy) > 2.0) {
            mob.getNavigation().moveTo(state.x[slot], state.y[slot], state.z[slot], 1.0);
            return;
        }
        var attack = mob.getAttribute(Attributes.ATTACK_DAMAGE);
        if (!ready || !seen || attack == null) return;
        nextAttack.put(mob, tick + MELEE_COOLDOWN);
        float damage = ExplosionRules.difficultyScaled((float) attack.getValue(), DamageKind.MOB_ATTACK, true,
                level.getDifficulty().getId());
        mob.swing(InteractionHand.MAIN_HAND, true);
        int outcome = direct(mob, state, slot, DamageKind.MOB_ATTACK, damage);
        if (!NpcDamage.landed(outcome)) return;
        int difficulty = level.getDifficulty().getId();
        if (mob instanceof CaveSpider && difficulty > 1) {
            state.poisonAmplifier[slot] = 0;
            state.poisonTicks[slot] = Math.max(state.poisonTicks[slot], difficulty == 2 ? 140 : 300);
        }
        if (mob instanceof WitherSkeleton) {
            state.witherAmplifier[slot] = 0;
            state.witherTicks[slot] = Math.max(state.witherTicks[slot], 200);
        }
        if (mob.isOnFire() && mob.getMainHandItem().isEmpty()) NpcDamage.ignite(state, slot, 40 * difficulty);
    }

    private int nearest(ServerLevel level, double x, double y, double z, double range) {
        CrowdState state = runtime.state();
        ActorSpatialGrid grid = runtime.grid();
        int world = runtime.worldIndex(level);
        int best = -1;
        double bestSquared = range * range;
        for (int cellX = ActorSpatialGrid.cell(x - range); cellX <= ActorSpatialGrid.cell(x + range); cellX++)
            for (int cellZ = ActorSpatialGrid.cell(z - range); cellZ <= ActorSpatialGrid.cell(z + range); cellZ++)
                for (int slot = grid.firstInCell(world, cellX, cellZ); slot >= 0; slot = grid.nextInCell(slot)) {
                    if (!alive(state, slot)) continue;
                    double dx = state.x[slot] - x, dy = state.y[slot] - y, dz = state.z[slot] - z;
                    double squared = dx * dx + dy * dy + dz * dz;
                    if (squared < bestSquared) {
                        bestSquared = squared;
                        best = slot;
                    }
                }
        return best;
    }

    private int direct(Mob mob, CrowdState state, int slot, DamageKind kind, float amount) {
        if (kind == DamageKind.SONIC_BOOM)
            amount = ExplosionRules.difficultyScaled(amount, kind, true, mob.level().getDifficulty().getId());
        int outcome = NpcDamage.hurt(state, slot, kind, amount, NpcDamage.EXTERNAL, true, mob.getX(), mob.getZ(), 0);
        if (outcome > NpcDamage.BLOCKED) runtime.attribute(slot, name(mob), null);
        if (NpcDamage.knocksBack(outcome))
            KnockbackRules.hit(state, slot, 0.4, mob.getX() - state.x[slot], mob.getZ() - state.z[slot]);
        runtime.flush(slot);
        return outcome;
    }

    private void shoot(ServerLevel level, Mob mob, CrowdState state, int slot) {
        if (mob instanceof Guardian) {
            direct(mob, state, slot, DamageKind.INDIRECT_MAGIC, level.getDifficulty().getId() == 3 ? 8.0f : 6.0f);
            return;
        }
        var shooter = (org.bukkit.entity.LivingEntity) mob.getBukkitEntity();
        if (mob instanceof Shulker) {
            direct(mob, state, slot, DamageKind.MOB_PROJECTILE, 4.0f);
            return;
        }
        Vector aim = new Vector(state.x[slot] - mob.getX(), state.y[slot] + 1.0 - mob.getEyeY(),
                state.z[slot] - mob.getZ());
        double distance = aim.length();
        if (distance < 1.0e-3) return;
        aim.multiply(1.0 / distance);

        Vector lofted = aim.clone().setY(aim.getY() + distance * 0.012).normalize();
        mob.swing(InteractionHand.MAIN_HAND, true);
        if (mob instanceof Evoker) {
            org.bukkit.World world = level.getWorld();
            world.spawn(new org.bukkit.Location(world, state.x[slot], state.y[slot], state.z[slot]),
                    org.bukkit.entity.EvokerFangs.class, fangs -> fangs.setOwner(shooter));
        } else if (mob instanceof Blaze) {
            shooter.launchProjectile(org.bukkit.entity.SmallFireball.class, aim);
        } else if (mob instanceof Ghast) {
            shooter.launchProjectile(org.bukkit.entity.LargeFireball.class, aim);
        } else if (mob instanceof Breeze) {
            shooter.launchProjectile(org.bukkit.entity.BreezeWindCharge.class, aim.clone().multiply(0.7));
        } else if (mob instanceof Witch) {
            org.bukkit.inventory.ItemStack item = new org.bukkit.inventory.ItemStack(org.bukkit.Material.SPLASH_POTION);
            item.editMeta(org.bukkit.inventory.meta.PotionMeta.class, meta -> meta.setBasePotionType(
                    state.health[slot] >= 8.0f ? PotionType.POISON : PotionType.HARMING));
            shooter.launchProjectile(org.bukkit.entity.ThrownPotion.class, lofted.multiply(0.75))
                    .setItem(item);
        } else if (mob instanceof Drowned) {
            shooter.launchProjectile(org.bukkit.entity.Trident.class, lofted.multiply(1.6));
        } else {
            org.bukkit.entity.Arrow arrow = shooter.launchProjectile(org.bukkit.entity.Arrow.class, lofted.multiply(1.6));
            if (mob instanceof Bogged)
                arrow.addCustomEffect(new PotionEffect(PotionEffectType.POISON, 800, 0), true);
        }
    }

    public static Packet<ServerGamePacketListener> ahead(ServerboundPlayerActionPacket original, Runnable work) {        return new Packet<>() {
            @Override public PacketType<? extends Packet<ServerGamePacketListener>> type() { return original.type(); }
            @Override public void handle(ServerGamePacketListener listener) { work.run(); }
        };
    }

    public static <T extends PacketListener> void schedule(T listener, Packet<T> packet) {        MinecraftServer.getServer().packetProcessor().scheduleIfPossible(listener, packet);
    }

    public void stab(int playerId) {        if (runtime.actorSlots() == 0) return;
        for (Player online : Bukkit.getOnlinePlayers()) {
            ServerPlayer player = ((org.bukkit.craftbukkit.entity.CraftPlayer) online).getHandle();
            if (player.getId() != playerId) continue;
            ItemStack spear = player.getMainHandItem();
            var piercing = spear.get(DataComponents.PIERCING_WEAPON);
            if (piercing == null || player.isSpectator() || player.cannotAttackWithItem(spear, 5)) return;
            float strength = player.getAttackStrengthScale(0.5f);
            float damage = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE)
                    * (0.2f + strength * strength * 0.8f) + sharpness(player, spear) * strength;
            along(player, spear, 0, tickNow(), (state, slot) ->
                    spearHit(player, state, slot, damage, piercing.dealsKnockback()));
            return;
        }
    }

    public void players(long tick) {        if ((tick & 127) == 0) touched.values().removeIf(until -> until <= tick);
        for (Player online : Bukkit.getOnlinePlayers()) {
            ServerPlayer player = ((org.bukkit.craftbukkit.entity.CraftPlayer) online).getHandle();
            if (player.isSpectator() || !player.isAlive()) continue;
            if (player.isAutoSpinAttack()) riptide(player, tick);
            if (!player.isUsingItem()) continue;
            ItemStack used = player.getUseItem();
            KineticWeapon kinetic = used.get(DataComponents.KINETIC_WEAPON);
            if (kinetic != null) charge(player, used, kinetic, tick);
        }
    }

    private void charge(ServerPlayer player, ItemStack spear, KineticWeapon kinetic, long tick) {
        int held = spear.getUseDuration(player) - player.getUseItemRemainingTicks() - kinetic.delayTicks();
        if (held < 0) return;
        Vec3 look = player.getLookAngle();
        double speed = look.dot(KineticWeapon.getMotion(player));
        double base = player.getAttributeBaseValue(Attributes.ATTACK_DAMAGE);
        along(player, spear, kinetic.contactCooldownTicks(), tick, (state, slot) -> {
            double vx = state.knockbackTicks[slot] > 0 ? state.knockbackVelocityX[slot] * 20.0 : state.vx[slot];
            double vz = state.knockbackTicks[slot] > 0 ? state.knockbackVelocityZ[slot] * 20.0 : state.vz[slot];
            double relative = Math.max(0.0, speed - (look.x * vx + look.z * vz));
            boolean push = kinetic.knockbackConditions().map(c -> c.test(held, speed, relative, 1.0)).orElse(false);
            boolean hurts = kinetic.damageConditions().map(c -> c.test(held, speed, relative, 1.0)).orElse(false);
            if (!hurts && !push) return false;
            float damage = hurts ? (float) base + (float) Math.floor(relative * kinetic.damageMultiplier())
                    + sharpness(player, spear) : 0.0f;
            spearHit(player, state, slot, damage, push);
            return true;
        });
    }

    private interface Hit { boolean apply(CrowdState state, int slot); }

    private void along(ServerPlayer player, ItemStack weapon, int cooldown, long tick, Hit hit) {
        CrowdState state = runtime.state();
        ActorSpatialGrid grid = runtime.grid();
        ServerLevel level = player.level();
        int world = runtime.worldIndex(level);
        AttackRange range = player.getAttackRangeWith(weapon);
        Vec3 eye = player.getEyePosition(), look = player.getLookAngle();
        Vec3 from = eye.add(look.scale(range.effectiveMinRange(player)));
        double far = range.effectiveMaxRange(player);
        Vec3 to = eye.add(look.scale(far));
        for (int cellX = ActorSpatialGrid.cell(eye.x - far - 1); cellX <= ActorSpatialGrid.cell(eye.x + far + 1); cellX++)
            for (int cellZ = ActorSpatialGrid.cell(eye.z - far - 1); cellZ <= ActorSpatialGrid.cell(eye.z + far + 1); cellZ++)
                for (int slot = grid.firstInCell(world, cellX, cellZ); slot >= 0; slot = grid.nextInCell(slot)) {
                    if (!alive(state, slot)) continue;
                    long key = (long) player.getId() << 32 | state.entityId[slot] & 0xffffffffL;
                    if (cooldown > 0 && touched.getOrDefault(key, 0L) > tick) continue;
                    if (ExplosionRules.segmentHit(from.x, from.y, from.z, to.x, to.y, to.z,
                            state.x[slot], state.y[slot], state.z[slot], range.hitboxMargin()) < 0) continue;
                    CollisionWorldCache cache = runtime.collisionFor(level);
                    if (cache != null && !cache.clearLine(eye.x, eye.y, eye.z,
                            state.x[slot], state.y[slot] + 1.0, state.z[slot])) continue;
                    if (hit.apply(state, slot) && cooldown > 0) touched.put(key, tick + cooldown);
                }
    }

    private boolean spearHit(ServerPlayer player, CrowdState state, int slot, float damage, boolean push) {
        int outcome = damage > 0.0f ? NpcDamage.hurt(state, slot, DamageKind.SPEAR, damage, NpcDamage.EXTERNAL,
                true, player.getX(), player.getZ(), 0) : NpcDamage.DAMAGED;
        if (outcome > NpcDamage.REJECTED) state.provoke(slot, player.getId());
        if (damage > 0.0f && outcome > NpcDamage.BLOCKED)
            runtime.attribute(slot, player.getBukkitEntity().displayName(), null);
        if (push && outcome > NpcDamage.BLOCKED)
            KnockbackRules.hit(state, slot, 0.4, player.getX() - state.x[slot], player.getZ() - state.z[slot]);
        runtime.flush(slot);
        return true;
    }

    private void riptide(ServerPlayer player, long tick) {
        CrowdState state = runtime.state();
        ActorSpatialGrid grid = runtime.grid();
        int world = runtime.worldIndex(player.level());
        double x = player.getX(), y = player.getY(), z = player.getZ();
        for (int cellX = ActorSpatialGrid.cell(x - 2); cellX <= ActorSpatialGrid.cell(x + 2); cellX++)
            for (int cellZ = ActorSpatialGrid.cell(z - 2); cellZ <= ActorSpatialGrid.cell(z + 2); cellZ++)
                for (int slot = grid.firstInCell(world, cellX, cellZ); slot >= 0; slot = grid.nextInCell(slot)) {
                    if (!alive(state, slot) || Math.abs(state.x[slot] - x) > 1.2 || Math.abs(state.z[slot] - z) > 1.2
                            || Math.abs(state.y[slot] - y) > 1.8) continue;
                    long key = (long) player.getId() << 32 | state.entityId[slot] & 0xffffffffL;
                    if (touched.getOrDefault(key, 0L) > tick) continue;
                    touched.put(key, tick + 20);
                    int outcome = NpcDamage.hurt(state, slot, DamageKind.PLAYER_ATTACK, 8.0f, NpcDamage.EXTERNAL,
                            true, x, z, 0);
                    if (outcome > NpcDamage.REJECTED) state.provoke(slot, player.getId());
                    if (outcome > NpcDamage.BLOCKED)
                        runtime.attribute(slot, player.getBukkitEntity().displayName(), null);
                    if (NpcDamage.knocksBack(outcome))
                        KnockbackRules.hit(state, slot, 0.4, x - state.x[slot], z - state.z[slot]);
                    runtime.flush(slot);
                }
    }

    private static long tickNow() { return Bukkit.getCurrentTick(); }

    private static float sharpness(ServerPlayer player, ItemStack weapon) {
        var holder = player.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
                .getOrThrow(Enchantments.SHARPNESS);
        return WeaponStats.sharpnessBonus(weapon.getEnchantments().getLevel(holder));
    }

    private static net.kyori.adventure.text.Component name(Entity entity) {
        var bukkit = entity.getBukkitEntity();
        var custom = bukkit.customName();
        return custom != null ? custom : net.kyori.adventure.text.Component.translatable(bukkit.getType());
    }
}
