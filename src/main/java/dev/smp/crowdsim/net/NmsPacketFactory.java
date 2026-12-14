package dev.smp.crowdsim.net;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import com.google.common.collect.HashMultimap;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundAnimatePacket;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundRotateHeadPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundHurtAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import sun.misc.Unsafe;

public final class NmsPacketFactory {
    private static final Unsafe UNSAFE = unsafe();
    private static final EntityDataAccessor<Byte> SKIN_LAYERS = accessor(Avatar.class, "DATA_PLAYER_MODE_CUSTOMISATION");
    private static final EntityDataAccessor<Pose> POSE = accessor(Entity.class, "DATA_POSE");
    private static final EntityDataAccessor<Byte> LIVING_FLAGS = accessor(LivingEntity.class, "DATA_LIVING_ENTITY_FLAGS");
    private static final EntityDataAccessor<Float> HEALTH = accessor(LivingEntity.class, "DATA_HEALTH_ID");
    private static final EntityDataAccessor<Byte> SHARED_FLAGS = accessor(Entity.class, "DATA_SHARED_FLAGS_ID");
    private static final EntityDataAccessor<net.minecraft.world.item.ItemStack> THROWN_ITEM_STACK =
            accessor(ThrowableItemProjectile.class, "DATA_ITEM_STACK");
    private static final Holder<SoundEvent> PLAYER_HURT_SOUND = Holder.direct(SoundEvents.PLAYER_HURT);
    private static final Holder<SoundEvent> PLAYER_DEATH_SOUND = Holder.direct(SoundEvents.PLAYER_DEATH);
    private String skinTexture = "";
    private String skinSignature = "";

    public void setSkinTexture(String texture, String signature) {
        skinTexture = texture == null ? "" : texture;
        skinSignature = signature == null ? "" : signature;
    }

    public static PropertyMap skinProperties(String texture, String signature) {        com.google.common.collect.Multimap<String, Property> properties = HashMultimap.create();
        if (!texture.isBlank()) properties.put("textures", signature.isBlank()
                ? new Property("textures", texture)
                : new Property("textures", texture, signature));
        return new PropertyMap(properties);
    }

    public Packet<?>[] spawn(int entityId, UUID profileId, String name, double x, double y, double z, float yaw, float pitch) {
        return spawn(entityId, profileId, name, x, y, z, yaw, pitch, false);
    }

    public Packet<?>[] spawn(int entityId, UUID profileId, String name, double x, double y, double z,
                             float yaw, float pitch, boolean crouching) {        return spawn(entityId, profileId, name, x, y, z, yaw, pitch, crouching, (byte) 0, "", "");
    }

    public Packet<?>[] spawn(int entityId, UUID profileId, String name, double x, double y, double z,
                             float yaw, float pitch, boolean crouching, byte itemUseState, String texture, String signature) {        String chosenTexture = texture == null || texture.isBlank() ? skinTexture : texture;
        String chosenSignature = signature == null || signature.isBlank() ? skinSignature : signature;
        GameProfile profile = new GameProfile(profileId, name, skinProperties(chosenTexture, chosenSignature));
        ClientboundPlayerInfoUpdatePacket.Entry entry = new ClientboundPlayerInfoUpdatePacket.Entry(
                profileId, profile, false, 0, net.minecraft.world.level.GameType.SURVIVAL, null, true, 0, null);
        ClientboundPlayerInfoUpdatePacket info = allocateInfo(EnumSet.of(
                ClientboundPlayerInfoUpdatePacket.Action.ADD_PLAYER,
                ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LISTED), List.of(entry));
        ClientboundAddEntityPacket add = new ClientboundAddEntityPacket(entityId, profileId, x, y, z,
                pitch, yaw, EntityTypes.PLAYER, 0, Vec3.ZERO, yaw);
        ClientboundSetEntityDataPacket metadata = new ClientboundSetEntityDataPacket(entityId, List.of(
                SynchedEntityData.DataValue.create(SKIN_LAYERS, (byte) 0x7f),
                SynchedEntityData.DataValue.create(POSE, crouching ? Pose.CROUCHING : Pose.STANDING),
                SynchedEntityData.DataValue.create(LIVING_FLAGS, useFlags(itemUseState))));

        return new Packet<?>[]{info, add, metadata};
    }

