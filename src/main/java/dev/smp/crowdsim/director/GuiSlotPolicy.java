package dev.smp.crowdsim.director;

import org.bukkit.event.inventory.ClickType;

public final class GuiSlotPolicy {
    public enum Edit { VANILLA, PLACE, REFUSE }
    private GuiSlotPolicy() { }

    public static Edit editorClick(int rawSlot, int topSize, boolean editable, ClickType click) {
        if (rawSlot < 0 || click == ClickType.DROP || click == ClickType.CONTROL_DROP
                || click == ClickType.DOUBLE_CLICK) return Edit.REFUSE;
        if (rawSlot < topSize) return editable ? Edit.VANILLA : Edit.REFUSE;

        return click == ClickType.SHIFT_LEFT || click == ClickType.SHIFT_RIGHT ? Edit.PLACE : Edit.VANILLA;
    }

    public static boolean editorDrag(Iterable<Integer> rawSlots, int topSize) {        for (int slot : rawSlots) if (slot < topSize && !KitEditorSlotMap.editable(slot)) return false;
        return true;
    }

    public static boolean editorDrag(int[] rawSlots, int topSize) {        return editorDrag(() -> java.util.Arrays.stream(rawSlots).iterator(), topSize);
    }
}
