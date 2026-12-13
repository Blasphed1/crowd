package dev.smp.crowdsim.net;

import dev.smp.crowdsim.kit.LoadoutRegistry;
import com.mojang.datafixers.util.Pair;
import java.util.List;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class ActorLoadoutPackets {
    private final int entityId;
    private final LoadoutRegistry.Kit kit;
    private final NmsPacketFactory packetFactory;
    private final boolean glint;
    private ClientboundSetEquipmentPacket initialEquipment;
    private ClientboundSetEquipmentPacket[] hotbarPackets;
    private ClientboundSetEquipmentPacket emptyBucketPacket;
    private Packet<?>[] itemUsePackets;

    public ActorLoadoutPackets(int entityId, LoadoutRegistry.Kit kit, NmsPacketFactory packetFactory) {
        this(entityId, kit, packetFactory, true);
    }

    public ActorLoadoutPackets(int entityId, LoadoutRegistry.Kit kit, NmsPacketFactory packetFactory, boolean glint) {        this.glint = glint;
        this.entityId = entityId;
        this.kit = kit;
        this.packetFactory = packetFactory;
    }

    public static ItemStack shown(ItemStack stack, boolean glint) {        if (glint || stack.isEmpty() || !stack.hasFoil()) return stack;
        ItemStack plain = stack.copy();
        plain.set(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false);
        return plain;
    }

    private Pair<EquipmentSlot, ItemStack> wear(EquipmentSlot slot, ItemStack stack) {
        return Pair.of(slot, shown(stack, glint));
    }

    public ClientboundSetEquipmentPacket initialEquipment() {
        if (initialEquipment == null) initialEquipment = new ClientboundSetEquipmentPacket(entityId, List.of(
                wear(EquipmentSlot.MAINHAND, kit.hotbarItem(0)),
                wear(EquipmentSlot.OFFHAND, kit.armorItem(4)),
                wear(EquipmentSlot.HEAD, kit.armorItem(0)),
                wear(EquipmentSlot.CHEST, kit.armorItem(1)),
                wear(EquipmentSlot.LEGS, kit.armorItem(2)),
                wear(EquipmentSlot.FEET, kit.armorItem(3))));
        return initialEquipment;
    }

    public ClientboundSetEquipmentPacket hotbarPacket(int slot) {
        if (hotbarPackets == null) hotbarPackets = new ClientboundSetEquipmentPacket[LoadoutRegistry.HOTBAR_SIZE];
        if (hotbarPackets[slot] == null) hotbarPackets[slot] = new ClientboundSetEquipmentPacket(entityId,
                List.of(wear(EquipmentSlot.MAINHAND, kit.hotbarItem(slot))));
        return hotbarPackets[slot];
    }

    public ClientboundSetEquipmentPacket emptyBucketPacket() {
        if (emptyBucketPacket == null) emptyBucketPacket = new ClientboundSetEquipmentPacket(entityId,
                List.of(Pair.of(EquipmentSlot.MAINHAND, new ItemStack(Items.BUCKET))));
        return emptyBucketPacket;
    }

    public int hotbarCount() { return LoadoutRegistry.HOTBAR_SIZE; }

    public Packet<?> itemUsePacket(int state) {
        if (itemUsePackets == null) itemUsePackets = new Packet<?>[]{packetFactory.itemUse(entityId, (byte) 0),
                packetFactory.itemUse(entityId, (byte) 1), packetFactory.itemUse(entityId, (byte) 2)};
        return itemUsePackets[state];
    }
}
