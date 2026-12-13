package dev.smp.crowdsim.director;

import dev.smp.crowdsim.kit.LoadoutRegistry;
import dev.smp.crowdsim.NpcRuntime;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

public final class DirectorMenuListener implements Listener {
    private final Map<UUID, PendingName> pending = new ConcurrentHashMap<>();

    @EventHandler public void click(InventoryClickEvent event) {
        InventoryHolder holder = event.getView().getTopInventory().getHolder(false);
        boolean director = holder instanceof DirectorMenu || holder instanceof KitManagerMenu;
        boolean editor = holder instanceof KitEditorMenu;
        if (!director && !editor) return;
        Player player = (Player) event.getWhoClicked();
        if (!player.hasPermission(NpcTestCommand.DIRECTOR_PERMISSION)) {
            event.setCancelled(true);
            player.closeInventory();
            return;
        }
        int rawSlot = event.getRawSlot();
        if (editor) {
            editorClick(event, player, (KitEditorMenu) holder, rawSlot);
            return;
        }
        event.setCancelled(true);
        if (rawSlot < 0 || rawSlot >= event.getView().getTopInventory().getSize()) return;
        if (event.getView().getTopInventory().getItem(rawSlot) == null) return;
        boolean decrement = event.isRightClick();
        if (holder instanceof DirectorMenu menu) {
            DirectorMenu.Action button = menu.actionAt(rawSlot);
            boolean big = event.isShiftClick();
            if (button != null) defer(player, menu.runtime(), holder, () -> button.run(player, decrement, big));
            return;
        }
        String action = action(holder, rawSlot);
        if (action != null && holder instanceof KitManagerMenu menu)
            defer(player, menu.runtime(), holder, () -> onManager(player, menu, rawSlot, action));
    }

    private void editorClick(InventoryClickEvent event, Player player, KitEditorMenu menu, int rawSlot) {
        int size = event.getView().getTopInventory().getSize();
        switch (GuiSlotPolicy.editorClick(rawSlot, size, KitEditorSlotMap.editable(rawSlot), event.getClick())) {
            case VANILLA -> { }
            case PLACE -> {
                event.setCancelled(true);
                place(event.getView().getTopInventory(), event.getCurrentItem());
            }
            case REFUSE -> {
                event.setCancelled(true);
                String action = action(menu, rawSlot);
                boolean decrement = event.isRightClick();
                if (action != null) defer(player, menu.runtime(), menu, () -> onEditor(player, menu, action, decrement));
            }
        }
    }

    private static void place(org.bukkit.inventory.Inventory kit, ItemStack item) {
        if (item == null || item.getType().isAir()) return;
        String type = item.getType().name();
        int armor = type.endsWith("_HELMET") ? 0 : type.endsWith("_CHESTPLATE") ? 1 : type.endsWith("_LEGGINGS") ? 2
                : type.endsWith("_BOOTS") ? 3 : type.equals("TOTEM_OF_UNDYING") || type.equals("SHIELD") ? 4 : -1;
        if (armor >= 0 && kit.getItem(armor) == null) {
            kit.setItem(armor, item.clone());
            return;
        }
        for (int i = 0; i < KitEditorSlotMap.HOTBAR_COUNT + KitEditorSlotMap.PACK_COUNT; i++) {
            int slot = i < KitEditorSlotMap.HOTBAR_COUNT ? KitEditorSlotMap.HOTBAR_START + i
                    : KitEditorSlotMap.PACK_START + i - KitEditorSlotMap.HOTBAR_COUNT;
            if (kit.getItem(slot) == null) {
                kit.setItem(slot, item.clone());
                return;
            }
        }
    }

    private static String action(InventoryHolder holder, int slot) {
        if (holder instanceof KitManagerMenu) return switch (slot) {
            case 45 -> "previous"; case 46 -> "next"; case 47 -> "create"; case 48 -> "duplicate";
            case 49 -> "team_a"; case 50 -> "team_b"; case 53 -> "back";
            default -> slot >= 0 && slot < 45 ? "kit" : null;
        };
        if (holder instanceof KitEditorMenu) return switch (slot) {
            case 45 -> "back"; case 46 -> "duplicate"; case 47 -> "weight"; case 48 -> "import"; case 50 -> "save"; case 51 -> "delete"; default -> null;
        };
        return null;
    }

