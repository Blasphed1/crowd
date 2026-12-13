package dev.smp.crowdsim.kit;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

public final class KitMigration {
    public static final int VERSION = 7, PROFILES = 5;    private static final Set<String> TAKEN_OUT = Set.of("end_crystal", "respawn_anchor", "glowstone", "crossbow");

    private static final Map<String, String> WEAKER_TIERS = Map.of(
            "null_soldier", "ht4:20, lt3:30, ht3:30, lt2:15, ht2:4, lt1:1",
            "null_commander", "ht3:3, lt2:5, ht2:2",
            "null_mace", "ht3:2, lt2:2, ht2:1",
            "null_spear", "ht3:2, lt2:2, ht2:1");
    private static final List<String> GONE = List.of("null_crystal", "null_anchor");

    private KitMigration() { }

    public static boolean kits(YamlConfiguration kits, YamlConfiguration bundled, Collection<String> worn) {        int was = kits.getInt("kits-version", 1);
        if (was >= VERSION) return false;
        kits.set("kits-version", VERSION);
        if (was < 6) soldierProtection(kits);
        if (was >= 2) {
            if (was < 3) giveWraithsPotions(kits);
            if (was < 7 && !kits.contains("kits.creeper_commander") && bundled.contains("kits.creeper_commander"))
                kits.set("kits.creeper_commander", bundled.getConfigurationSection("kits.creeper_commander"));
            giveBuffs(kits);
            return true;
        }
        ConfigurationSection all = kits.getConfigurationSection("kits");
        if (all == null) return true;
        List<String> referenced = new ArrayList<>(List.of(kits.getString("default-kit", ""),
                kits.getString("pvp.team-a", ""), kits.getString("pvp.team-b", "")));
        for (String name : all.getKeys(false)) {
            if (GONE.contains(name) && !referenced.contains(name)) {
                kits.set("kits." + name, null);
                continue;
            }
            String base = "kits." + name + ".";
            for (String list : new String[] {"hotbar", "inventory"}) {
                List<?> items = kits.getList(base + list);
                if (items == null) continue;
                List<Object> kept = new ArrayList<>(items.size());

                for (Object item : items) kept.add(takenOut(item) ? Map.of() : item);
                kits.set(base + list, kept);
            }
            if (takenOut(kits.get(base + "offhand"))) kits.set(base + "offhand", null);
        }
        for (String name : worn)
            if (!kits.contains("kits." + name) && bundled.contains("kits." + name))
                kits.set("kits." + name, bundled.getConfigurationSection("kits." + name));
        giveWraithsPotions(kits);
        giveBuffs(kits);
        return true;
    }

    private static final List<String> BUFFED = List.of("netherite_pvper", "team_b", "null_soldier", "null_commander",
            "null_general", "general_ash", "general_vant", "null_mace", "null_spear", "spoke", "wraith");

    private static void giveBuffs(YamlConfiguration kits) {
        String[] potions = {"strong_strength", "strong_strength", "strong_swiftness", "strong_swiftness",
                "fire_resistance"};
        java.util.Set<String> every = new java.util.LinkedHashSet<>(BUFFED);
        ConfigurationSection all = kits.getConfigurationSection("kits");
        if (all != null) every.addAll(all.getKeys(false));
        for (String kit : every) {
            if (!BUFFED.contains(kit) && !fights(kits, kit)) continue;
            List<?> pack = kits.getList("kits." + kit + ".inventory");
            if (pack == null) continue;
            boolean has = false;
            for (Object item : pack) has |= buff(item);
            if (has) continue;
            List<Object> filled = new ArrayList<>(pack);
            int next = 0;
            for (int i = 0; i < filled.size() && next < potions.length; i++)
                if (filled.get(i) instanceof Map<?, ?> empty && empty.isEmpty() || filled.get(i) == null)
                    filled.set(i, splash(potions[next++]));
            while (next < potions.length && filled.size() < 27) filled.add(splash(potions[next++]));
            kits.set("kits." + kit + ".inventory", filled);
        }
    }

