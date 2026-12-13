package dev.smp.crowdsim.kit;

import dev.smp.crowdsim.state.CrowdState;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

public final class KitImport {
    private static final String SUFFIX = "_inv";

    private KitImport() { }

    public static String kitName(String playerName) {        String name = playerName.replaceAll("[^A-Za-z0-9_-]", "");
        if (name.isEmpty()) name = "imported";
        return name.substring(0, Math.min(name.length(), 32 - SUFFIX.length())) + SUFFIX;
    }

    public static String spawnKit(String requested, boolean randomPool, String chosen) {        if (requested != null) return requested;
        return randomPool ? "random" : chosen;
    }

    public static ItemStack[] equipment(Player player) {        PlayerInventory inventory = player.getInventory();
        return new ItemStack[] {copy(inventory.getHelmet()), copy(inventory.getChestplate()),
                copy(inventory.getLeggings()), copy(inventory.getBoots()), copy(inventory.getItemInOffHand())};
    }

    public static ItemStack[] hotbar(Player player) {        ItemStack[] items = new ItemStack[CrowdState.HOTBAR_SIZE];
        for (int i = 0; i < items.length; i++) items[i] = copy(player.getInventory().getItem(i));
        return items;
    }

    public static ItemStack[] pack(Player player) {        ItemStack[] items = new ItemStack[27];
        for (int i = 0; i < items.length; i++)
            items[i] = copy(player.getInventory().getItem(CrowdState.HOTBAR_SIZE + i));
        return items;
    }

    private static ItemStack copy(ItemStack item) {
        return item == null || item.getType().isAir() ? null : item.clone();
    }
}
