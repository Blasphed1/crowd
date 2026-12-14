package dev.smp.crowdsim.kit;

import dev.smp.crowdsim.combat.WeaponStats;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.meta.ArmorMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.bukkit.inventory.meta.trim.TrimPattern;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.craftbukkit.enchantments.CraftEnchantment;

public final class LoadoutRegistry {
    public static final int HOTBAR_SIZE = 9;
    private static final int PACK_SIZE = 27;
    private static final int MAX_KITS = 256;
    private Map<String, Kit> byName = Map.of();
    private Kit[] byId = new Kit[0];
    private Kit[] weightedKits = new Kit[0];
    private int[] weightPrefix = new int[0];
    private int totalWeight;
    private short defaultKitId;
    private short teamAKitId;
    private short teamBKitId;

    public static Definitions parseDefinitions(YamlConfiguration yaml) {
        ConfigurationSection section = yaml.getConfigurationSection("kits");
        if (section == null || section.getKeys(false).isEmpty()) throw new IllegalArgumentException("kits.yml must define kits");
        if (section.getKeys(false).size() > MAX_KITS) throw new IllegalArgumentException("kits.yml supports at most " + MAX_KITS + " kits");
        Map<String, KitDefinition> definitions = new LinkedHashMap<>();
        for (String name : section.getKeys(false)) {
            ConfigurationSection kit = section.getConfigurationSection(name);
            if (kit == null) throw new IllegalArgumentException("kit '" + name + "' must be a section");
            ConfigurationSection armor = kit.getConfigurationSection("armor");
            ItemDefinition[] armorItems = new ItemDefinition[5];
            if (armor != null) {
                armorItems[0] = parseItem(armor.get("helmet"), true);
                armorItems[1] = parseItem(armor.get("chestplate"), true);
                armorItems[2] = parseItem(armor.get("leggings"), true);
                armorItems[3] = parseItem(armor.get("boots"), true);
            }
            armorItems[4] = parseItem(kit.get("offhand"), false);
            List<?> sourceHotbar = kit.getList("hotbar", List.of());
            if (sourceHotbar.size() > HOTBAR_SIZE) throw new IllegalArgumentException("kit '" + name + "' hotbar has more than nine entries");
            ItemDefinition[] hotbar = new ItemDefinition[HOTBAR_SIZE];
            for (int i = 0; i < sourceHotbar.size(); i++) hotbar[i] = parseItem(sourceHotbar.get(i), false);

            List<?> sourcePack = kit.getList("inventory", List.of());
            if (sourcePack.size() > PACK_SIZE) throw new IllegalArgumentException("kit '" + name + "' inventory has more than 27 entries");
            ItemDefinition[] pack = new ItemDefinition[PACK_SIZE];
            for (int i = 0; i < sourcePack.size(); i++) pack[i] = parseItem(sourcePack.get(i), false);
            Object skinValue = kit.get("skin");
            String texture = getString(skinValue, "texture", "");
            String signature = getString(skinValue, "signature", "");
            if (texture.length() > 16_384 || signature.length() > 16_384) throw new IllegalArgumentException("skin property is too long in kit '" + name + "'");
            int weight = kit.getInt("weight", 1);
            if (weight < 0 || weight > 100_000) throw new IllegalArgumentException("kit '" + name + "' weight must be 0..100000");
            definitions.put(name.toLowerCase(Locale.ROOT), new KitDefinition(name, armorItems, hotbar, texture, signature, weight,
                    pack));
        }
        String defaultName = yaml.getString("default-kit", definitions.keySet().iterator().next()).toLowerCase(Locale.ROOT);
        String teamAName = yaml.getString("pvp.team-a", defaultName).toLowerCase(Locale.ROOT);
        String teamBName = yaml.getString("pvp.team-b", defaultName).toLowerCase(Locale.ROOT);
        if (!definitions.containsKey(defaultName)) throw new IllegalArgumentException("default-kit references unknown kit '" + defaultName + "'");
        if (!definitions.containsKey(teamAName)) throw new IllegalArgumentException("pvp.team-a references unknown kit '" + teamAName + "'");
        if (!definitions.containsKey(teamBName)) throw new IllegalArgumentException("pvp.team-b references unknown kit '" + teamBName + "'");
        return new Definitions(definitions, defaultName, teamAName, teamBName);
    }

