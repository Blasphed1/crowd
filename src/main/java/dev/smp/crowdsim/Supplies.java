package dev.smp.crowdsim;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;

final class Supplies {
    private int creeperEggs, tnt, pots, pearls, webs, rails, tntCarts, arrows, blocks, food, totems, rockets, endCrystals, obsidian, windCharges, anchorsHeld, glowstone;
    private boolean bow, flint, endless, elytra;
    private int buffs, buffMask;

    int buffs() { return held(buffs); }
    int buffMask() { return buffMask; }

    boolean glider() { return elytra; }
    private String shooter, block;

    String shooter() { return shooter; }

    String block() { return block; }

    static Supplies of(ItemStack[]... groups) {
        Supplies supplies = new Supplies();
        for (ItemStack[] group : groups) {
            for (ItemStack stack : group) {
                if (stack == null || stack.isEmpty()) continue;
                String key = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
                boolean healing = false;
                PotionContents potion = stack.get(DataComponents.POTION_CONTENTS);
                if (potion != null) for (var effect : potion.getAllEffects())
                    healing |= effect.getEffect().equals(MobEffects.INSTANT_HEALTH);
                supplies.add(key, stack.getCount(), healing);
                if (key.equals("splash_potion") && potion != null) {
                    int kind = 0;
                    for (var effect : potion.getAllEffects()) {
                        if (effect.getEffect().equals(MobEffects.STRENGTH)) kind |= CrowdState.BUFF_STRENGTH;
                        if (effect.getEffect().equals(MobEffects.SPEED)) kind |= CrowdState.BUFF_SPEED;
                        if (effect.getEffect().equals(MobEffects.FIRE_RESISTANCE)) kind |= CrowdState.BUFF_FIRE;
                    }
                    supplies.addBuff(kind, stack.getCount());
                }
                if (ItemKinds.classify(stack) == ItemKinds.FOOD) supplies.food += stack.getCount();
                if (key.equals("bow") && stack.getOrDefault(DataComponents.ENCHANTMENTS,
                        net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY).keySet().stream()
                        .anyMatch(e -> e.is(net.minecraft.world.item.enchantment.Enchantments.INFINITY)))
                    supplies.endlessBow();
            }
        }
        return supplies;
    }

    void addBuff(int kind, int amount) {
        if (kind == 0) return;
        buffMask |= kind;
        buffs += amount;
    }

    void endlessBow() { endless = true; }

    void add(String key, int amount, boolean healing) {
        switch (key) {
            case "splash_potion" -> { if (healing) pots += amount; }
            case "ender_pearl" -> pearls += amount;
            case "cobweb" -> webs += amount;
            case "rail", "powered_rail", "detector_rail", "activator_rail" -> rails += amount;
            case "tnt_minecart" -> tntCarts += amount;
            case "creeper_spawn_egg" -> creeperEggs += amount;
            case "tnt" -> tnt += amount;
            case "arrow", "spectral_arrow", "tipped_arrow" -> arrows += amount;
            case "bow", "crossbow" -> {
                bow = true;
                if (shooter == null || key.equals("bow")) shooter = key;
            }
            case "flint_and_steel" -> flint = true;
            case "elytra" -> elytra = true;
            case "firework_rocket" -> rockets += amount;
            case "totem_of_undying" -> totems += amount;
            case "end_crystal" -> endCrystals += amount;
            case "respawn_anchor" -> anchorsHeld += amount;
            case "glowstone" -> glowstone += amount;
            case "wind_charge" -> windCharges += amount;

            case "cobblestone", "stone", "dirt", "cobbled_deepslate", "obsidian", "end_stone", "netherrack",
                    "oak_planks", "spruce_planks", "birch_planks", "jungle_planks", "acacia_planks",
                    "dark_oak_planks", "mangrove_planks", "cherry_planks", "crimson_planks",
                    "warped_planks", "white_wool", "black_wool" -> {
                blocks += amount;
                if (key.equals("obsidian")) obsidian += amount;

                if (block == null || block.equals("obsidian")) block = key;
            }
            default -> { }
        }
    }

    private static int held(int amount) { return Math.min(Byte.MAX_VALUE, amount); }

    int pots() { return held(pots); }
    int pearls() { return held(pearls); }
    int webs() { return held(webs); }
    int blocks() { return held(blocks); }
    int food() { return held(food); }
    int totems() { return held(totems); }

    int windCharges() { return held(windCharges); }

    int rockets() { return elytra ? held(rockets) : 0; }

    int anchors() { return held(Math.min(anchorsHeld, glowstone)); }

    int crystals() { return held(Math.min(endCrystals, obsidian)); }

    int arrows() { return !bow || arrows == 0 ? 0 : endless ? Byte.MAX_VALUE : held(arrows); }

    int creepers() { return held(Math.min(creeperEggs, tnt)); }

    int carts() { return flint || arrows() > 0 ? held(Math.min(rails, tntCarts)) : 0; }
}
