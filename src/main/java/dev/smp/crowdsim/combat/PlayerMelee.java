package dev.smp.crowdsim.combat;

import dev.smp.crowdsim.ai.ActorSpatialGrid;
import dev.smp.crowdsim.state.CrowdState;
import dev.smp.crowdsim.NpcRuntime;
import io.papermc.paper.configuration.GlobalConfiguration;
import net.kyori.adventure.text.Component;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantedItemInUse;
import net.minecraft.world.item.enchantment.EnchantmentTarget;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.phys.Vec3;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;

public final class PlayerMelee {
    private static final double SHOCKWAVE_RADIUS = 3.5;
    private final NpcRuntime runtime;

    public PlayerMelee(NpcRuntime runtime) { this.runtime = runtime; }
    private String lastSwing = "";
    public String lastSwing() { return lastSwing; }
    public boolean inReach(Player attacker, CrowdState state, int slot) {        ServerPlayer handle = ((CraftPlayer) attacker).getHandle();
        double reach = handle.entityInteractionRange()
                + GlobalConfiguration.get().misc.clientInteractionLeniencyDistance.or(3.0);
        return CombatHitRules.withinReach(handle.getX(), handle.getEyeY(), handle.getZ(),
                state.x[slot], state.y[slot], state.z[slot], reach);
    }

    public int attack(Player attacker, CrowdState state, int slot) {        ServerPlayer handle = ((CraftPlayer) attacker).getHandle();
        ServerLevel level = handle.level();
        ItemStack weapon = handle.getMainHandItem();
        ItemEnchantments enchantments = weapon.getEnchantments();
        float strength = handle.getAttackStrengthScale(0.5f);
        boolean sprinting = handle.isSprinting();
        boolean sprintHit = CombatHitRules.isSprintHit(sprinting, strength);
        boolean smash = weapon.is(Items.MACE) && MaceItem.canSmashAttack(handle);
        double fallDistance = handle.fallDistance;
        boolean critical = CombatHitRules.isCritical(strength, handle.onGround(), (float) fallDistance,
                handle.isInWater(), handle.onClimbable(), handle.isPassenger(),
                handle.hasEffect(MobEffects.BLINDNESS), sprinting);
        float attribute = (float) handle.getAttributeValue(Attributes.ATTACK_DAMAGE);
        float sharpness = WeaponStats.sharpnessBonus(level(enchantments, Enchantments.SHARPNESS));
        float maceBonus = smash
                ? CombatHitRules.maceBonus(fallDistance, level(enchantments, Enchantments.DENSITY)) : 0.0f;
        float damage = CombatHitRules.attackDamage(attribute, sharpness, strength, critical, maceBonus);
        float extra = CombatHitRules.extraKnockback(sprintHit, level(enchantments, Enchantments.KNOCKBACK))
                + (float) handle.getAttributeValue(Attributes.ATTACK_KNOCKBACK) / 2.0f;

        lastSwing = "sprinting=" + sprinting + " strength=" + strength + " sprint=" + sprintHit + " crit=" + critical + " smash=" + smash + " extra=" + extra;

        handle.resetAttackStrengthTicker();
        if (!(damage > 0.0f)) return NpcDamage.REJECTED;
        if (sprintHit) sound(level, handle, SoundEvents.PLAYER_ATTACK_KNOCKBACK);

        float before = state.health[slot];
        int outcome = CombatRules.meleeHit(state, slot, smash ? DamageKind.MACE_SMASH : DamageKind.PLAYER_ATTACK,
                damage, NpcDamage.EXTERNAL, handle.getX(), handle.getZ(), handle.getYRot(), extra,
                level(enchantments, Enchantments.BREACH));
        if (outcome == NpcDamage.REJECTED) {
            sound(level, handle, SoundEvents.PLAYER_ATTACK_NODAMAGE);
            return outcome;
        }
        Component weaponName = weapon.getCustomName() == null ? null : attacker.getInventory()
                .getItemInMainHand().displayName();
        runtime.attribute(slot, attacker.displayName(), weaponName);
        if (outcome == NpcDamage.BLOCKED) {
            if (weapon.is(net.minecraft.tags.ItemTags.AXES)) {
                state.shieldDisabledTicks[slot] = 100;
                state.itemUseState[slot] = 0;
            }
            return outcome;
        }
                if (extra > 0.0f) handle.setSprinting(false);
        NpcDamage.ignite(state, slot, 80 * level(enchantments, Enchantments.FIRE_ASPECT));
        boolean fresh = outcome != NpcDamage.DIFFERENCE;
        boolean sweep = !critical && !sprintHit && strength > 0.9f && handle.onGround()
                && weapon.is(net.minecraft.tags.ItemTags.SWORDS)
                && handle.getKnownMovement().horizontalDistanceSqr() < square(handle.getSpeed() * 2.5);
        if (critical) {
            sound(level, handle, SoundEvents.PLAYER_ATTACK_CRIT, 0.55f);
            particles(level, ParticleTypes.CRIT, state, slot, 16);
        }
        if (!critical && !sweep) sound(level, handle,
                strength > 0.9f ? SoundEvents.PLAYER_ATTACK_STRONG : SoundEvents.PLAYER_ATTACK_WEAK);
        if (sharpness > 0.0f) particles(level, ParticleTypes.ENCHANTED_HIT, state, slot, 16);
        int hearts = (int) ((before - state.health[slot]) * 0.5f);
        if (before - state.health[slot] > 2.0f)
            level.sendParticles(ParticleTypes.DAMAGE_INDICATOR, state.x[slot], state.y[slot] + 0.9, state.z[slot],
                    hearts, 0.1, 0.0, 0.1, 0.2);
        if (sweep) sweep(attacker, state, slot, strength, sharpness);
        if (smash) smash(level, handle, state, slot, weapon, enchantments);
        return outcome;
    }