    public void load(YamlConfiguration yaml) {
        Definitions definitions = parseDefinitions(yaml);
        Map<String, Kit> parsed = new LinkedHashMap<>();
        for (KitDefinition definition : definitions.kits.values()) parsed.put(definition.name.toLowerCase(Locale.ROOT), bake(definition));
        Kit[] ids = new Kit[parsed.size()];
        int id = 0;
        for (Kit kit : parsed.values()) { kit.id = (short) id; ids[id++] = kit; }
        byName = Map.copyOf(parsed);
        byId = ids;
        weightedKits = ids;
        weightPrefix = new int[ids.length];
        totalWeight = 0;
        for (int i = 0; i < ids.length; i++) {
            totalWeight += ids[i].weight;
            weightPrefix[i] = totalWeight;
        }
        defaultKitId = parsed.get(definitions.defaultKit).id;
        teamAKitId = parsed.get(definitions.teamA).id;
        teamBKitId = parsed.get(definitions.teamB).id;
    }

    public Kit require(String name) {
        Kit kit = name == null ? null : byName.get(name.toLowerCase(Locale.ROOT));
        if (kit == null) throw new IllegalArgumentException("unknown kit '" + name + "'");
        return kit;
    }
    public Kit byId(short id) {
        int index = Short.toUnsignedInt(id);
        if (index >= byId.length) throw new IllegalArgumentException("invalid loadout id " + id);
        return byId[index];
    }
    public Kit defaultKit() { return byId(defaultKitId); }
    public short defaultKitId() { return defaultKitId; }
    public short teamAKitId() { return teamAKitId; }
    public short teamBKitId() { return teamBKitId; }
    public short teamKitId(int team) { return team == 0 ? teamAKitId : teamBKitId; }
    public int size() { return byId.length; }
    public Kit weightedKit(int randomValue) {
        if (weightedKits.length == 0 || totalWeight <= 0) throw new IllegalStateException("no weighted kits loaded");
        int selection = Math.floorMod(randomValue, totalWeight) + 1;
        return weightedKits[lowerBound(weightPrefix, selection)];
    }

    private static int lowerBound(int[] prefix, int value) {
        int low = 0, high = prefix.length;
        while (low < high) {
            int middle = (low + high) >>> 1;
            if (prefix[middle] < value) low = middle + 1;
            else high = middle;
        }
        return low;
    }

