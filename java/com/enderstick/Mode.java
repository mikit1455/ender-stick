package com.enderstick;

import net.minecraft.item.ItemStack;

public enum Mode {
    PEARL("Ender Pearl"),
    DASH("Dash"),
    REFLECT("Reflect"),
    WIND("Wind Charge"),
    POTION("Potion"),
    POTION2("Potion II");

    public final String title;

    Mode(String title) {
        this.title = title;
    }

    public int bit() {
        return 1 << ordinal();
    }

    public static int unlocked(ItemStack stack) {
        return stack.getOrDefault(EnderStick.MODES, 0);
    }

    /** Выбранный режим или null, если режимов нет. */
    public static Mode selected(ItemStack stack) {
        int mask = unlocked(stack);
        if (mask == 0) return null;
        int index = stack.getOrDefault(EnderStick.SELECTED, 0);
        for (int i = 0; i < values().length; i++) {
            Mode mode = values()[Math.floorMod(index + i, values().length)];
            if ((mask & mode.bit()) != 0) return mode;
        }
        return null;
    }

    public static Mode next(ItemStack stack) {
        Mode current = selected(stack);
        if (current == null) return null;
        stack.set(EnderStick.SELECTED, (current.ordinal() + 1) % values().length);
        return selected(stack);
    }
}
