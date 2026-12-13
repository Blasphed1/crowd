package dev.smp.crowdsim;

import org.bukkit.event.inventory.ClickType;

public final class GuiSlotPolicy {
    enum Edit { VANILLA, PLACE, REFUSE }

    private GuiSlotPolicy() { }

    static Edit editorClick(int rawSlot, int topSize, boolean editable, ClickType click) {

        if (rawSlot < 0 || click == ClickType.DROP || click == ClickType.CONTROL_DROP
                || click == ClickType.DOUBLE_CLICK) return Edit.REFUSE;
        if (rawSlot < topSize) return editable ? Edit.VANILLA : Edit.REFUSE;

        return click == ClickType.SHIFT_LEFT || click == ClickType.SHIFT_RIGHT ? Edit.PLACE : Edit.VANILLA;
    }

    static boolean editorDrag(Iterable<Integer> rawSlots, int topSize) {
        for (int slot : rawSlots) if (slot < topSize && !KitEditorSlotMap.editable(slot)) return false;
        return true;
    }

    static boolean editorDrag(int[] rawSlots, int topSize) {
        return editorDrag(() -> java.util.Arrays.stream(rawSlots).iterator(), topSize);
    }
}