    private static Kit bake(KitDefinition definition) {
        ItemStack[] armor = new ItemStack[5];
        for (int i = 0; i < armor.length; i++) armor[i] = bakeItem(definition.armor[i], true);
        ItemStack[] hotbar = new ItemStack[HOTBAR_SIZE];
        for (int i = 0; i < hotbar.length; i++) hotbar[i] = bakeItem(definition.hotbar[i], false);
        float armorPoints = 0.0f, toughness = 0.0f, protection = 0.0f, knockbackResistance = 0.0f;
        int fireEpf = 0, blastEpf = 0, projectileEpf = 0, featherEpf = 0, fireProtection = 0, respiration = 0;
        float explosionResistance = 0.0f;
        boolean freezeImmune = false;
        float[] pieceArmor = new float[4], pieceTough = new float[4], pieceProt = new float[4], pieceKb = new float[4];
        float[] pieceFire = new float[4], pieceBlast = new float[4], pieceProj = new float[4], pieceFeather = new float[4], pieceExpl = new float[4];
        byte[] pieceFireProt = new byte[4], pieceResp = new byte[4], pieceUnb = new byte[4];
        boolean[] pieceFreeze = new boolean[4];
        short[] pieceMaxDur = new short[4];
        EquipmentSlot[] armorSlots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        for (int i = 0; i < 4; i++) {
            ItemAttributeModifiers attributes = armor[i].getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
            float pArmor = (float) attributes.compute(Attributes.ARMOR, 0.0, armorSlots[i]);
            float pTough = (float) attributes.compute(Attributes.ARMOR_TOUGHNESS, 0.0, armorSlots[i]);
            float pKb = (float) attributes.compute(Attributes.KNOCKBACK_RESISTANCE, 0.0, armorSlots[i]);
            int pProt = enchantLevel(armor[i], "protection");
            int pFireProt = enchantLevel(armor[i], "fire_protection");
            int pBlastProt = enchantLevel(armor[i], "blast_protection");
            int pProjProt = enchantLevel(armor[i], "projectile_protection");
            int pFeather = enchantLevel(armor[i], "feather_falling");
            int pResp = enchantLevel(armor[i], "respiration");
            boolean pFreeze = armor[i].is(net.minecraft.tags.ItemTags.FREEZE_IMMUNE_WEARABLES);
            pieceArmor[i] = pArmor;
            pieceTough[i] = pTough;
            pieceKb[i] = pKb;
            pieceProt[i] = pProt;
            pieceFire[i] = 2 * pFireProt;
            pieceBlast[i] = 2 * pBlastProt;
            pieceProj[i] = 2 * pProjProt;
            pieceFeather[i] = 3 * pFeather;
            pieceExpl[i] = 0.15f * pBlastProt;
            pieceFireProt[i] = (byte) Math.min(Byte.MAX_VALUE, pFireProt);
            pieceResp[i] = (byte) Math.min(Byte.MAX_VALUE, pResp);
            pieceFreeze[i] = pFreeze;
            pieceUnb[i] = (byte) Math.min(255, enchantLevel(armor[i], "unbreaking"));
            pieceMaxDur[i] = (short) Math.min(Short.MAX_VALUE, armor[i].getMaxDamage());

            armorPoints += pArmor;
            toughness += pTough;
            knockbackResistance += pKb;
            protection += pProt;
            fireEpf += 2 * pFireProt;
            blastEpf += 2 * pBlastProt;
            projectileEpf += 2 * pProjProt;
            featherEpf += 3 * pFeather;
            explosionResistance += 0.15f * pBlastProt;
            fireProtection = Math.max(fireProtection, pFireProt);
            respiration = Math.max(respiration, pResp);
            freezeImmune |= pFreeze;
        }

        float[] damage = new float[HOTBAR_SIZE];
        float[] critBonus = new float[HOTBAR_SIZE];
        short[] cooldown = new short[HOTBAR_SIZE];
        byte[] fireAspect = new byte[HOTBAR_SIZE];
        byte[] knockback = new byte[HOTBAR_SIZE];
        byte[] sweepingEdge = new byte[HOTBAR_SIZE];
        byte[] density = new byte[HOTBAR_SIZE];
        byte[] windBurst = new byte[HOTBAR_SIZE];
        for (int i = 0; i < HOTBAR_SIZE; i++) {
            ItemAttributeModifiers attributes = hotbar[i].getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
            double attackDamage = attributes.compute(Attributes.ATTACK_DAMAGE, 1.0, EquipmentSlot.MAINHAND);
            double attackSpeed = attributes.compute(Attributes.ATTACK_SPEED, 4.0, EquipmentSlot.MAINHAND);
            int sharpness = enchantLevel(hotbar[i], "sharpness");
            damage[i] = WeaponStats.damage(attackDamage, sharpness);
            critBonus[i] = (float) attackDamage * 0.5f;
            cooldown[i] = (short) WeaponStats.cooldownTicks(attackSpeed);
            fireAspect[i] = (byte) Math.min(255, enchantLevel(hotbar[i], "fire_aspect"));
            knockback[i] = (byte) Math.min(255, enchantLevel(hotbar[i], "knockback"));
            sweepingEdge[i] = (byte) Math.min(255, enchantLevel(hotbar[i], "sweeping_edge"));
            density[i] = (byte) Math.min(255, enchantLevel(hotbar[i], "density"));
            windBurst[i] = (byte) Math.min(255, enchantLevel(hotbar[i], "wind_burst"));
        }
        Kit kit = new Kit(definition.name, armor, hotbar, definition.skinTexture, definition.skinSignature,
                definition.weight, armorPoints, toughness, Math.min(20.0f, protection),
                Math.min(1.0f, knockbackResistance), damage, cooldown, fireAspect, knockback);
        kit.critBonus = critBonus;
        kit.sweepingEdgeLevel = sweepingEdge;
        kit.densityLevel = density;
        kit.windBurstLevel = windBurst;
        kit.fireEpf = fireEpf;
        kit.blastEpf = blastEpf;
        kit.projectileEpf = projectileEpf;
        kit.featherFallingEpf = featherEpf;
        kit.explosionKnockbackResistance = Math.min(1.0f, explosionResistance);
        kit.fireProtectionLevel = (byte) Math.min(Byte.MAX_VALUE, fireProtection);
        kit.respirationLevel = (byte) Math.min(Byte.MAX_VALUE, respiration);
        kit.freezeImmune = freezeImmune;
        kit.pieceArmor = pieceArmor;
        kit.pieceToughness = pieceTough;
        kit.pieceKbRes = pieceKb;
        kit.pieceProtection = pieceProt;
        kit.pieceFireEpf = pieceFire;
        kit.pieceBlastEpf = pieceBlast;
        kit.pieceProjectileEpf = pieceProj;
        kit.pieceFeatherEpf = pieceFeather;
        kit.pieceExplosionRes = pieceExpl;
        kit.pieceFireProt = pieceFireProt;
        kit.pieceResp = pieceResp;
        kit.pieceFreeze = pieceFreeze;
        kit.pieceUnbreaking = pieceUnb;
        kit.pieceMaxDurability = pieceMaxDur;
        kit.shield = armor[4].is(net.minecraft.world.item.Items.SHIELD);
        for (int h = 0; h < HOTBAR_SIZE; h++) {
            if (hotbar[h].is(net.minecraft.world.item.Items.SHIELD)) {
                kit.hotbarShield = true;
                break;
            }
        }
        ItemStack[] pack = new ItemStack[PACK_SIZE];
        for (int i = 0; i < pack.length; i++) pack[i] = bakeItem(definition.pack[i], false);
        kit.pack = pack;
        kit.supplies = Supplies.of(new ItemStack[] {armor[4]}, hotbar, pack);
        kit.initMaxDigTools();
        return kit;
    }

