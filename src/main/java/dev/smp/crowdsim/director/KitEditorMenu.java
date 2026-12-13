package dev.smp.crowdsim.director;

import dev.smp.crowdsim.kit.KitImport;
import dev.smp.crowdsim.kit.LoadoutRegistry;
import dev.smp.crowdsim.NpcRuntime;
import net.minecraft.world.item.ItemStack;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.meta.ItemMeta;

public final class KitEditorMenu implements InventoryHolder {
    private final NpcRuntime runtime;
    private final String kitName;
    private Inventory inventory;
    private org.bukkit.inventory.ItemStack[] own, saved;
    private boolean discard;

    private KitEditorMenu(NpcRuntime runtime, String kitName) { this.runtime = runtime; this.kitName = kitName; }
    @Override public Inventory getInventory() { return inventory; }
    public NpcRuntime runtime() { return runtime; }    public String kitName() { return kitName; }
    public static void open(Player player, NpcRuntime runtime, String kitName) {
        KitEditorMenu holder = new KitEditorMenu(runtime, kitName);
        holder.inventory = Bukkit.createInventory(holder, 54, "Edit Kit: " + kitName);
        if (runtime.hasKit(kitName)) {
            LoadoutRegistry.Kit kit = runtime.kit(kitName);
            for (int i = 0; i < KitEditorSlotMap.EQUIPMENT_COUNT; i++) holder.inventory.setItem(i, copy(kit.armorItem(i)));
            for (int i = 0; i < KitEditorSlotMap.PACK_COUNT; i++)
                holder.inventory.setItem(KitEditorSlotMap.PACK_START + i, copy(kit.packItem(i)));
            for (int i = 0; i < KitEditorSlotMap.HOTBAR_COUNT; i++)
                holder.inventory.setItem(KitEditorSlotMap.HOTBAR_START + i, copy(kit.hotbarItem(i)));
        }
        String[] labels = {"Top row: helmet, chest, legs, boots, offhand", "Middle three rows: inventory",
                "Row above the buttons: hotbar", "Closing saves. Your own items are given back."};
        for (int i = 0; i < labels.length; i++) holder.button(5 + i, Material.GRAY_STAINED_GLASS_PANE, labels[i]);
        holder.button(45, Material.ARROW, "Save and go back");
        holder.button(46, Material.NAME_TAG, "Save as new kit");
        holder.weight();
        holder.button(48, Material.ARMOR_STAND, "Copy my inventory into this kit");
        holder.button(50, Material.LIME_DYE, "Save now");
        holder.button(51, Material.BARRIER, "Delete kit");
        player.openInventory(holder.inventory);

        holder.own = copies(player.getInventory().getContents());
        holder.saved = holder.draft();
    }

    public void weight() {        button(47, Material.PAPER, "Random weight: " + (runtime.hasKit(kitName) ? runtime.kit(kitName).weight() : 1)
                + " (left +1, right -1)");
    }

    public void fill(Player player) {        giveBack(player);
        set(0, KitImport.equipment(player));
        set(KitEditorSlotMap.PACK_START, KitImport.pack(player));
        set(KitEditorSlotMap.HOTBAR_START, KitImport.hotbar(player));
    }

    private void set(int start, org.bukkit.inventory.ItemStack[] items) {
        for (int i = 0; i < items.length; i++) inventory.setItem(start + i, items[i]);
    }

    public void giveBack(Player player) {        if (own == null) return;
        player.setItemOnCursor(null);
        player.getInventory().setContents(copies(own));
        player.updateInventory();
    }

    public org.bukkit.inventory.ItemStack[] own() { return copies(own); }
    public void save(Player player) {        if (discard || own == null) return;
        org.bukkit.inventory.ItemStack[] now = draft();
        if (java.util.Arrays.equals(now, saved)) return;
        try {
            runtime.saveKit(kitName, armorDraft(), hotbarDraft(), packDraft());
            saved = now;
            player.sendMessage("Saved kit " + kitName + ". New NPCs will wear it that way.");
        } catch (Exception failure) {
            player.sendMessage("Could not save kit " + kitName + ": " + failure.getMessage());
        }
    }

    public void discard() { discard = true; }
    private org.bukkit.inventory.ItemStack[] draft() { return copies(java.util.Arrays.copyOf(inventory.getContents(), 45)); }

    public org.bukkit.inventory.ItemStack[] armorDraft() { return range(0, KitEditorSlotMap.EQUIPMENT_COUNT); }    public org.bukkit.inventory.ItemStack[] packDraft() { return range(KitEditorSlotMap.PACK_START, KitEditorSlotMap.PACK_COUNT); }    public org.bukkit.inventory.ItemStack[] hotbarDraft() { return range(KitEditorSlotMap.HOTBAR_START, KitEditorSlotMap.HOTBAR_COUNT); }
    private org.bukkit.inventory.ItemStack[] range(int start, int count) {
        org.bukkit.inventory.ItemStack[] items = new org.bukkit.inventory.ItemStack[count];
        for (int i = 0; i < count; i++) items[i] = cloneItem(inventory.getItem(start + i));
        return items;
    }
    private static org.bukkit.inventory.ItemStack[] copies(org.bukkit.inventory.ItemStack[] items) {
        org.bukkit.inventory.ItemStack[] copy = new org.bukkit.inventory.ItemStack[items.length];
        for (int i = 0; i < items.length; i++) copy[i] = cloneItem(items[i]);
        return copy;
    }
    private static org.bukkit.inventory.ItemStack cloneItem(org.bukkit.inventory.ItemStack item) {
        return item == null || item.getType().isAir() ? null : item.clone();
    }
    private static org.bukkit.inventory.ItemStack copy(ItemStack item) { return item == null || item.isEmpty() ? null : CraftItemStack.asBukkitCopy(item); }
    private void button(int slot, Material material, String name) {
        org.bukkit.inventory.ItemStack item = new org.bukkit.inventory.ItemStack(material);
        ItemMeta meta = item.getItemMeta(); meta.setDisplayName(name);
        item.setItemMeta(meta); inventory.setItem(slot, item);
    }
}