    public Packet<?> move(int entityId, short dx, short dy, short dz, byte yaw, byte pitch, boolean onGround) {
        return new ClientboundMoveEntityPacket.PosRot(entityId, dx, dy, dz, yaw, pitch, onGround);
    }

    public Packet<?> motion(int entityId, double vxPerTick, double vyPerTick, double vzPerTick) {
        return new ClientboundSetEntityMotionPacket(entityId, new Vec3(vxPerTick, vyPerTick, vzPerTick));
    }

    public Packet<?> head(int entityId, byte yaw) {
        ClientboundRotateHeadPacket packet = allocate(ClientboundRotateHeadPacket.class);
        putInt(packet, "entityId", entityId);
        putByte(packet, "yHeadRot", yaw);
        return packet;
    }

    public Packet<?> pose(int entityId, boolean crouching) {
        return new ClientboundSetEntityDataPacket(entityId, List.of(
                SynchedEntityData.DataValue.create(POSE, crouching ? Pose.CROUCHING : Pose.STANDING)));
    }

    public Packet<?> gliding(int entityId, boolean gliding) {
        return gliding(entityId, gliding, false);
    }

    public Packet<?> gliding(int entityId, boolean gliding, boolean invisible) {
        byte flags = (byte) ((gliding ? 0x80 : 0) | (invisible ? 0x20 : 0));
        return new ClientboundSetEntityDataPacket(entityId, List.of(
                SynchedEntityData.DataValue.create(SHARED_FLAGS, flags),
                SynchedEntityData.DataValue.create(POSE, gliding ? Pose.FALL_FLYING : Pose.STANDING)));
    }

    public Packet<?> chest(int entityId, net.minecraft.world.item.ItemStack stack) {
        return new net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket(entityId, java.util.List.of(
                com.mojang.datafixers.util.Pair.of(net.minecraft.world.entity.EquipmentSlot.CHEST, stack.copy())));
    }

    public Packet<?> itemUse(int entityId, byte state) {
        return new ClientboundSetEntityDataPacket(entityId, List.of(
                SynchedEntityData.DataValue.create(LIVING_FLAGS, useFlags(state))));
    }

    public Packet<?> hurt(int entityId, float yaw) {
        return new ClientboundHurtAnimationPacket(entityId, yaw);
    }

    public Packet<?> deathPose(int entityId) {

        return new ClientboundSetEntityDataPacket(entityId, List.of(
                SynchedEntityData.DataValue.create(POSE, Pose.DYING),
                SynchedEntityData.DataValue.create(HEALTH, 0.0f)));
    }

    public Packet<?> sharedFlags(int entityId, boolean onFire, boolean crouching, boolean sprinting) {
        return sharedFlags(entityId, onFire, crouching, sprinting, false);
    }

    public Packet<?> sharedFlags(int entityId, boolean onFire, boolean crouching, boolean sprinting, boolean invisible) {
        byte flags = (byte) ((onFire ? 0x01 : 0) | (crouching ? 0x02 : 0) | (sprinting ? 0x08 : 0) | (invisible ? 0x20 : 0));
        return new ClientboundSetEntityDataPacket(entityId, List.of(
                SynchedEntityData.DataValue.create(SHARED_FLAGS, flags)));
    }

    public Packet<?> burning(int entityId, boolean onFire) {
        return sharedFlags(entityId, onFire, false, false);
    }

    public Packet<?> offhand(int entityId, net.minecraft.world.item.ItemStack stack) {
        return new net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket(entityId, java.util.List.of(
                com.mojang.datafixers.util.Pair.of(net.minecraft.world.entity.EquipmentSlot.OFFHAND, stack.copy())));
    }

    public Packet<?> stripped(int entityId) {
        java.util.List<com.mojang.datafixers.util.Pair<net.minecraft.world.entity.EquipmentSlot,
                net.minecraft.world.item.ItemStack>> empty = new java.util.ArrayList<>(6);
        for (net.minecraft.world.entity.EquipmentSlot slot : new net.minecraft.world.entity.EquipmentSlot[]{
                net.minecraft.world.entity.EquipmentSlot.MAINHAND, net.minecraft.world.entity.EquipmentSlot.OFFHAND,
                net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
                net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET})
            empty.add(com.mojang.datafixers.util.Pair.of(slot, net.minecraft.world.item.ItemStack.EMPTY));
        return new net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket(entityId, empty);
    }