    private static ItemStack maxedTool(Material material, boolean sharp) {
        org.bukkit.inventory.ItemStack item = new org.bukkit.inventory.ItemStack(material, 1);
        ItemMeta meta = item.getItemMeta();
        Enchantment eff = Registry.ENCHANTMENT.get(namespacedKey("efficiency"));
        Enchantment unb = Registry.ENCHANTMENT.get(namespacedKey("unbreaking"));
        if (eff != null) meta.addEnchant(eff, 5, true);
        if (unb != null) meta.addEnchant(unb, 3, true);
        if (sharp) {
            Enchantment sh = Registry.ENCHANTMENT.get(namespacedKey("sharpness"));
            if (sh != null) meta.addEnchant(sh, 5, true);
        }
        item.setItemMeta(meta);
        return CraftItemStack.asNMSCopy(item);
    }

    private static int enchantLevel(ItemDefinition item, String enchantment) {
        if (item == null) return 0;
        int level = item.enchants.getOrDefault(enchantment, 0);
        return level != 0 ? level : item.enchants.getOrDefault("minecraft:" + enchantment, 0);
    }

    private static int enchantLevel(ItemStack item, String key) {
        Enchantment bukkit = Registry.ENCHANTMENT.get(namespacedKey(key));
        if (bukkit == null || item.isEmpty()) return 0;
        return item.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY)
                .getLevel(CraftEnchantment.bukkitToMinecraftHolder(bukkit));
    }

    private static float protectionEpf(ItemDefinition item) {
        return item == null ? 0.0f : item.enchants.getOrDefault("protection", 0);
    }

    private static ItemStack bakeItem(ItemDefinition definition, boolean armorAllowed) {
        if (definition == null) return ItemStack.EMPTY;
        if (definition.serializedItem != null) {
            org.bukkit.inventory.ItemStack bukkit = KitYamlStore.deserializeItem(definition.serializedItem);
            if (bukkit == null || bukkit.getType().isAir() || !bukkit.getType().isItem())
                throw new IllegalArgumentException("serialized kit item is empty or invalid");
            return CraftItemStack.asNMSCopy(bukkit);
        }
        Material material = Material.matchMaterial(definition.material);
        if (material == null || material.isAir() || !material.isItem()) throw new IllegalArgumentException("unknown or non-item material '" + definition.material + "'");
        if (!armorAllowed && !definition.trimPattern.isEmpty()) throw new IllegalArgumentException("armor trim is only allowed on armor items");
        if (definition.amount > material.getMaxStackSize()) throw new IllegalArgumentException("amount exceeds stack size for " + material);
        org.bukkit.inventory.ItemStack bukkit = new org.bukkit.inventory.ItemStack(material, definition.amount);
        ItemMeta meta = bukkit.getItemMeta();
        for (Map.Entry<String, Integer> enchant : definition.enchants.entrySet()) {
            Enchantment type = Registry.ENCHANTMENT.get(namespacedKey(enchant.getKey()));
            if (type == null) throw new IllegalArgumentException("unknown enchantment '" + enchant.getKey() + "'");
            meta.addEnchant(type, enchant.getValue(), true);
        }
        if (definition.glint) meta.setEnchantmentGlintOverride(true);
        if (!definition.trimPattern.isEmpty()) {
            if (!(meta instanceof ArmorMeta armorMeta)) throw new IllegalArgumentException("trim can only be applied to armor");
            TrimMaterial trimMaterial = Registry.TRIM_MATERIAL.get(namespacedKey(definition.trimMaterial));
            TrimPattern trimPattern = Registry.TRIM_PATTERN.get(namespacedKey(definition.trimPattern));
            if (trimMaterial == null || trimPattern == null) throw new IllegalArgumentException("unknown armor trim material or pattern");
            armorMeta.setTrim(new ArmorTrim(trimMaterial, trimPattern));
        }
        if (!definition.potion.isEmpty()) {
            if (!(meta instanceof org.bukkit.inventory.meta.PotionMeta potionMeta))
                throw new IllegalArgumentException("only potions can have a potion type");
            org.bukkit.potion.PotionType type = Registry.POTION.get(namespacedKey(definition.potion));
            if (type == null) throw new IllegalArgumentException("unknown potion '" + definition.potion + "'");
            potionMeta.setBasePotionType(type);
        }
        bukkit.setItemMeta(meta);
        return CraftItemStack.asNMSCopy(bukkit);
    }

    private static ItemDefinition parseItem(Object value, boolean allowTrim) {
        if (value == null) return null;
        if (value instanceof org.bukkit.inventory.ItemStack item) return parseSerializedItem(item.serialize());
        String material;
        ConfigurationSection spec = null;
        Map<?, ?> map = null;
        if (value instanceof String name) material = name;
        else if (value instanceof ConfigurationSection config) {
            if (config.getKeys(false).isEmpty()) return null;
            if (config.contains("==") || config.contains("type") || config.contains("id")) return parseSerializedItem(config.getValues(false));
            spec = config; material = config.getString("material", "");
        }
        else if (value instanceof Map<?, ?> values) {
            if (values.isEmpty()) return null;
            map = values;
            if (values.containsKey("==") || values.containsKey("type") || values.containsKey("id")) return parseSerializedItem(values);
            material = stringValue(values.get("material"), "");
        }
        else throw new IllegalArgumentException("kit item must be a material string or mapping");
        material = material.toLowerCase(Locale.ROOT);
        if (!material.matches("[a-z0-9._-]+(?::[a-z0-9/._-]+)?")) throw new IllegalArgumentException("invalid material key '" + material + "'");
        int amount = spec != null ? spec.getInt("amount", 1) : map != null ? integerValue(map.get("amount"), 1) : 1;
        if (amount < 1 || amount > 99) throw new IllegalArgumentException("kit item amount must be 1..99");
        Map<String, Integer> enchants = new LinkedHashMap<>();
        Object enchantValue = spec != null ? spec.get("enchants") : map == null ? null : map.get("enchants");
        if (enchantValue instanceof ConfigurationSection enchantments) {
            for (String key : enchantments.getKeys(false)) {
                int level = enchantments.getInt(key, 0);
                if (!key.matches("[a-z0-9._-]+(?::[a-z0-9/._-]+)?") || level < 1 || level > 255) {
                    throw new IllegalArgumentException("invalid enchantment '" + key + "' level " + level);
                }
                enchants.put(key.toLowerCase(Locale.ROOT), level);
            }
        } else if (enchantValue instanceof Map<?, ?> enchantments) {
            for (Map.Entry<?, ?> entry : enchantments.entrySet()) {
                String key = String.valueOf(entry.getKey());
                int level = integerValue(entry.getValue(), 0);
                if (!key.matches("[a-z0-9._-]+(?::[a-z0-9/._-]+)?") || level < 1 || level > 255) {
                    throw new IllegalArgumentException("invalid enchantment '" + key + "' level " + level);
                }
                enchants.put(key.toLowerCase(Locale.ROOT), level);
            }
        }
        Object trimValue = spec != null ? spec.get("trim") : map == null ? null : map.get("trim");
        String trimMaterial = getString(trimValue, "material", "").toLowerCase(Locale.ROOT);
        String trimPattern = getString(trimValue, "pattern", "").toLowerCase(Locale.ROOT);
        if (trimValue != null && (!allowTrim || trimMaterial.isBlank() || trimPattern.isBlank())) {
            throw new IllegalArgumentException("invalid trim on " + material);
        }
        boolean glint = spec != null ? spec.getBoolean("glint", false)
                : map != null && Boolean.parseBoolean(String.valueOf(map.get("glint")));
        String potion = spec != null ? spec.getString("potion", "") : map == null ? "" : stringValue(map.get("potion"), "");
        return new ItemDefinition(material, amount, Map.copyOf(enchants), glint, trimMaterial, trimPattern, null,
                potion.toLowerCase(Locale.ROOT));
    }

    private static ItemDefinition parseSerializedItem(Map<?, ?> serialized) {
        Map<String, Object> snapshot = KitYamlStore.copySerializedItem(serialized);
        String material = stringValue(snapshot.get("id"), stringValue(snapshot.get("type"), stringValue(snapshot.get("material"), ""))).toLowerCase(Locale.ROOT);
        if (material.isBlank() || !material.matches("[a-z0-9._-]+(?::[a-z0-9/._-]+)?"))
            throw new IllegalArgumentException("serialized kit item has invalid type '" + material + "'");
        int amount = integerValue(snapshot.get("amount"), 1);
        if (amount < 1 || amount > 99) throw new IllegalArgumentException("serialized kit item amount must be 1..99");
        return new ItemDefinition(material, amount, Map.of(), false, "", "", snapshot, "");
    }

    private static String getString(Object parent, String key, String fallback) {
        if (parent instanceof ConfigurationSection section) return section.getString(key, fallback);
        if (parent instanceof Map<?, ?> map) return stringValue(map.get(key), fallback);
        return fallback;
    }

    private static String stringValue(Object value, String fallback) { return value == null ? fallback : String.valueOf(value); }
    private static int integerValue(Object value, int fallback) {
        if (value instanceof Number number) return number.intValue();
        if (value == null) return fallback;
        try { return Integer.parseInt(String.valueOf(value)); }
        catch (NumberFormatException ignored) { return fallback; }
    }

    private static NamespacedKey namespacedKey(String key) {
        NamespacedKey parsed = NamespacedKey.fromString(key.contains(":") ? key : "minecraft:" + key.toLowerCase(Locale.ROOT));
        if (parsed == null) throw new IllegalArgumentException("invalid namespaced key '" + key + "'");
        return parsed;
    }

    public static final class Definitions {
        private final Map<String, KitDefinition> kits;
        private final KitDefinition[] weightedKits;
        private final int[] weightPrefix;
        private final int totalWeight;
        private final String defaultKit, teamA, teamB;
        private Definitions(Map<String, KitDefinition> kits, String defaultKit, String teamA, String teamB) {
            this.kits = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(kits));
            this.defaultKit = defaultKit; this.teamA = teamA; this.teamB = teamB;
            weightedKits = kits.values().toArray(KitDefinition[]::new);
            weightPrefix = new int[weightedKits.length];
            int sum = 0;
            for (int i = 0; i < weightedKits.length; i++) {
                sum += weightedKits[i].weight;
                weightPrefix[i] = sum;
            }
            if (sum == 0) throw new IllegalArgumentException("at least one kit must have a positive random weight");
            totalWeight = sum;
        }
        public KitDefinition require(String name) {
            KitDefinition kit = kits.get(name.toLowerCase(Locale.ROOT));
            if (kit == null) throw new IllegalArgumentException("unknown kit '" + name + "'");
            return kit;
        }
        public String defaultKitName() { return defaultKit; }
        public String teamAKitName() { return teamA; }
        public String teamBKitName() { return teamB; }
        public int size() { return kits.size(); }
        public String weightedKitName(int randomValue) {
            int selected = Math.floorMod(randomValue, totalWeight);
            int index = lowerBound(weightPrefix, selected + 1);
            return weightedKits[index].name;
        }
        private static int lowerBound(int[] prefix, int value) {
            int low = 0, high = prefix.length;
            while (low < high) {
                int middle = (low + high) >>> 1;
                if (prefix[middle] < value) low = middle + 1;
                else high = middle;
            }
            return low;
        }
    }

    public static final class KitDefinition {
        private final String name;
        private final ItemDefinition[] armor, hotbar;
        private final String skinTexture, skinSignature;
        private final int weight;
        private final ItemDefinition[] pack;
        private KitDefinition(String name, ItemDefinition[] armor, ItemDefinition[] hotbar, String texture, String signature, int weight,
                              ItemDefinition[] pack) {
            this.name = name; this.armor = armor; this.hotbar = hotbar; skinTexture = texture; skinSignature = signature; this.weight = weight;
            this.pack = pack;
        }

        public int packSize() { return (int) java.util.Arrays.stream(pack).filter(java.util.Objects::nonNull).count(); }
        public ItemDefinition packItem(int slot) { return pack[slot]; }
        public String name() { return name; }
        public ItemDefinition armorItem(int slot) { return armor[slot]; }
        public ItemDefinition hotbarItem(int slot) { return hotbar[slot]; }
        public int hotbarSize() { return hotbar.length; }
        public String skinTexture() { return skinTexture; }
        public String skinSignature() { return skinSignature; }
    }

    public record ItemDefinition(String material, int amount, Map<String, Integer> enchants, boolean glint,
                                 String trimMaterial, String trimPattern, Map<String, Object> serializedItem,                                 String potion) { }

    public static final class Kit {
        private short id;
        private float fireEpf, blastEpf, projectileEpf, featherFallingEpf, explosionKnockbackResistance;
        private byte fireProtectionLevel, respirationLevel;
        private boolean freezeImmune, shield, hotbarShield;
        private Supplies supplies = new Supplies();
        private ItemStack[] pack;
        private ItemStack[] digTools = new ItemStack[0];
        private float[] pieceArmor = new float[4], pieceToughness = new float[4], pieceKbRes = new float[4], pieceProtection = new float[4];
        private float[] pieceFireEpf = new float[4], pieceBlastEpf = new float[4], pieceProjectileEpf = new float[4], pieceFeatherEpf = new float[4], pieceExplosionRes = new float[4];
        private byte[] pieceFireProt = new byte[4], pieceResp = new byte[4], pieceUnbreaking = new byte[4];
        private boolean[] pieceFreeze = new boolean[4];
        private short[] pieceMaxDurability = new short[4];
        private final String name;
        private final ItemStack[] armor, hotbar;
        private final String skinTexture, skinSignature;
        private final int weight;
        private final float armorPoints, armorToughness, protectionEpf, knockbackResistance;
        private final float[] attackDamage;
        private float[] critBonus;
        private byte[] sweepingEdgeLevel = new byte[HOTBAR_SIZE];
        private byte[] densityLevel = new byte[HOTBAR_SIZE];
        private byte[] windBurstLevel = new byte[HOTBAR_SIZE];
        private final short[] attackCooldownTicks;
        private final byte[] fireAspectLevel, knockbackLevel;
        private final byte[] hotbarItemKinds;
        private final byte offhandKind;
        public Kit(String name, ItemStack[] armor, ItemStack[] hotbar, String texture, String signature) {            this(name, armor, hotbar, texture, signature, 1, 0.0f, 0.0f, 0.0f,
                    0.0f, new float[HOTBAR_SIZE], new short[HOTBAR_SIZE], new byte[HOTBAR_SIZE], new byte[HOTBAR_SIZE]);
        }
        Kit(String name, ItemStack[] armor, ItemStack[] hotbar, String texture, String signature,
            int weight, float armorPoints, float armorToughness, float protectionEpf, float knockbackResistance, float[] attackDamage, short[] attackCooldownTicks, byte[] fireAspectLevel, byte[] knockbackLevel) {            this.name = name; this.armor = armor; this.hotbar = hotbar; skinTexture = texture; skinSignature = signature;
            this.weight = weight; this.armorPoints = armorPoints; this.armorToughness = armorToughness;
            this.protectionEpf = protectionEpf; this.knockbackResistance = knockbackResistance; this.attackDamage = attackDamage;
            this.attackCooldownTicks = attackCooldownTicks; this.fireAspectLevel = fireAspectLevel; this.knockbackLevel = knockbackLevel;
            hotbarItemKinds = new byte[hotbar.length];
            for (int slot = 0; slot < hotbar.length; slot++) hotbarItemKinds[slot] = ItemKinds.classify(hotbar[slot]);
            offhandKind = ItemKinds.classify(armor[4]);
        }
        public short id() { return id; }
        public String name() { return name; }
        public String skinTexture() { return skinTexture; }
        public String skinSignature() { return skinSignature; }
        public int hotbarSize() { return hotbar.length; }
        public ItemStack hotbarItem(int slot) { return hotbar[slot]; }
        public int packSize() { return pack == null ? 0 : pack.length; }

        public ItemStack packItem(int slot) { return pack[slot]; }
        public byte hotbarItemKind(int slot) { return hotbarItemKinds[slot]; }
        public byte offhandKind() { return offhandKind; }
        public ItemStack armorItem(int slot) { return armor[slot]; }
        public int weight() { return weight; }
        public float armorPoints() { return armorPoints; }
        public float armorToughness() { return armorToughness; }
        public float protectionEpf() { return protectionEpf; }
        public float knockbackResistance() { return knockbackResistance; }
        public float fireEpf() { return fireEpf; }
        public float blastEpf() { return blastEpf; }
        public float projectileEpf() { return projectileEpf; }
        public float featherFallingEpf() { return featherFallingEpf; }
        public float explosionKnockbackResistance() { return explosionKnockbackResistance; }
        public byte fireProtectionLevel() { return fireProtectionLevel; }
        public byte respirationLevel() { return respirationLevel; }
        public boolean freezeImmune() { return freezeImmune; }
        public boolean shield() { return shield; }
        public boolean hotbarShield() { return hotbarShield; }
        public Supplies supplies() { return supplies; }        public float attackDamage(int hotbarSlot) { return attackDamage[hotbarSlot]; }
        public float critBonus(int hotbarSlot) { return critBonus[hotbarSlot]; }
        public int attackCooldownTicks(int hotbarSlot) { return attackCooldownTicks[hotbarSlot]; }
        public int fireAspectLevel(int hotbarSlot) { return fireAspectLevel[hotbarSlot] & 0xff; }
        public int knockbackLevel(int hotbarSlot) { return knockbackLevel[hotbarSlot] & 0xff; }
        public int sweepingEdgeLevel(int hotbarSlot) { return sweepingEdgeLevel[hotbarSlot] & 0xff; }
        public int densityLevel(int hotbarSlot) { return densityLevel[hotbarSlot] & 0xff; }
        public int windBurstLevel(int hotbarSlot) { return windBurstLevel[hotbarSlot] & 0xff; }
        public ItemStack[] digTools() { return digTools; }
        public int pieceMaxDurability(int piece) { return pieceMaxDurability[piece] & 0xffff; }
        public int pieceUnbreaking(int piece) { return pieceUnbreaking[piece] & 0xff; }

        public void applyArmorFromMask(dev.smp.crowdsim.state.CrowdState state, int slot, byte brokenMask) {
            float pts = 0.0f, tough = 0.0f, prot = 0.0f, kb = 0.0f;
            float fEpf = 0.0f, bEpf = 0.0f, pEpf = 0.0f, ffEpf = 0.0f, expl = 0.0f;
            int fp = 0, resp = 0;
            boolean freeze = false;
            for (int i = 0; i < 4; i++) {
                if ((brokenMask & (1 << i)) != 0) continue;
                pts += pieceArmor[i];
                tough += pieceToughness[i];
                kb += pieceKbRes[i];
                prot += pieceProtection[i];
                fEpf += pieceFireEpf[i];
                bEpf += pieceBlastEpf[i];
                pEpf += pieceProjectileEpf[i];
                ffEpf += pieceFeatherEpf[i];
                expl += pieceExplosionRes[i];
                fp = Math.max(fp, pieceFireProt[i] & 0xff);
                resp = Math.max(resp, pieceResp[i] & 0xff);
                freeze |= pieceFreeze[i];
            }
            state.armorPoints[slot] = pts;
            state.armorToughness[slot] = tough;
            state.protectionEpf[slot] = Math.min(20.0f, prot);
            state.armorKnockbackResistance[slot] = Math.min(1.0f, kb);
            state.fireEpf[slot] = fEpf;
            state.blastEpf[slot] = bEpf;
            state.projectileEpf[slot] = pEpf;
            state.featherFallingEpf[slot] = ffEpf;
            state.explosionKnockbackResistance[slot] = Math.min(1.0f, expl);
            state.fireProtectionLevel[slot] = (byte) Math.min(Byte.MAX_VALUE, fp);
            state.respirationLevel[slot] = (byte) Math.min(Byte.MAX_VALUE, resp);
            state.freezeImmune[slot] = (byte) (freeze ? 1 : 0);
        }

        void initMaxDigTools() {
            this.digTools = new ItemStack[] {
                    maxedTool(Material.NETHERITE_PICKAXE, false),
                    maxedTool(Material.NETHERITE_SHOVEL, false),
                    maxedTool(Material.NETHERITE_AXE, true)
            };
        }
    }
}
