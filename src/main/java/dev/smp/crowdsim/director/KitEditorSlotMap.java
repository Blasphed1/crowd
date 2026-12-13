package dev.smp.crowdsim.director;

public final class KitEditorSlotMap {
    public static final int EQUIPMENT_COUNT = 5;
    public static final int PACK_START = 9, PACK_COUNT = 27;
    public static final int HOTBAR_START = 36, HOTBAR_COUNT = 9;
    private KitEditorSlotMap() { }
    public static int equipmentIndex(int slot) { return slot >= 0 && slot < EQUIPMENT_COUNT ? slot : -1; }
    public static int packIndex(int slot) {
        return slot >= PACK_START && slot < PACK_START + PACK_COUNT ? slot - PACK_START : -1;
    }
    public static int hotbarIndex(int slot) {
        return slot >= HOTBAR_START && slot < HOTBAR_START + HOTBAR_COUNT ? slot - HOTBAR_START : -1;
    }
    public static boolean editable(int slot) {
        return equipmentIndex(slot) >= 0 || packIndex(slot) >= 0 || hotbarIndex(slot) >= 0;
    }
}