    @EventHandler public void drag(InventoryDragEvent event) {
        InventoryHolder holder = event.getView().getTopInventory().getHolder(false);
        if (!(holder instanceof DirectorMenu || holder instanceof KitManagerMenu || holder instanceof KitEditorMenu)) return;
        if (!(holder instanceof KitEditorMenu) || !(event.getWhoClicked() instanceof Player player)
                || !player.hasPermission(NpcTestCommand.DIRECTOR_PERMISSION)
                || !GuiSlotPolicy.editorDrag(event.getRawSlots(), event.getView().getTopInventory().getSize()))
            event.setCancelled(true);
    }

    @EventHandler public void close(InventoryCloseEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof KitEditorMenu menu
                && event.getPlayer() instanceof Player player) {
            menu.giveBack(player);
            menu.save(player);
        }
    }

    @EventHandler public void drop(org.bukkit.event.player.PlayerDropItemEvent event) {
        if (editing(event.getPlayer()) != null) event.setCancelled(true);
    }

    @EventHandler public void pickUp(org.bukkit.event.entity.EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player player && editing(player) != null) event.setCancelled(true);
    }

    @EventHandler(priority = org.bukkit.event.EventPriority.LOWEST)
    public void death(org.bukkit.event.entity.PlayerDeathEvent event) {
        KitEditorMenu menu = editing(event.getEntity());
        if (menu == null) return;
        menu.giveBack(event.getEntity());
        if (!event.getKeepInventory()) {
            event.getDrops().clear();
            for (ItemStack item : menu.own()) if (item != null) event.getDrops().add(item);
        }
        event.getEntity().closeInventory();
    }

    private static KitEditorMenu editing(Player player) {
        return player.getOpenInventory().getTopInventory().getHolder(false) instanceof KitEditorMenu menu ? menu : null;
    }

    public static void closeEditors() {        for (Player player : Bukkit.getOnlinePlayers()) {
            KitEditorMenu menu = editing(player);
            if (menu == null) continue;
            menu.giveBack(player);
            menu.save(player);
            menu.discard();
            player.closeInventory();
        }
    }

    @EventHandler public void chat(AsyncPlayerChatEvent event) {
        PendingName request = pending.remove(event.getPlayer().getUniqueId());
        if (request == null) return;
        event.setCancelled(true);
        String name = event.getMessage().trim();
        Bukkit.getScheduler().runTask(request.plugin, () -> finishNamePrompt(event.getPlayer(), request, name));
    }

    @EventHandler public void quit(PlayerQuitEvent event) { pending.remove(event.getPlayer().getUniqueId()); }

    private static void copyEditorClick(InventoryClickEvent event, int rawSlot, boolean editable) {
        ItemStack cursor = event.getCursor();
        if (editable) {
            if (cursor != null && !cursor.getType().isAir()) {
                event.getView().getTopInventory().setItem(rawSlot, cursor.clone());
            } else {
                ItemStack draft = event.getView().getTopInventory().getItem(rawSlot);
                if (draft != null && !draft.getType().isAir()) event.setCursor(draft.clone());
            }
        } else if (rawSlot >= event.getView().getTopInventory().getSize()
                && (cursor == null || cursor.getType().isAir())) {
            ItemStack source = event.getCurrentItem();
            if (source != null && !source.getType().isAir()) event.setCursor(source.clone());
        }
    }

    private static void defer(Player player, NpcRuntime runtime, InventoryHolder expected, Runnable action) {
        Bukkit.getScheduler().runTask(runtime.plugin(), () -> {
            if (!player.isOnline() || !player.hasPermission(NpcTestCommand.DIRECTOR_PERMISSION)
                    || player.getOpenInventory().getTopInventory().getHolder(false) != expected) return;
            action.run();
        });
    }

    private void onManager(Player player, KitManagerMenu menu, int slot, String action) {
        NpcRuntime runtime = menu.runtime();
        if (slot < 45 && action.equals("kit")) {
            String name = runtime.kitNameAt(menu.page() * 45 + slot);
            runtime.selectKit(name);
            KitEditorMenu.open(player, runtime, name);
            return;
        }
        switch (action) {
            case "previous" -> KitManagerMenu.open(player, runtime, menu.page() - 1);
            case "next" -> KitManagerMenu.open(player, runtime, menu.page() + 1);
            case "create" -> prompt(player, new PendingName(menu.runtime().plugin(), menu.runtime(), null, null, Operation.CREATE));
            case "duplicate" -> prompt(player, new PendingName(menu.runtime().plugin(), runtime, runtime.selectedKitName(), null, Operation.DUPLICATE));
            case "team_a", "team_b" -> {
                try { runtime.assignTeamKit(action.equals("team_a") ? 0 : 1, runtime.selectedKitName());
                    player.sendMessage("Assigned " + runtime.selectedKitName() + " to " + (action.equals("team_a") ? "Team A" : "Team B") + "."); }
                catch (Exception failure) { player.sendMessage("Could not update team kit: " + failure.getMessage()); }
                KitManagerMenu.open(player, runtime);
            }
            case "back" -> DirectorMenu.open(player, runtime);
            default -> { }
        }
    }

    private void onEditor(Player player, KitEditorMenu menu, String action, boolean decrement) {
        NpcRuntime runtime = menu.runtime();
        try {
            switch (action) {
                case "save" -> menu.save(player);
                case "duplicate" -> {
                    menu.discard();
                    prompt(player, new PendingName(menu.runtime().plugin(), runtime, menu.kitName(), menu, Operation.DUPLICATE));
                }
                case "weight" -> {
                    int weight = runtime.kit(menu.kitName()).weight();
                    runtime.setKitWeight(menu.kitName(), Math.max(0, Math.min(100_000, weight + (decrement ? -1 : 1))));
                    menu.weight();
                }
                case "delete" -> {
                    runtime.deleteKit(menu.kitName());
                    menu.discard();
                    player.sendMessage("Deleted kit " + menu.kitName() + ".");
                    KitManagerMenu.open(player, runtime);
                }
                case "back" -> KitManagerMenu.open(player, runtime);
                case "import" -> menu.fill(player);
                default -> { }
            }
        } catch (Exception failure) { player.sendMessage("Kit operation failed: " + failure.getMessage()); }
    }

    private void prompt(Player player, PendingName request) {
        pending.put(player.getUniqueId(), request);
        player.closeInventory();
        player.sendMessage("Type a kit name in chat (1-32 letters, digits, _ or -). Type cancel to stop.");
    }

    private void finishNamePrompt(Player player, PendingName request, String name) {
        if (name.equalsIgnoreCase("cancel")) { player.sendMessage("Kit edit cancelled."); return; }
        try {
            if (request.operation == Operation.CREATE) {
                if (request.runtime.hasKit(name)) throw new IllegalArgumentException("kit already exists: " + name);
                request.runtime.saveKit(name, new org.bukkit.inventory.ItemStack[5], new org.bukkit.inventory.ItemStack[9]);
            } else {
                KitEditorMenu source = request.editor;
                org.bukkit.inventory.ItemStack[] armor = source == null ? armorFromKit(request.runtime, request.sourceKit) : source.armorDraft();
                org.bukkit.inventory.ItemStack[] hotbar = source == null ? hotbarFromKit(request.runtime, request.sourceKit) : source.hotbarDraft();
                org.bukkit.inventory.ItemStack[] pack = source == null ? null : source.packDraft();
                request.runtime.duplicateKit(request.sourceKit, name, armor, hotbar, pack);
            }
            player.sendMessage("Created kit " + name + ".");
            KitEditorMenu.open(player, request.runtime, name);
        } catch (Exception failure) {
            player.sendMessage("Could not create kit: " + failure.getMessage());
            KitManagerMenu.open(player, request.runtime);
        }
    }

    private static org.bukkit.inventory.ItemStack[] armorFromKit(NpcRuntime runtime, String name) {
        org.bukkit.inventory.ItemStack[] items = new org.bukkit.inventory.ItemStack[5];
        LoadoutRegistry.Kit kit = runtime.kit(name);
        for (int i = 0; i < items.length; i++) items[i] = kit.armorItem(i).isEmpty() ? null
                : org.bukkit.craftbukkit.inventory.CraftItemStack.asBukkitCopy(kit.armorItem(i));
        return items;
    }
    private static org.bukkit.inventory.ItemStack[] hotbarFromKit(NpcRuntime runtime, String name) {
        org.bukkit.inventory.ItemStack[] items = new org.bukkit.inventory.ItemStack[9];
        LoadoutRegistry.Kit kit = runtime.kit(name);
        for (int i = 0; i < items.length; i++) items[i] = kit.hotbarItem(i).isEmpty() ? null
                : org.bukkit.craftbukkit.inventory.CraftItemStack.asBukkitCopy(kit.hotbarItem(i));
        return items;
    }

    private enum Operation { CREATE, DUPLICATE }
    private record PendingName(org.bukkit.plugin.Plugin plugin, NpcRuntime runtime, String sourceKit,
                               KitEditorMenu editor, Operation operation) { }}