    private void sweep(Player attacker, CrowdState state, int target, float strength, float sharpness) {
        ServerPlayer handle = ((CraftPlayer) attacker).getHandle();
        ServerLevel level = handle.level();
        float base = (float) handle.getAttributeValue(Attributes.ATTACK_DAMAGE)
                * (0.2f + strength * strength * 0.8f);
        float damage = (1.0f + (float) handle.getAttributeValue(Attributes.SWEEPING_DAMAGE_RATIO) * base
                + sharpness) * strength;
        double yaw = Math.toRadians(handle.getYRot());
        sound(level, handle, SoundEvents.PLAYER_ATTACK_SWEEP);
        level.sendParticles(ParticleTypes.SWEEP_ATTACK, handle.getX() - Math.sin(yaw), handle.getY(0.5),
                handle.getZ() + Math.cos(yaw), 0, -Math.sin(yaw), 0.0, Math.cos(yaw), 0.0);
        ActorSpatialGrid grid = runtime.grid();
        int world = state.worldIndex[target];
        double x = state.x[target], y = state.y[target], z = state.z[target];
        for (int cellX = ActorSpatialGrid.cell(x - 2); cellX <= ActorSpatialGrid.cell(x + 2); cellX++) {
            for (int cellZ = ActorSpatialGrid.cell(z - 2); cellZ <= ActorSpatialGrid.cell(z + 2); cellZ++) {
                for (int slot = grid.firstInCell(world, cellX, cellZ); slot >= 0; slot = grid.nextInCell(slot)) {

                    if (slot == target || Math.abs(state.x[slot] - x) >= 1.6 || Math.abs(state.z[slot] - z) >= 1.6
                            || Math.abs(state.y[slot] - y) >= 2.05
                            || handle.distanceToSqr(state.x[slot], state.y[slot], state.z[slot]) >= 9.0) continue;
                    int outcome = NpcDamage.hurt(state, slot, DamageKind.PLAYER_ATTACK, damage, NpcDamage.EXTERNAL,
                            true, handle.getX(), handle.getZ(), 0);
                    if (NpcDamage.landed(outcome)) {
                        runtime.attribute(slot, attacker.displayName(), null);
                        if (NpcDamage.knocksBack(outcome)) KnockbackRules.hit(state, slot, 0.4,
                                handle.getX() - state.x[slot], handle.getZ() - state.z[slot]);
                        else KnockbackRules.rest(state, slot, 0.4);
                        KnockbackRules.knockback(state, slot, 0.4, Math.sin(yaw), -Math.cos(yaw));
                    }
                    runtime.flush(slot);
                }
            }
        }
    }

