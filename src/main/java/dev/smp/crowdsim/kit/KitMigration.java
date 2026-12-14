package dev.smp.crowdsim.kit;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

public final class KitMigration {
    public static final int VERSION = 19, PROFILES = 5;    private static final Set<String> TAKEN_OUT = Set.of("end_crystal", "respawn_anchor", "glowstone", "crossbow");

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
            if (was < 8) equipWraithFlameBow(kits);
            if (was < 9) limitWraithSingleTotem(kits);
            if (was < 10) upgradeWraithMaceAndAxe(kits);
            if (was < 11) ensureAllFighterAxes(kits);
            if (was < 12) normalizeNullKits(kits);
            if (was < 13) stripNullHealingPots(kits);
            if (was < 14) ensureUhcWaterBuckets(kits);
            if (was < 15) upgradeAllMacesDensity5(kits);
            if (was < 16) upgradeCommandersElytralessMace(kits);
            if (was < 17) applyNullArmorProt3Ub3(kits);
            if (was < 18) kits.set("kits.null_mace.offhand", "shield");
            if (was < 19) removeMacesFromNormalNulls(kits, bundled);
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
        equipWraithFlameBow(kits);
        limitWraithSingleTotem(kits);
        upgradeWraithMaceAndAxe(kits);
        ensureAllFighterAxes(kits);
        normalizeNullKits(kits);
        stripNullHealingPots(kits);
        ensureUhcWaterBuckets(kits);
        upgradeAllMacesDensity5(kits);
        upgradeCommandersElytralessMace(kits);
        applyNullArmorProt3Ub3(kits);
        removeMacesFromNormalNulls(kits, bundled);
        giveBuffs(kits);
        return true;
    }

    private static void removeMacesFromNormalNulls(YamlConfiguration kits, YamlConfiguration bundled) {
        for (String name : new String[] {"null_soldier", "null_shield", "null_mace", "null_spear"}) {
            if (!kits.contains("kits." + name)) continue;
            for (String list : new String[] {"hotbar", "inventory"}) {
                List<?> items = kits.getList("kits." + name + "." + list);
                if (items == null) continue;
                List<Object> cleaned = new ArrayList<>(items.size());
                for (Object item : items) {
                    String mat = item instanceof Map<?, ?> map ? String.valueOf(map.get("material"))
                            : item instanceof ConfigurationSection s ? s.getString("material", "") : String.valueOf(item);
                    if ("mace".equals(mat) || "wind_charge".equals(mat)) continue;
                    cleaned.add(item);
                }
                kits.set("kits." + name + "." + list, cleaned);
            }
        }
        if (bundled != null && bundled.contains("kits.wraith_cart")) {
            kits.set("kits.wraith_cart", bundled.getConfigurationSection("kits.wraith_cart"));
        }
    }

    private static void applyNullArmorProt3Ub3(YamlConfiguration kits) {
        for (String name : new String[] {
                "null_soldier", "null_shield", "null_commander", "creeper_commander",
                "null_general", "general_ash", "general_vant", "null_mace", "null_spear"
        }) {
            if (!kits.contains("kits." + name)) continue;
            for (String piece : new String[] {"helmet", "chestplate", "leggings", "boots"}) {
                String ench = "kits." + name + ".armor." + piece + ".enchants.";
                kits.set(ench + "protection", 3);
                kits.set(ench + "unbreaking", 3);
                if ("boots".equals(piece)) kits.set(ench + "feather_falling", 4);
            }
        }
    }

    private static void upgradeCommandersElytralessMace(YamlConfiguration kits) {
        for (String name : new String[] {"null_soldier", "null_shield", "null_commander", "null_mace", "null_spear"}) {
            if (!kits.contains("kits." + name)) continue;
            for (String piece : new String[] {"helmet", "chestplate", "leggings", "boots"}) {
                String ench = "kits." + name + ".armor." + piece + ".enchants.";
                kits.set(ench + "protection", 3);
                kits.set(ench + "unbreaking", 3);
                if ("boots".equals(piece)) kits.set(ench + "feather_falling", 4);
            }
        }
        if (kits.contains("kits.null_shield")) {
            kits.set("kits.null_shield.offhand", "totem_of_undying");
            List<Object> shieldHotbar = new ArrayList<>();
            shieldHotbar.add("shield");
            shieldHotbar.add(new java.util.LinkedHashMap<>(Map.of(
                    "material", "netherite_sword",
                    "enchants", new java.util.LinkedHashMap<>(Map.of("sharpness", 3)))));
            shieldHotbar.add(new java.util.LinkedHashMap<>(Map.of(
                    "material", "netherite_axe",
                    "enchants", new java.util.LinkedHashMap<>(Map.of("sharpness", 3)))));
            shieldHotbar.add(new java.util.LinkedHashMap<>(Map.of("material", "golden_apple", "amount", 64)));
            shieldHotbar.add(new java.util.LinkedHashMap<>(Map.of("material", "ender_pearl", "amount", 4)));
            kits.set("kits.null_shield.hotbar", shieldHotbar);
        }
        if (kits.contains("kits.null_mace")) {
            kits.set("kits.null_mace.offhand", "shield");
            List<Object> maceHotbar = new ArrayList<>();
            maceHotbar.add(new java.util.LinkedHashMap<>(Map.of(
                    "material", "mace",
                    "enchants", new java.util.LinkedHashMap<>(Map.of("density", 5)))));
            maceHotbar.add(new java.util.LinkedHashMap<>(Map.of("material", "wind_charge", "amount", 64)));
            maceHotbar.add(new java.util.LinkedHashMap<>(Map.of(
                    "material", "netherite_sword",
                    "enchants", new java.util.LinkedHashMap<>(Map.of("sharpness", 5)))));
            maceHotbar.add(new java.util.LinkedHashMap<>(Map.of(
                    "material", "netherite_axe",
                    "enchants", new java.util.LinkedHashMap<>(Map.of("sharpness", 5)))));
            maceHotbar.add(new java.util.LinkedHashMap<>(Map.of("material", "golden_apple", "amount", 64)));
            maceHotbar.add(new java.util.LinkedHashMap<>(Map.of("material", "ender_pearl", "amount", 16)));
            kits.set("kits.null_mace.hotbar", maceHotbar);
        }
        if (!kits.contains("kits.null_commander")) return;
        kits.set("kits.null_commander.offhand", "totem_of_undying");
        List<Object> hotbar = new ArrayList<>();
        hotbar.add(new java.util.LinkedHashMap<>(Map.of(
                "material", "mace",
                "enchants", new java.util.LinkedHashMap<>(Map.of("density", 5, "wind_burst", 1)))));
        hotbar.add(new java.util.LinkedHashMap<>(Map.of("material", "wind_charge", "amount", 64)));
        hotbar.add(new java.util.LinkedHashMap<>(Map.of(
                "material", "netherite_sword",
                "enchants", new java.util.LinkedHashMap<>(Map.of("sharpness", 5)))));
        hotbar.add(new java.util.LinkedHashMap<>(Map.of(
                "material", "netherite_axe",
                "enchants", new java.util.LinkedHashMap<>(Map.of("sharpness", 5)))));
        hotbar.add(new java.util.LinkedHashMap<>(Map.of("material", "golden_apple", "amount", 64)));
        hotbar.add(new java.util.LinkedHashMap<>(Map.of("material", "ender_pearl", "amount", 8)));
        hotbar.add(new java.util.LinkedHashMap<>(Map.of("material", "cobweb", "amount", 8)));
        hotbar.add("water_bucket");
        hotbar.add("shield");
        kits.set("kits.null_commander.hotbar", hotbar);
        List<?> inv = kits.getList("kits.null_commander.inventory");
        if (inv != null) {
            List<Object> cleaned = new ArrayList<>(inv.size());
            for (Object item : inv) {
                String mat = item instanceof Map<?, ?> map ? String.valueOf(map.get("material"))
                        : item instanceof ConfigurationSection s ? s.getString("material", "") : String.valueOf(item);
                if ("elytra".equals(mat) || "firework_rocket".equals(mat) || "totem_of_undying".equals(mat)) continue;
                cleaned.add(item);
            }
            kits.set("kits.null_commander.inventory", cleaned);
        }
    }

    private static void upgradeAllMacesDensity5(YamlConfiguration kits) {
        ConfigurationSection all = kits.getConfigurationSection("kits");
        if (all == null) return;
        for (String kit : all.getKeys(false)) {
            for (String list : new String[] {"hotbar", "inventory"}) {
                List<?> items = kits.getList("kits." + kit + "." + list);
                if (items == null) continue;
                List<Object> updated = new ArrayList<>(items);
                boolean changed = false;
                for (int i = 0; i < updated.size(); i++) {
                    Object item = updated.get(i);
                    String mat = item instanceof Map<?, ?> map ? String.valueOf(map.get("material"))
                            : item instanceof ConfigurationSection s ? s.getString("material", "") : String.valueOf(item);
                    if ("mace".equals(mat)) {
                        Map<String, Object> enchants = new java.util.LinkedHashMap<>();
                        if (item instanceof Map<?, ?> m && m.get("enchants") instanceof Map<?, ?> em) {
                            for (var e : em.entrySet()) enchants.put(String.valueOf(e.getKey()), e.getValue());
                        } else if (item instanceof ConfigurationSection s && s.isConfigurationSection("enchants")) {
                            var sec = s.getConfigurationSection("enchants");
                            for (String k : sec.getKeys(false)) enchants.put(k, sec.get(k));
                        }
                        enchants.put("density", 5);
                        Map<String, Object> maceMap = new java.util.LinkedHashMap<>();
                        maceMap.put("material", "mace");
                        maceMap.put("enchants", enchants);
                        updated.set(i, maceMap);
                        changed = true;
                    }
                }
                if (changed) kits.set("kits." + kit + "." + list, updated);
            }
        }
    }

    private static void ensureUhcWaterBuckets(YamlConfiguration kits) {
        for (String name : new String[] {
                "null_commander", "creeper_commander", "null_general",
                "general_ash", "general_vant", "spoke", "wraith"
        }) {
            if (!kits.contains("kits." + name)) continue;
            List<?> hotbar = kits.getList("kits." + name + ".hotbar");
            if (hotbar == null || hotbar.size() >= 9) continue;
            boolean hasBucket = false;
            for (Object item : hotbar) {
                String mat = item instanceof Map<?, ?> map ? String.valueOf(map.get("material"))
                        : item instanceof ConfigurationSection s ? s.getString("material", "") : String.valueOf(item);
                if ("water_bucket".equals(mat)) {
                    hasBucket = true;
                    break;
                }
            }
            if (!hasBucket) {
                List<Object> updated = new ArrayList<>(hotbar);
                updated.add("water_bucket");
                kits.set("kits." + name + ".hotbar", updated);
            }
        }
    }

    private static void stripNullHealingPots(YamlConfiguration kits) {
        for (String name : new String[] {
                "null_soldier", "null_shield", "null_commander", "creeper_commander",
                "null_general", "general_ash", "general_vant", "null_mace", "null_spear", "wraith"
        }) {
            if (!kits.contains("kits." + name)) continue;
            for (String list : new String[] {"hotbar", "inventory"}) {
                List<?> items = kits.getList("kits." + name + "." + list);
                if (items == null) continue;
                List<Object> cleaned = new ArrayList<>(items.size());
                for (Object item : items) {
                    if (isHealingPotion(item)) continue;
                    cleaned.add(item);
                }
                kits.set("kits." + name + "." + list, cleaned);
            }
        }
    }

    private static boolean isHealingPotion(Object item) {
        String potion = item instanceof Map<?, ?> map ? String.valueOf(map.get("potion"))
                : item instanceof ConfigurationSection s ? s.getString("potion", "") : "";
        return potion.contains("healing");
    }

    private static void normalizeNullKits(YamlConfiguration kits) {
        for (String name : new String[] {"null_soldier", "null_shield", "null_commander", "null_general", "null_mace", "null_spear"}) {
            if (!kits.contains("kits." + name)) continue;
            for (String list : new String[] {"hotbar", "inventory"}) {
                List<?> items = kits.getList("kits." + name + "." + list);
                if (items == null) continue;
                List<Object> cleaned = new ArrayList<>(items.size());
                for (Object item : items) {
                    String mat = item instanceof Map<?, ?> map ? String.valueOf(map.get("material"))
                            : item instanceof ConfigurationSection s ? s.getString("material", "") : String.valueOf(item);
                    if ("bow".equals(mat) || "arrow".equals(mat) || "spectral_arrow".equals(mat) || "tipped_arrow".equals(mat))
                        continue;
                    if ("totem_of_undying".equals(mat) && !"null_general".equals(name))
                        continue;
                    cleaned.add(item);
                }
                kits.set("kits." + name + "." + list, cleaned);
            }
        }
    }

    private static void ensureAllFighterAxes(YamlConfiguration kits) {
        ConfigurationSection all = kits.getConfigurationSection("kits");
        if (all == null) return;
        for (String kit : all.getKeys(false)) {
            if (!fights(kits, kit)) continue;
            List<?> hotbar = kits.getList("kits." + kit + ".hotbar");
            if (hotbar == null || hotbar.size() >= 9) continue;
            boolean hasAxe = false;
            for (Object item : hotbar) {
                String mat = item instanceof Map<?, ?> map ? String.valueOf(map.get("material"))
                        : item instanceof ConfigurationSection s ? s.getString("material", "") : String.valueOf(item);
                if (mat.endsWith("_axe")) {
                    hasAxe = true;
                    break;
                }
            }
            if (!hasAxe) {
                List<Object> updated = new ArrayList<>(hotbar);
                updated.add(new java.util.LinkedHashMap<>(Map.of(
                        "material", "netherite_axe",
                        "enchants", new java.util.LinkedHashMap<>(Map.of("sharpness", 5)))));
                kits.set("kits." + kit + ".hotbar", updated);
            }
        }
    }

    private static void upgradeWraithMaceAndAxe(YamlConfiguration kits) {
        List<?> hotbar = kits.getList("kits.wraith.hotbar");
        if (hotbar == null) return;
        List<Object> updated = new ArrayList<>(hotbar);
        boolean hasAxe = false;
        for (int i = 0; i < updated.size(); i++) {
            Object item = updated.get(i);
            String mat = item instanceof Map<?, ?> map ? String.valueOf(map.get("material"))
                    : item instanceof ConfigurationSection s ? s.getString("material", "") : String.valueOf(item);
            if ("mace".equals(mat)) {
                Map<String, Object> enchants = new java.util.LinkedHashMap<>();
                if (item instanceof Map<?, ?> m && m.get("enchants") instanceof Map<?, ?> em) {
                    for (var e : em.entrySet()) enchants.put(String.valueOf(e.getKey()), e.getValue());
                } else if (item instanceof ConfigurationSection s && s.isConfigurationSection("enchants")) {
                    var sec = s.getConfigurationSection("enchants");
                    for (String k : sec.getKeys(false)) enchants.put(k, sec.get(k));
                }
                enchants.put("density", 5);
                enchants.put("wind_burst", 3);
                Map<String, Object> maceMap = new java.util.LinkedHashMap<>();
                maceMap.put("material", "mace");
                maceMap.put("enchants", enchants);
                updated.set(i, maceMap);
            } else if (mat.endsWith("_axe")) {
                hasAxe = true;
            }
        }
        if (!hasAxe && updated.size() < 9) {
            updated.add(new java.util.LinkedHashMap<>(Map.of(
                    "material", "netherite_axe",
                    "enchants", new java.util.LinkedHashMap<>(Map.of("sharpness", 5)))));
        }
        kits.set("kits.wraith.hotbar", updated);
    }

    private static void limitWraithSingleTotem(YamlConfiguration kits) {
        kits.set("kits.wraith.offhand", "totem_of_undying");
        for (String list : new String[] {"hotbar", "inventory"}) {
            List<?> items = kits.getList("kits.wraith." + list);
            if (items == null) continue;
            List<Object> cleaned = new ArrayList<>(items.size());
            for (Object item : items) {
                String mat = item instanceof Map<?, ?> map ? String.valueOf(map.get("material"))
                        : item instanceof ConfigurationSection s ? s.getString("material", "") : String.valueOf(item);
                if (!"totem_of_undying".equals(mat)) cleaned.add(item);
            }
            kits.set("kits.wraith." + list, cleaned);
        }
    }

    private static void equipWraithFlameBow(YamlConfiguration kits) {
        List<?> hotbar = kits.getList("kits.wraith.hotbar");
        if (hotbar == null) return;
        List<Object> updatedHotbar = new ArrayList<>(hotbar);
        boolean hasBow = false;
        boolean hasRocket = false;
        int flintSlot = -1;
        for (int i = 0; i < updatedHotbar.size(); i++) {
            Object item = updatedHotbar.get(i);
            String mat = item instanceof Map<?, ?> map ? String.valueOf(map.get("material"))
                    : item instanceof ConfigurationSection s ? s.getString("material", "") : String.valueOf(item);
            if ("bow".equals(mat)) {
                hasBow = true;
                Map<String, Object> bowMap = new java.util.LinkedHashMap<>();
                bowMap.put("material", "bow");
                Map<String, Object> enchants = new java.util.LinkedHashMap<>();
                if (item instanceof Map<?, ?> m && m.get("enchants") instanceof Map<?, ?> em) {
                    for (var e : em.entrySet()) enchants.put(String.valueOf(e.getKey()), e.getValue());
                } else if (item instanceof ConfigurationSection s && s.isConfigurationSection("enchants")) {
                    var sec = s.getConfigurationSection("enchants");
                    for (String k : sec.getKeys(false)) enchants.put(k, sec.get(k));
                }
                enchants.putIfAbsent("flame", 1);
                bowMap.put("enchants", enchants);
                updatedHotbar.set(i, bowMap);
            } else if ("flint_and_steel".equals(mat)) {
                flintSlot = i;
            } else if ("firework_rocket".equals(mat)) {
                hasRocket = true;
            }
        }
        Map<String, Object> flameBow = new java.util.LinkedHashMap<>(Map.of(
                "material", "bow",
                "enchants", new java.util.LinkedHashMap<>(Map.of("flame", 1))));
        if (!hasBow) {
            if (flintSlot >= 0) updatedHotbar.set(flintSlot, flameBow);
            else if (updatedHotbar.size() < 9) updatedHotbar.add(flameBow);
        }
        if (!hasRocket && updatedHotbar.size() < 9) {
            updatedHotbar.add(new java.util.LinkedHashMap<>(Map.of("material", "firework_rocket", "amount", 64)));
        }
        kits.set("kits.wraith.hotbar", updatedHotbar);
        List<?> pack = kits.getList("kits.wraith.inventory");
        if (pack != null) {
            List<Object> updatedPack = new ArrayList<>(pack);
            boolean hasArrow = false;
            for (Object item : updatedPack) {
                String mat = item instanceof Map<?, ?> map ? String.valueOf(map.get("material"))
                        : item instanceof ConfigurationSection s ? s.getString("material", "") : String.valueOf(item);
                if ("arrow".equals(mat) || "spectral_arrow".equals(mat) || "tipped_arrow".equals(mat)) {
                    hasArrow = true;
                    break;
                }
            }
            if (!hasArrow && updatedPack.size() < 27) {
                updatedPack.add(new java.util.LinkedHashMap<>(Map.of("material", "arrow", "amount", 64)));
                kits.set("kits.wraith.inventory", updatedPack);
            }
        }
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