    public Packet<?> poof(int entityId) {
        ClientboundEntityEventPacket packet = allocate(ClientboundEntityEventPacket.class);
        putInt(packet, "entityId", entityId);
        putByte(packet, "eventId", (byte) 60);
        return packet;
    }

    public Packet<?> totemPop(int entityId) {
        ClientboundEntityEventPacket packet = allocate(ClientboundEntityEventPacket.class);
        putInt(packet, "entityId", entityId);
        putByte(packet, "eventId", (byte) 35);
        return packet;
    }

    public Packet<?> pearl(int id, double x, double y, double z, net.minecraft.world.phys.Vec3 velocity) {
        return new ClientboundAddEntityPacket(id, java.util.UUID.randomUUID(), x, y, z, 0.0f, 0.0f,
                EntityTypes.ENDER_PEARL, 0, velocity, 0.0);
    }

    public Packet<?> pearlThrow(double x, double y, double z, long seed) {
        return new ClientboundSoundPacket(Holder.direct(SoundEvents.ENDER_PEARL_THROW), SoundSource.PLAYERS,
                x, y, z, 1.0f, 1.0f, seed);
    }

    public Packet<?> pearlLand(double x, double y, double z, long seed) {
        return new ClientboundSoundPacket(Holder.direct(SoundEvents.PLAYER_TELEPORT), SoundSource.PLAYERS,
                x, y, z, 1.0f, 1.0f, seed);
    }

    public Packet<?> tntCart(int id, double x, double y, double z) {
        return new ClientboundAddEntityPacket(id, java.util.UUID.randomUUID(), x, y, z, 0.0f, 0.0f,
                EntityTypes.TNT_MINECART, 0, net.minecraft.world.phys.Vec3.ZERO, 0.0);
    }

    public Packet<?> creeper(int id, double x, double y, double z) {
        return new ClientboundAddEntityPacket(id, java.util.UUID.randomUUID(), x, y, z, 0.0f, 0.0f,
                EntityTypes.CREEPER, 0, net.minecraft.world.phys.Vec3.ZERO, 0.0);
    }

    public Packet<?> primedTnt(int id, double x, double y, double z, net.minecraft.world.phys.Vec3 velocity) {
        return new ClientboundAddEntityPacket(id, java.util.UUID.randomUUID(), x, y, z, 0.0f, 0.0f,
                EntityTypes.TNT, 0, velocity, 0.0);
    }

    public Packet<?> endCrystal(int id, double x, double y, double z) {
        return new ClientboundAddEntityPacket(id, java.util.UUID.randomUUID(), x, y, z, 0.0f, 0.0f,
                EntityTypes.END_CRYSTAL, 0, net.minecraft.world.phys.Vec3.ZERO, 0.0);
    }

    public Packet<?> arrow(int id, double x, double y, double z, net.minecraft.world.phys.Vec3 velocity) {
        return new ClientboundAddEntityPacket(id, java.util.UUID.randomUUID(), x, y, z, 0.0f, 0.0f,
                EntityTypes.ARROW, 0, velocity, 0.0);
    }

    public Packet<?>[] firework(int id, int attachEntityId, double x, double y, double z) {
        ClientboundAddEntityPacket add = new ClientboundAddEntityPacket(id, java.util.UUID.randomUUID(), x, y, z,
                0.0f, 0.0f, EntityTypes.FIREWORK_ROCKET, 0, Vec3.ZERO, 0.0);
        ClientboundSetEntityDataPacket data = new ClientboundSetEntityDataPacket(id, List.of(
                SynchedEntityData.DataValue.create(FireworkRocketEntity.DATA_ID_FIREWORKS_ITEM,
                        new net.minecraft.world.item.ItemStack(Items.FIREWORK_ROCKET)),
                SynchedEntityData.DataValue.create(FireworkRocketEntity.DATA_ATTACHED_TO_TARGET,
                        java.util.OptionalInt.of(attachEntityId)),
                SynchedEntityData.DataValue.create(FireworkRocketEntity.DATA_SHOT_AT_ANGLE, false)));
        return new Packet<?>[] {add, data};
    }

    public Packet<?> bowShot(double x, double y, double z, long seed) {
        return new ClientboundSoundPacket(Holder.direct(SoundEvents.ARROW_SHOOT), SoundSource.PLAYERS,
                x, y, z, 1.0f, 1.0f, seed);
    }

