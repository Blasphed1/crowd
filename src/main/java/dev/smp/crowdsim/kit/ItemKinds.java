package dev.smp.crowdsim.kit;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Items;

public final class ItemKinds {
    public static final byte OTHER = 0;
    public static final byte AXE = 1;
    public static final byte FOOD = 2;
    public static final byte POTION = 3;
    public static final byte TOTEM = 4;
    public static final byte BOW = 5;
    public static final byte CROSSBOW = 6;
    public static final byte TRIDENT = 7;
    public static final byte PEARL = 8;
    public static final byte WIND_CHARGE = 9;
    public static final byte MACE = 10;
    public static final byte CRYSTAL = 11;
    public static final byte ANCHOR = 12;
    public static final byte COBWEB = 13;
    public static final byte BUCKET = 14;
    public static final byte BLOCK = 15;
    public static final byte EMPTY_BUCKET = 16;
    public static final byte SPEAR = 17;
    public static final byte SWORD = 18;
    public static final byte SHIELD = 19;
    public static final byte ROCKET = 20;
    public static final byte RAIL = 21;
    public static final byte TNT_MINECART = 22;
    public static final byte FLINT_AND_STEEL = 23;

    private ItemKinds() { }

    public static byte classify(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return OTHER;
        if (stack.is(Items.WOODEN_SWORD) || stack.is(Items.STONE_SWORD) || stack.is(Items.IRON_SWORD)
                || stack.is(Items.GOLDEN_SWORD) || stack.is(Items.DIAMOND_SWORD) || stack.is(Items.NETHERITE_SWORD)) return SWORD;
        if (stack.is(Items.WOODEN_AXE) || stack.is(Items.STONE_AXE) || stack.is(Items.IRON_AXE)
                || stack.is(Items.GOLDEN_AXE) || stack.is(Items.DIAMOND_AXE) || stack.is(Items.NETHERITE_AXE)) return AXE;
        if (stack.is(Items.GOLDEN_APPLE) || stack.is(Items.ENCHANTED_GOLDEN_APPLE) || stack.is(Items.BREAD)
                || stack.is(Items.COOKED_BEEF) || stack.is(Items.COOKED_PORKCHOP)) return FOOD;
        if (stack.is(Items.POTION) || stack.is(Items.SPLASH_POTION) || stack.is(Items.LINGERING_POTION)) return POTION;
        if (stack.is(Items.TOTEM_OF_UNDYING)) return TOTEM;
        if (stack.is(Items.BOW)) return BOW;
        if (stack.is(Items.CROSSBOW)) return CROSSBOW;
        if (stack.is(Items.TRIDENT)) return TRIDENT;
        if (stack.is(Items.ENDER_PEARL)) return PEARL;
        if (stack.is(Items.WIND_CHARGE)) return WIND_CHARGE;
        if (stack.is(Items.MACE)) return MACE;
        if (stack.is(Items.END_CRYSTAL)) return CRYSTAL;
        if (stack.is(Items.RESPAWN_ANCHOR)) return ANCHOR;
        if (stack.is(Items.COBWEB)) return COBWEB;
        if (net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath()
                .endsWith("_spear")) return SPEAR;
        if (stack.is(Items.WATER_BUCKET)) return BUCKET;
        if (stack.is(Items.BUCKET)) return EMPTY_BUCKET;
        if (stack.is(Items.SHIELD)) return SHIELD;
        if (stack.is(Items.FIREWORK_ROCKET)) return ROCKET;
        if (stack.is(Items.RAIL) || stack.is(Items.POWERED_RAIL) || stack.is(Items.DETECTOR_RAIL)
                || stack.is(Items.ACTIVATOR_RAIL)) return RAIL;
        if (stack.is(Items.TNT_MINECART)) return TNT_MINECART;
        if (stack.is(Items.FLINT_AND_STEEL)) return FLINT_AND_STEEL;
        if (stack.getItem() instanceof BlockItem) return BLOCK;
        return OTHER;
    }
}