    private void smash(ServerLevel level, ServerPlayer handle, CrowdState state, int target, ItemStack weapon,
                       ItemEnchantments enchantments) {
        boolean heavy = handle.fallDistance > 5.0;
        handle.setDeltaMovement(handle.getDeltaMovement().with(net.minecraft.core.Direction.Axis.Y, 0.01));
        handle.setIgnoreFallDamageFromCurrentImpulse(true, handle.position());
        handle.connection.send(new ClientboundSetEntityMotionPacket(handle));
        boolean grounded = (state.flags[target] & CrowdState.GROUNDED) != 0;
        if (grounded) handle.setSpawnExtraParticlesOnFall(true);
        sound(level, handle, !grounded ? SoundEvents.MACE_SMASH_AIR
                : heavy ? SoundEvents.MACE_SMASH_GROUND_HEAVY : SoundEvents.MACE_SMASH_GROUND);

        double x = state.x[target], y = state.y[target], z = state.z[target];
        level.levelEvent(2013, net.minecraft.core.BlockPos.containing(x, y - 0.2, z), 750);
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class,
                new net.minecraft.world.phys.AABB(x - 3.8, y - 3.5, z - 3.8, x + 3.8, y + 5.3, z + 3.8))) {
            if (living == handle || living.isSpectator() || living.distanceToSqr(x, y, z) > 12.25) continue;
            Vec3 offset = living.position().subtract(x, y, z);
            double power = (SHOCKWAVE_RADIUS - offset.length()) * 0.7 * (heavy ? 2 : 1)
                    * (1.0 - living.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
            if (!(power > 0.0)) continue;
            Vec3 push = offset.normalize().scale(power);
            living.push(push.x, 0.7, push.z, handle);
            if (living instanceof ServerPlayer player) player.connection.send(new ClientboundSetEntityMotionPacket(player));
        }
        ActorSpatialGrid grid = runtime.grid();
        int world = state.worldIndex[target];
        for (int cellX = ActorSpatialGrid.cell(x - 4); cellX <= ActorSpatialGrid.cell(x + 4); cellX++) {
            for (int cellZ = ActorSpatialGrid.cell(z - 4); cellZ <= ActorSpatialGrid.cell(z + 4); cellZ++) {
                for (int slot = grid.firstInCell(world, cellX, cellZ); slot >= 0; slot = grid.nextInCell(slot)) {
                    if (slot == target || (state.flags[slot] & CrowdState.ACTIVE) == 0) continue;
                    double dx = state.x[slot] - x, dy = state.y[slot] - y, dz = state.z[slot] - z;
                    double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    double power = (SHOCKWAVE_RADIUS - distance) * 0.7 * (heavy ? 2 : 1)
                            * (1.0 - state.armorKnockbackResistance[slot]);
                    if (!(power > 0.0) || distance < 1.0e-4) continue;
                    KnockbackRules.push(state, slot, dx / distance * power, 0.7, dz / distance * power);
                    runtime.flush(slot);
                }
            }
        }

        int windBurstLevel = level(enchantments, Enchantments.WIND_BURST);
        if (windBurstLevel > 0 && !handle.getAbilities().flying && handle.fallDistance >= 1.5f) {
            double burstRadius = 3.5;
            double burstReach = burstRadius * 2.0;
            double windMult = switch (windBurstLevel) {
                case 1 -> 1.2;
                case 2 -> 1.75;
                case 3 -> 2.2;
                default -> 1.5 + 0.35 * (windBurstLevel - 1);
            };
            double cx = handle.getX(), cy = handle.getY(), cz = handle.getZ();
            Vec3 burstOrigin = new Vec3(cx, cy + 0.2, cz);
            for (int cellX = ActorSpatialGrid.cell(cx - burstReach - 1); cellX <= ActorSpatialGrid.cell(cx + burstReach + 1); cellX++) {
                for (int cellZ = ActorSpatialGrid.cell(cz - burstReach - 1); cellZ <= ActorSpatialGrid.cell(cz + burstReach + 1); cellZ++) {
                    for (int slot = grid.firstInCell(world, cellX, cellZ); slot >= 0; slot = grid.nextInCell(slot)) {
                        if ((state.flags[slot] & (CrowdState.ACTIVE | CrowdState.DEAD)) != CrowdState.ACTIVE) continue;
                        double dx = state.x[slot] - cx, dy = state.y[slot] - cy, dz = state.z[slot] - cz;
                        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
                        double power = ExplosionRules.knockback((float) burstRadius, distance, 1.0, 0.0) * windMult;
                        if (!(power > 0.0)) continue;
                        if (level.clip(new net.minecraft.world.level.ClipContext(
                                burstOrigin, new Vec3(state.x[slot], state.y[slot] + 0.9, state.z[slot]),
                                net.minecraft.world.level.ClipContext.Block.COLLIDER,
                                net.minecraft.world.level.ClipContext.Fluid.NONE,
                                net.minecraft.world.phys.shapes.CollisionContext.empty())).getType()
                                != net.minecraft.world.phys.HitResult.Type.MISS) continue;
                        double eyeY = Math.max(0.9, dy + 1.62);
                        double length = Math.sqrt(dx * dx + eyeY * eyeY + dz * dz);
                        if (length > 1.0e-6) {
                            state.windLaunch[slot] = state.y[slot] + 1.0;
                            double pushY = Math.max(eyeY / length * power, Math.min(0.65, power * 0.6));
                            KnockbackRules.push(state, slot, dx / length * power, pushY, dz / length * power);
                            runtime.flush(slot);
                        }
                    }
                }
            }
        }

        EnchantedItemInUse inUse = new EnchantedItemInUse(weapon, EquipmentSlot.MAINHAND, handle);
        for (it.unimi.dsi.fastutil.objects.Object2IntMap.Entry<Holder<Enchantment>> entry : enchantments.entrySet()) {
            if (!entry.getKey().is(Enchantments.WIND_BURST)) continue;
            entry.getKey().value().doPostAttack(level, entry.getIntValue(), inUse, EnchantmentTarget.ATTACKER,
                    handle, level.damageSources().mace(handle));
        }
        handle.resetFallDistance();
    }

    private static int level(ItemEnchantments enchantments, net.minecraft.resources.ResourceKey<Enchantment> key) {
        for (it.unimi.dsi.fastutil.objects.Object2IntMap.Entry<Holder<Enchantment>> entry : enchantments.entrySet())
            if (entry.getKey().is(key)) return entry.getIntValue();
        return 0;
    }

    private static void sound(ServerLevel level, ServerPlayer at, SoundEvent sound) {
        sound(level, at, sound, 1.0f);
    }

    private static void sound(ServerLevel level, ServerPlayer at, SoundEvent sound, float volume) {
        level.playSound(null, at.getX(), at.getY(), at.getZ(), sound, at.getSoundSource(), volume, 1.0f);
    }

    private static void particles(ServerLevel level, net.minecraft.core.particles.SimpleParticleType type,
                                  CrowdState state, int slot, int count) {        level.sendParticles(type, state.x[slot], state.y[slot] + 1.0, state.z[slot], count, 0.25, 0.4, 0.25, 0.1);
    }

    private static double square(double value) { return value * value; }
}
