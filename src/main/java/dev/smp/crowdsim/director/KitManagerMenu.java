package dev.smp.crowdsim.director;

import dev.smp.crowdsim.NpcRuntime;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class KitManagerMenu implements InventoryHolder {
    private final NpcRuntime runtime;
    private final int page;
    private Inventory inventory;
    private KitManagerMenu(NpcRuntime runtime, int page) { this.runtime = runtime; this.page = page; }
    @Override public Inventory getInventory() { return inventory; }
    public NpcRuntime runtime() { return runtime; }    public int page() { return page; }
    public static void open(Player player, NpcRuntime runtime) {
        open(player, runtime, 0);
    }
    public static void open(Player player, NpcRuntime runtime, int page) {
        int pageCount = Math.max(1, (runtime.kitCount() + 44) / 45);
        int selectedPage = Math.max(0, Math.min(pageCount - 1, page));
        KitManagerMenu holder = new KitManagerMenu(runtime, selectedPage);
        holder.inventory = Bukkit.createInventory(holder, 54, "Crowd Kits");
        int firstKit = selectedPage * 45;
        for (int i = 0; i < 45 && firstKit + i < runtime.kitCount(); i++) {
            ItemStack item = new ItemStack(Material.CHEST);
            ItemMeta meta = item.getItemMeta();
            String name = runtime.kitNameAt(firstKit + i);
            meta.setDisplayName(name);
            item.setItemMeta(meta);
            holder.inventory.setItem(i, item);
        }
        holder.button(45, Material.ARROW, "Previous kits", "previous");
        holder.button(46, Material.ARROW, "Next kits", "next");
        holder.button(47, Material.EMERALD, "Create kit", "create");
        holder.button(48, Material.NAME_TAG, "Duplicate selected kit", "duplicate");
        holder.button(49, Material.CLOCK, "Set team A kit", "team_a");
        holder.button(50, Material.CLOCK, "Set team B kit", "team_b");
        holder.button(53, Material.BARRIER, "Back to director", "back");
        player.openInventory(holder.inventory);
    }

    private void button(int slot, Material material, String name, String action) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta(); meta.setDisplayName(name);
        item.setItemMeta(meta); inventory.setItem(slot, item);
    }
}
