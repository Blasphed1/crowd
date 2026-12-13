package dev.smp.crowdsim.director;

import dev.smp.crowdsim.state.CrowdSpawner;
import dev.smp.crowdsim.combat.DamageKind;
import dev.smp.crowdsim.NpcRuntime;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class DirectorMenu implements InventoryHolder {
    public static final int SPAWN = 0, COMBAT = 1, CROWD = 2, BEHAVIOUR = 3, VIEW = 4;    public static final int NULL = 6;    private static final int KITS_TAB = 5, STATUS = 45, REFRESH = 53;
    private static final int[] PRESETS = {10, 100, 500, 1_000, 10_000, 100_000, 1_000_000};
    private static final String[] TEAMS = {"two teams", "everyone Team A", "everyone Team B", "free for all"};
    private static final String[] TABS = {"Spawn", "Combat", "Crowd", "Behaviour", "View"};
    private static final Material[] TAB_ICONS = {Material.ARMOR_STAND, Material.DIAMOND_SWORD, Material.PLAYER_HEAD,
            Material.COMPASS, Material.SPYGLASS};

    public interface Action { void run(Player player, boolean back, boolean big); }
    private final NpcRuntime runtime;
    private final int tab;
    private final Action[] actions = new Action[54];
    private Inventory inventory;
    private boolean actorIsAlly;

    private DirectorMenu(NpcRuntime runtime, int tab) { this.runtime = runtime; this.tab = tab; }
    @Override public Inventory getInventory() { return inventory; }
    public NpcRuntime runtime() { return runtime; }    public int tab() { return tab; }    public Action actionAt(int slot) { return slot >= 0 && slot < actions.length ? actions[slot] : null; }
    public static void open(Player player, NpcRuntime runtime) { DirectorDialog.open(player, runtime); }

    public static void open(Player player, NpcRuntime runtime, int tab) {
        switch (tab) {
            case COMBAT -> DirectorDialog.openCombat(player, runtime);
            case CROWD -> DirectorDialog.openCrowd(player, runtime);
            case BEHAVIOUR, VIEW -> DirectorDialog.openBehaviourView(player, runtime);
            case NULL -> DirectorDialog.openNull(player, runtime);
            default -> DirectorDialog.open(player, runtime);
        }
    }

    public static void openChest(Player player, NpcRuntime runtime, int tab) {
        DirectorMenu menu = new DirectorMenu(runtime, tab == NULL ? NULL : Math.max(SPAWN, Math.min(VIEW, tab)));
        menu.inventory = Bukkit.createInventory(menu, 54, Component.text("Crowd Director - "
                + (menu.tab == NULL ? "The NULL" : TABS[menu.tab])));
        menu.actorIsAlly = menu.tab == NULL && runtime.summoner().isAlly(player.getUniqueId());
        menu.draw(player);
        player.openInventory(menu.inventory);
    }

    private void draw(Player player) {
        for (int slot = 9; slot < 18; slot++) item(slot, Material.GRAY_STAINED_GLASS_PANE, " ", null, false);
        for (int i = 0; i < TABS.length; i++) {
            int index = i;
            button(i, TAB_ICONS[i], TABS[i], i == tab, (p, back, big) -> open(p, runtime, index),
                    i == tab ? "You are here" : "Open this tab");
        }
        button(KITS_TAB, Material.CHEST, "Kit editor", false, (p, back, big) -> KitManagerMenu.open(p, runtime),
                "Create, edit and assign kits");
        button(6, Material.WITHER_SKELETON_SKULL, "The NULL", tab == NULL, (p, back, big) -> open(p, runtime, NULL),
                tab == NULL ? "You are here" : "Orders, ranks, rod and cannons");
        button(8, Material.BARRIER, "Close", false, (p, back, big) -> p.closeInventory());
        switch (tab) {
            case SPAWN -> spawnTab();
            case COMBAT -> combatTab();
            case CROWD -> crowdTab();
            case BEHAVIOUR -> behaviourTab();
            case NULL -> nullTab();
            default -> viewTab();
        }
        item(STATUS, Material.CLOCK, "Status", List.of(
                "NPCs: " + runtime.actorCount() + " of " + runtime.capacity(),
                "Visible to you: " + runtime.visibleCount(player),
                String.format(java.util.Locale.ROOT, "Last tick: %.2f ms", runtime.lastTickNanos() / 1.0e6),
                "Sending you: " + runtime.bytesPerSecond(player) / 1024 + " KB/s",
                runtime.paused() ? "Movement is paused" : "Running"), false);
        button(REFRESH, Material.SUNFLOWER, "Refresh", false, (p, back, big) -> reopen(p));
    }

    public static boolean importInventory(Player player, NpcRuntime runtime) {        try {
            String name = runtime.importInventory(player);
            player.sendMessage("Imported your armor, hotbar and inventory as kit " + name + ". New NPCs will wear it.");
            return true;
        } catch (IllegalArgumentException | IllegalStateException | java.io.IOException failure) {
            player.sendMessage("Could not import your inventory: " + failure.getMessage());
            return false;
        }
    }

    private void spawnTab() {
        for (int i = 0; i < PRESETS.length; i++) {
            int count = PRESETS[i];
            set(19 + i, Material.EGG, count + (count == 1 ? " NPC" : " NPCs"), runtime.spawnCount() == count,
                    (back, big) -> runtime.setSpawnCount(count), "Pick this many");
        }
        set(28, Material.RED_DYE, "Fewer", false, (back, big) -> runtime.setSpawnCount(DirectorValues.step(
                runtime.spawnCount(), big ? -100 : -10, 1, runtime.capacity())), "-10, shift -100");
        item(29, Material.PAPER, "Count: " + runtime.spawnCount(), null, false);
        set(30, Material.LIME_DYE, "More", false, (back, big) -> runtime.setSpawnCount(DirectorValues.step(
                runtime.spawnCount(), big ? 100 : 10, 1, runtime.capacity())), "+10, shift +100");
        String mode = runtime.spawnNeutralMode() ? "Neutral" : runtime.spawnPvp() ? "PvP" : "Wander";
        set(31, runtime.spawnNeutralMode() ? Material.YELLOW_BANNER
                        : runtime.spawnPvp() ? Material.RED_BANNER : Material.GREEN_BANNER,
                "Mode: " + mode, false, (back, big) -> {
                    int next = Math.floorMod((runtime.spawnNeutralMode() ? 2 : runtime.spawnPvp() ? 1 : 0)
                            + (back ? -1 : 1), 3);
                    runtime.setSpawnPvp(next == 1);
                    runtime.setSpawnNeutralMode(next == 2);
                }, "Wander: stroll and socialise", "PvP: attack on sight",
                "Neutral: only fight back");
        set(32, Material.SHIELD, "Teams: " + TEAMS[runtime.teamMode()], false,
                (back, big) -> runtime.setTeamMode(Math.floorMod(runtime.teamMode() + (back ? -1 : 1), 4)),
                "Used by PvP spawns");
        set(33, Material.MAP, "Spawn radius: " + (int) runtime.spawnRadius(), false,
                (back, big) -> runtime.setSpawnRadius(DirectorValues.step(runtime.spawnRadius(),
                        (back ? -1 : 1) * (big ? 25 : 5), 1, 128)), "Left +5, right -5, shift by 25");
        set(34, Material.ENDER_CHEST, "Random kits: " + onOff(runtime.randomKitPool()), runtime.randomKitPool(),
                (back, big) -> runtime.toggleRandomKitPool(), "Each NPC rolls a kit by weight");
        String chosen = runtime.chosenKit();
        for (int i = 0; i < Math.min(9, runtime.kitCount()); i++) {
            String name = runtime.kitNameAt(i);

            if (i == 8 && chosen != null && !shown(chosen, 8)) name = chosen;
            String kit = name;
            boolean picked = kit.equals(chosen);
            set(36 + i, Material.IRON_CHESTPLATE, "Kit: " + kit, picked, (back, big) -> {
                if (picked) runtime.unchooseKit();
                else runtime.chooseKit(kit);
            }, picked ? "Click again to go back to team kits" : "Use for every new spawn");
        }
        button(47, Material.ARMOR_STAND, "Import my inventory", false, (p, back, big) -> {
            importInventory(p, runtime);
            reopen(p);
        }, "Copies your armor, offhand and hotbar", "New NPCs will wear it");
        button(49, Material.EMERALD_BLOCK, "SPAWN " + runtime.spawnCount() + " " + mode, true, (p, back, big) -> {
            p.sendMessage("Spawned " + runtime.spawnConfigured(p.getLocation()) + " NPCs.");
            reopen(p);
        }, "Around where you stand", "Kit: " + (runtime.randomKitPool() ? "random"
                : runtime.chosenKit() != null ? runtime.chosenKit() : "team and default kits"));
    }

    private void combatTab() {
        toggle(19, Material.TOTEM_OF_UNDYING, "Mortal", runtime.mortal(), () -> runtime.setMortal(!runtime.mortal()),
                "Off: nobody can die");
        toggle(20, Material.HOPPER, "Drop items on death", runtime.dropItems(),
                () -> runtime.setDropItems(!runtime.dropItems()), "Kit and picked up items");
        toggle(21, Material.ZOMBIE_HEAD, "Mobs hunt NPCs", runtime.mobsAttack(),
                () -> runtime.setMobsAttack(!runtime.mobsAttack()), "Hostile mobs go after them");
        toggle(25, Material.PLAYER_HEAD, "All go for the players", runtime.swarmLonePlayer(),
                () -> runtime.setSwarmLonePlayer(!runtime.swarmLonePlayer()),
                "When only one player can be attacked");
        set(22, Material.TARGET, "Attackers per player: "
                        + (runtime.maxAttackers() == 0 ? "no limit" : runtime.maxAttackers()), false,
                (back, big) -> runtime.setMaxAttackers(runtime.maxAttackers() + (back ? -1 : 1) * (big ? 5 : 1)),
                "How many gang up unprovoked", "0 = no limit");
        set(23, Material.IRON_SWORD, "Aggression: " + runtime.aggression(), false,
                (back, big) -> runtime.setAggression(DirectorValues.step(runtime.aggression(),
                        (back ? -1 : 1) * (big ? 0.5 : 0.1), 0.25, 3.0)), "Left up, right down");
        set(24, Material.RED_BED, "Respawn: " + respawnLabel(), false, (back, big) -> {
            int now = runtime.respawnDelayTicks(), by = big ? 200 : 20;
            runtime.setRespawnDelayTicks(back ? (now <= 0 ? -1 : Math.max(0, now - by))
                    : now < 0 ? 0 : Math.min(72_000, now + by));
        }, "Left longer, right shorter", "Shift: 10 seconds a click");
    }

    private void crowdTab() {
        item(18, Material.PAPER, "Everyone alive", List.of("These change NPCs already spawned"), false);
        crowd(19, Material.GREEN_BANNER, "Make all wander", () -> runtime.setAllModes(CrowdSpawner.WANDER_MODE),
                "NPCs now wandering: ");
        crowd(20, Material.RED_BANNER, "Make all PvP", () -> runtime.setAllModes(CrowdSpawner.PVP_MODE),
                "NPCs now fighting: ");
        crowd(21, Material.YELLOW_BANNER, "Make all neutral", () -> runtime.setAllModes(CrowdSpawner.NEUTRAL_MODE),
                "NPCs now neutral: ");
        button(22, Material.ENDER_PEARL, "Bring them to me", false, (p, back, big) -> {
            p.sendMessage("Moved " + runtime.gather(p.getLocation()) + " NPCs.");
            reopen(p);
        }, "Spread over the spawn radius");
        crowd(23, Material.GOLDEN_APPLE, "Heal all", runtime::healAll, "NPCs healed: ");
        set(24, Material.CRAFTING_TABLE, "Give all the selected kit", false,
                (back, big) -> runtime.applySelectedKitToAll(), "Kit: " + runtime.selectedKitName());
        button(28, Material.WOODEN_SWORD, "Damage nearby", false, (p, back, big) -> {
            p.sendMessage("Damaged " + runtime.damageActors(p.getLocation(), 16, 4.0f, DamageKind.MAGIC) + " NPCs.");
            reopen(p);
        }, "2 hearts within 16 blocks");
        button(29, Material.NETHERITE_SWORD, "Kill nearby", false, (p, back, big) -> {
            p.sendMessage("Killed " + runtime.damageActors(p.getLocation(), 16, Float.MAX_VALUE, DamageKind.KILL)
                    + " NPCs.");
            reopen(p);
        }, "Within 16 blocks");
        button(33, Material.TNT, "Kill everyone", false, (p, back, big) -> {
            if (!big) { p.sendMessage("Shift click to kill every NPC."); return; }
            p.sendMessage("Killed " + runtime.damageActors(null, 0, Float.MAX_VALUE, DamageKind.KILL) + " NPCs.");
            reopen(p);
        }, "Shift click");
        button(34, Material.LAVA_BUCKET, "Remove everyone", false, (p, back, big) -> {
            if (!big) { p.sendMessage("Shift click to remove every NPC."); return; }
            runtime.clear();
            reopen(p);
        }, "No deaths, no drops", "Shift click");
    }

    private void behaviourTab() {
        set(19, Material.LEATHER_BOOTS, "Walking speed: " + runtime.movementSpeed(), false,
                (back, big) -> runtime.setMovementSpeed(DirectorValues.step(runtime.movementSpeed(),
                        (back ? -1 : 1) * (big ? 0.5 : 0.1), 0.25, 3.0)), "Left up, right down");
        set(20, Material.ENDER_EYE, "Head tracking: " + runtime.headTracking(), false,
                (back, big) -> runtime.setHeadTracking(DirectorValues.step(runtime.headTracking(),
                        (back ? -1 : 1) * (big ? 0.5 : 0.1), 0.25, 3.0)), "How quickly they turn to look");
        toggle(21, Material.REDSTONE_TORCH, "Paused", runtime.paused(), () -> runtime.setPaused(!runtime.paused()),
                "Freeze all movement");
        item(23, Material.WRITABLE_BOOK, "Personalities", wrap(runtime.personalitySummary(), 40, 12), false);
    }

    private void viewTab() {
        toggle(19, Material.NAME_TAG, "Name tags", runtime.nametagsVisible(),
                () -> runtime.setNametagsVisible(!runtime.nametagsVisible()), "Shown above heads");
        set(20, Material.GLASS, "Visible cap: " + runtime.visibleCap(), false,
                (back, big) -> runtime.setVisibleCap(back ? Math.max(1, runtime.visibleCap() / 2)
                        : Math.min(runtime.capacity(), runtime.visibleCap() * 2)),
                "Most NPCs each player is sent", "Left double, right halve");
        set(21, Material.REPEATER, "Update rate: x" + runtime.bandwidthMultiplier(), false,
                (back, big) -> runtime.setBandwidthMultiplier(Math.max(0.25,
                        Math.min(8.0, runtime.bandwidthMultiplier() * (back ? 0.5 : 2.0)))),
                "Higher is smoother and costs more");
        toggle(23, Material.BLACK_CONCRETE, "NULL soldiers", runtime.nullSoldiers(),
                () -> runtime.setNullSoldiers(!runtime.nullSoldiers()), "Black skins and scrambled names for new NPCs");
        toggle(22, Material.ARROW, "Hit diagnostics", runtime.hitDebugEnabled(), runtime::toggleHitDebug,
                "Shows why a hit landed or not");
    }

    private void nullTab() {
        run(18, Material.WHITE_BANNER, "Free", "npctest order free", false, "They fight as they please");
        run(19, Material.BLACK_BANNER, "Hold", "npctest order hold", false, "Stand still and watch");
        run(20, Material.PAINTING, "Fall in here", "npctest order form", false, "Ranks behind where you stand,",
                "facing your way");
        run(21, Material.LEAD, "Follow me", "npctest order follow", false, "They march behind you");
        run(22, Material.COMPASS, "March there", "npctest order march", true, "To the block you look at");
        button(23, Material.CROSSBOW, "Attack nearest player", false, (p, back, big) -> {
            Player victim = null;
            double best = Double.MAX_VALUE;
            for (Player other : p.getWorld().getPlayers()) {
                if (other.equals(p) || runtime.summoner().isAlly(other.getUniqueId())) continue;
                double away = other.getLocation().distanceSquared(p.getLocation());
                if (away < best) { best = away; victim = other; }
            }
            if (victim == null) p.sendMessage("There is nobody else to set them on.");
            else p.performCommand("npctest order attack " + victim.getName());
        }, "Every one of them, at that one player");
        run(24, Material.ENDER_EYE, "Spoke: watch", "npctest spoke watch", false, "Stalks the nearest player",
                "from a distance, never swings");
        button(52, Material.DRAGON_HEAD, "Spoke: duel nearest", false, (p, back, big) -> {
            Player victim = null;
            double best = Double.MAX_VALUE;
            for (Player other : p.getWorld().getPlayers()) {
                double away = other.getLocation().distanceSquared(p.getLocation());
                if (!other.equals(p) && away < best) { best = away; victim = other; }
            }
            p.performCommand("npctest spoke duel " + (victim == null ? p.getName() : victim.getName()));
        }, "The rest ring the fight", "With nobody else about, that is you");
        run(49, Material.FEATHER, "Spoke: stand down", "npctest spoke free", false);
        button(46, Material.ARMOR_STAND, "Kneel to me", false, (p, back, big) -> {
            p.performCommand("npctest order kneel " + p.getName());
            reopen(p);
        }, "The ranked NULL bow,", "nearest first");
        run(13, Material.GOAT_HORN, "Play the army", "npctest script run army", true, "Clears, flies in an army,",
                "falls in and kneels");
        run(14, Material.GOLDEN_SWORD, "Play the duel", "npctest script run duel", true, "Clears, rings you and",
                "Spoke steps in");
        run(12, Material.CLOCK, "Play the entrance", "npctest script run entrance", true, "scripts/entrance.yml,",
                "aimed where you look");
        run(26, Material.ELYTRA, "Fly them in", "npctest fly null_soldier 8", true, "Eight soldiers, on elytra,",
                "to where you look");
        boolean ally = actorIsAlly;
        button(25, ally ? Material.LIME_DYE : Material.GRAY_DYE, "You are " + (ally ? "their ally" : "fair game"), ally,
                (p, back, big) -> {
                    runtime.summoner().setAlly(p.getUniqueId(), !ally);
                    reopen(p);
                }, "Allies are never attacked by the NULL");

        java.util.List<String> profiles = runtime.profileNames();
        for (int i = 0; i < Math.min(18, profiles.size()); i++) {
            String name = profiles.get(i);
            button(27 + i, Material.SKELETON_SKULL, name, false, (p, back, big) -> {
                if (back && big) p.performCommand("npctest rod " + name + " 5");
                else p.performCommand("npctest profile " + (back ? "convert " : "spawn ") + name + " " + (big ? 10 : 1));
                reopen(p);
            }, "Left: spawn one here", "Right: turn the nearest into one", "Shift left: ten at once",
                    "Shift right: a rod that calls them", "In reserve: " + runtime.summoner().reserve().left(name));
        }
        run(47, Material.WITHER_ROSE, "Wither strike", "npctest cannon wither 40 gameplay", true,
                "Blue skulls on the block you look at", "Hurts, breaks nothing");
        run(48, Material.FIREWORK_STAR, "Strike (show only)", "npctest cannon wither 40 cinematic", true,
                "All of the sight, none of the harm");
        run(50, Material.SCULK_SHRIEKER, "Drop wardens", "npctest cannon mob warden 3", true, "Where you look");
        run(51, Material.BARRIER, "Stand the cannons down", "npctest cannon clear", false);
    }

    private void run(int slot, Material material, String name, String command, boolean aimed, String... lore) {
        button(slot, material, name, false, (player, back, big) -> {
            if (aimed) player.closeInventory();
            player.performCommand(command);
            if (!aimed) reopen(player);
        }, lore);
    }

    private boolean shown(String kit, int places) {
        for (int i = 0; i < places; i++) if (runtime.kitNameAt(i).equals(kit)) return true;
        return false;
    }

    private String respawnLabel() {
        int ticks = runtime.respawnDelayTicks();
        return ticks < 0 ? "off" : ticks == 0 ? "at once" : "after " + ticks / 20 + " s";
    }

    private static String onOff(boolean value) { return value ? "on" : "off"; }

    private void reopen(Player player) { open(player, runtime, tab); }

    private void set(int slot, Material material, String name, boolean selected,
                     java.util.function.BiConsumer<Boolean, Boolean> change, String... lore) {        button(slot, material, name, selected, (player, back, big) -> {
            change.accept(back, big);
            reopen(player);
        }, lore);
    }

    private void toggle(int slot, Material material, String name, boolean value, Runnable flip, String lore) {
        set(slot, material, name + ": " + onOff(value), value, (back, big) -> flip.run(), lore);
    }

    private void crowd(int slot, Material material, String name, java.util.function.IntSupplier work, String report) {
        button(slot, material, name, false, (player, back, big) -> {
            player.sendMessage(report + work.getAsInt());
            reopen(player);
        });
    }

    private void button(int slot, Material material, String name, boolean selected, Action action, String... lore) {
        item(slot, material, name, List.of(lore), selected);
        actions[slot] = action;
    }

    private void item(int slot, Material material, String name, List<String> lore, boolean selected) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(text(name, selected ? NamedTextColor.GREEN : NamedTextColor.WHITE));
        if (lore != null) meta.lore(lore.stream().map(line -> text(line, NamedTextColor.GRAY)).toList());
        if (selected) meta.setEnchantmentGlintOverride(true);
        meta.addItemFlags(ItemFlag.values());
        stack.setItemMeta(meta);
        inventory.setItem(slot, stack);
    }

    private static Component text(String value, TextColor color) {
        return Component.text(value, color).decoration(TextDecoration.ITALIC, false);
    }

    private static List<String> wrap(String text, int width, int maximumLines) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            if (line.length() + word.length() >= width && !line.isEmpty()) {
                if (lines.size() == maximumLines - 1) { line.append("..."); break; }
                lines.add(line.toString());
                line.setLength(0);
            }
            if (!line.isEmpty()) line.append(' ');
            line.append(word);
        }
        lines.add(line.toString());
        return lines;
    }
}