    public Packet<?> mainHand(int entityId, net.minecraft.world.item.ItemStack stack) {
        return new net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket(entityId, java.util.List.of(
                com.mojang.datafixers.util.Pair.of(net.minecraft.world.entity.EquipmentSlot.MAINHAND, stack.copy())));
    }

    public Packet<?> potion(int id, double x, double y, double z, net.minecraft.world.phys.Vec3 velocity) {
        return new ClientboundAddEntityPacket(id, java.util.UUID.randomUUID(), x, y, z, 0.0f, 0.0f,
                EntityTypes.SPLASH_POTION, 0, velocity, 0.0);
    }

    public Packet<?> thrownItem(int id, net.minecraft.world.item.ItemStack stack) {
        return new net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket(id, java.util.List.of(
                SynchedEntityData.DataValue.create(THROWN_ITEM_STACK, stack.copy())));
    }

    public Packet<?> potionSplash(double x, double y, double z) {
        return new net.minecraft.network.protocol.game.ClientboundLevelEventPacket(2007,
                net.minecraft.core.BlockPos.containing(x, y, z), 0xF82423, false);
    }

    public Packet<?> takeItem(int itemId, int playerId, int amount) {
        return new ClientboundTakeItemEntityPacket(itemId, playerId, amount);
    }

    public Packet<?> shieldBlock(double x, double y, double z, long seed) {
        return new ClientboundSoundPacket(SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, x, y, z, 1.0f, 1.0f, seed);
    }

    public Packet<?> hurtSound(double x, double y, double z, boolean death, long seed) {
        return new ClientboundSoundPacket(death ? PLAYER_DEATH_SOUND : PLAYER_HURT_SOUND,
                SoundSource.PLAYERS, x, y, z, 1.0f, 1.0f, seed);
    }

    private static byte useFlags(byte state) {
        return state == 0 ? 0 : (byte) (1 | (state == 2 ? 2 : 0));
    }

    public Packet<?> swing(int entityId) {
        ClientboundAnimatePacket packet = allocate(ClientboundAnimatePacket.class);
        putInt(packet, "id", entityId);
        putInt(packet, "action", ClientboundAnimatePacket.SWING_MAIN_HAND);
        return packet;
    }

    public Packet<?> remove(int entityId, UUID profileId) {

        return new ClientboundRemoveEntitiesPacket(entityId);
    }

    public Packet<?> playerInfoRemove(UUID profileId) { return new ClientboundPlayerInfoRemovePacket(List.of(profileId)); }

    private static ClientboundPlayerInfoUpdatePacket allocateInfo(EnumSet<ClientboundPlayerInfoUpdatePacket.Action> actions,
                                                                   List<ClientboundPlayerInfoUpdatePacket.Entry> entries) {
        ClientboundPlayerInfoUpdatePacket packet = allocate(ClientboundPlayerInfoUpdatePacket.class);
        putObject(packet, "actions", actions);
        putObject(packet, "entries", entries);
        return packet;
    }
    private static <T> T allocate(Class<T> type) {
        try { return type.cast(UNSAFE.allocateInstance(type)); }
        catch (InstantiationException exception) { throw new IllegalStateException("Could not allocate NMS packet " + type.getName(), exception); }
    }
    private static void putInt(Object target, String name, int value) { put(target, name, value); }
    private static void putByte(Object target, String name, byte value) { put(target, name, value); }
    private static void putObject(Object target, String name, Object value) { put(target, name, value); }
    private static void put(Object target, String name, Object value) {
        try {
            Field field = target.getClass().getDeclaredField(name);
            long offset = UNSAFE.objectFieldOffset(field);
            if (field.getType() == int.class) UNSAFE.putInt(target, offset, (Integer) value);
            else if (field.getType() == byte.class) UNSAFE.putByte(target, offset, (Byte) value);
            else UNSAFE.putObject(target, offset, value);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Missing expected 26.2 field " + target.getClass().getName() + "." + name, exception);
        }
    }
    private static Unsafe unsafe() {
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            return (Unsafe) field.get(null);
        } catch (ReflectiveOperationException exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> EntityDataAccessor<T> accessor(Class<?> owner, String name) {
        try {
            Field field = owner.getDeclaredField(name);
            field.setAccessible(true);
            return (EntityDataAccessor<T>) field.get(null);
        } catch (ReflectiveOperationException exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }
}
