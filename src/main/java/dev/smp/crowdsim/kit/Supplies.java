package dev.smp.crowdsim.kit;

import dev.smp.crowdsim.state.CrowdState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;

public final class Supplies {
    private int creeperEggs, tnt, pots, pearls, webs, rails, tntCarts, arrows, blocks, food, totems, rockets, endCrystals, obsidian, windCharges, anchorsHeld, glowstone;
    private int quickCharge;
    private boolean bow, flameBow, flint, endless, elytra;
    private int buffs, buffMask;

    public int buffs() { return held(buffs); }    public int buffMask() { return buffMask; }
    public int quickCharge() { return quickCharge; }
    public boolean glider() { return elytra; }    public boolean flameBow() { return flameBow; }    private String shooter, block;

    public String shooter() { return shooter; }
    public String block() { return block; }
    public static Supplies of(ItemStack[]... groups) {        Supplies supplies = new Supplies();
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
                if (key.equals("bow") || key.equals("crossbow")) {
                    var enchants = stack.getOrDefault(DataComponents.ENCHANTMENTS,
                            net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY);
                    for (var entry : enchants.entrySet()) {
                        var holder = entry.getKey();
                        if (holder.is(net.minecraft.world.item.enchantment.Enchantments.INFINITY)) supplies.endlessBow();
                        if (holder.is(net.minecraft.world.item.enchantment.Enchantments.FLAME)) supplies.flameBow = true;
                        if (holder.is(net.minecraft.world.item.enchantment.Enchantments.QUICK_CHARGE)) {
                            supplies.quickCharge = Math.max(supplies.quickCharge, entry.getIntValue());
                        }
                    }
                }
            }
        }
        return supplies;
    }

    public void addBuff(int kind, int amount) {        if (kind == 0) return;
        buffMask |= kind;
        buffs += amount;
    }

    public void endlessBow() { endless = true; }
    public void add(String key, int amount, boolean healing) {        switch (key) {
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

    public int pots() { return held(pots); }    public int pearls() { return held(pearls); }    public int webs() { return held(webs); }    public int blocks() { return held(blocks); }    public int food() { return held(food); }    public int totems() { return held(totems); }
    public int windCharges() { return held(windCharges); }
    public int rockets() { return elytra ? held(rockets) : 0; }
    public int anchors() { return held(Math.min(anchorsHeld, glowstone)); }
    public int crystals() { return held(Math.min(endCrystals, obsidian)); }
    public int arrows() { return !bow || arrows == 0 ? 0 : endless ? Byte.MAX_VALUE : held(arrows); }
    public int creepers() { return held(Math.min(creeperEggs, tnt)); }
    public int carts() { return flint || arrows() > 0 ? held(Math.min(rails, tntCarts)) : 0; }}
