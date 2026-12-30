package com.enderstick;

import java.util.List;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.world.World;

/** Всё эндер оружие, кроме самой палки. */
public interface Ability {
    /** Под каким именем идёт перезарядка (для белой полоски). */
    String abilityId(ItemStack stack);

    /** Строки описания на английском. */
    List<String> tooltip(ItemStack stack);

    static int selected(ItemStack stack, int count) {
        return Math.floorMod(stack.getOrDefault(EnderStick.SELECTED, 0), count);
    }

    /** Shift + ПКМ: следующий режим и пауза 5 секунд. */
    static int cycle(World world, PlayerEntity player, ItemStack stack, String[] names) {
        int next = (selected(stack, names.length) + 1) % names.length;
        stack.set(EnderStick.SELECTED, next);
        Cooldowns.start(player, "LOCK", 100);
        if (!world.isClient()) player.sendMessage(Text.literal("Mode: " + names[next]), true);
        return next;
    }

    static boolean ready(World world, PlayerEntity player, String id) {
        long left = Cooldowns.left(player, id);
        if (left > 0 && !world.isClient()) player.sendMessage(Text.literal(((left + 19) / 20) + "s"), true);
        return left == 0;
    }

    static List<String> modes(ItemStack stack, String[] names, String use) {
        java.util.ArrayList<String> lines = new java.util.ArrayList<>();
        lines.add("Modes (Shift + Right Click):");
        for (int i = 0; i < names.length; i++) {
            lines.add((i == selected(stack, names.length) ? "> " : "  ") + names[i]);
        }
        lines.add(use);
        return lines;
    }
}