    private static boolean fights(YamlConfiguration kits, String kit) {
        List<?> hotbar = kits.getList("kits." + kit + ".hotbar");
        if (hotbar == null) return false;
        for (Object item : hotbar) {
            String material = item instanceof Map<?, ?> map ? String.valueOf(map.get("material"))
                    : item instanceof ConfigurationSection section ? section.getString("material", "") : String.valueOf(item);
            if (material.endsWith("_sword") || material.endsWith("_axe") || material.equals("mace")
                    || material.equals("trident") || material.equals("bow") || material.equals("crossbow")) return true;
        }
        return false;
    }

    private static Map<String, Object> splash(String potion) {
        return new java.util.LinkedHashMap<>(Map.of("material", "splash_potion", "potion", potion));
    }

    private static boolean buff(Object item) {
        String potion = item instanceof Map<?, ?> map ? String.valueOf(map.get("potion"))
                : item instanceof ConfigurationSection section ? section.getString("potion", "") : "";
        return potion.contains("strength") || potion.contains("swiftness");
    }

    private static void giveWraithsPotions(YamlConfiguration kits) {
        List<?> pack = kits.getList("kits.wraith.inventory");
        if (pack == null) return;
        for (Object item : pack) if (healing(item)) return;
        List<Object> filled = new ArrayList<>(pack);
        int left = 8;
        for (int i = 0; i < filled.size() && left > 0; i++)
            if (filled.get(i) instanceof Map<?, ?> empty && empty.isEmpty() || filled.get(i) == null) {
                filled.set(i, potion());
                left--;
            }
        while (left > 0 && filled.size() < 27) {
            filled.add(potion());
            left--;
        }
        kits.set("kits.wraith.inventory", filled);
    }

    private static Map<String, Object> potion() {
        return new java.util.LinkedHashMap<>(Map.of("material", "splash_potion", "potion", "strong_healing"));
    }

    private static boolean healing(Object item) {
        return item instanceof Map<?, ?> map && "splash_potion".equals(String.valueOf(map.get("material")))
                || item instanceof ConfigurationSection section && "splash_potion".equals(section.getString("material"));
    }

    private static void soldierProtection(YamlConfiguration kits) {
        for (String piece : new String[] {"helmet", "chestplate", "leggings", "boots"}) {
            String at = "kits.null_soldier.armor." + piece + ".enchants.protection";
            if (kits.getInt(at, 0) == 2) kits.set(at, 3);
        }
    }

    public static boolean profiles(YamlConfiguration profiles, YamlConfiguration bundled) {        if (profiles.getInt("profiles-version", 1) >= PROFILES) return false;
        profiles.set("profiles-version", PROFILES);

        if ("Spoke".equals(profiles.getString("profiles.spoke.name"))) profiles.set("profiles.spoke.name", "SpokeIsHere");
        for (String name : GONE) profiles.set("profiles." + name, null);
        ConfigurationSection fresh = bundled.getConfigurationSection("profiles");
        if (fresh != null) for (String name : fresh.getKeys(false))
            if (!profiles.contains("profiles." + name))
                profiles.set("profiles." + name, fresh.getConfigurationSection(name));

        WEAKER_TIERS.forEach((name, old) -> {
            String now = profiles.getString("profiles." + name + ".tiers");
            String better = bundled.getString("profiles." + name + ".tiers");
            if (old.equals(now) && better != null) profiles.set("profiles." + name + ".tiers", better);
        });
        return true;
    }

    private static boolean takenOut(Object item) {
        Object type = item;
        if (item instanceof org.bukkit.inventory.ItemStack stack) type = stack.getType().name();
        else if (item instanceof ConfigurationSection section) type = firstOf(section.getValues(false));
        else if (item instanceof Map<?, ?> map) type = firstOf(map);
        if (!(type instanceof String name)) return false;
        name = name.toLowerCase(java.util.Locale.ROOT);
        return TAKEN_OUT.contains(name.substring(name.indexOf(':') + 1));
    }

    private static Object firstOf(Map<?, ?> map) {
        for (String key : new String[] {"material", "id", "type"}) if (map.get(key) != null) return map.get(key);
        return null;
    }
}
