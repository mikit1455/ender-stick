package com.enderstick;

import java.util.ArrayList;
import java.util.List;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

public class EnderStickClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> {
            if (!stack.isOf(EnderStick.ITEM)) return;
            List<Text> added = new ArrayList<>();
            Mode selected = Mode.selected(stack);
            if (selected == null) {
                added.add(Text.literal("No modes").formatted(Formatting.GRAY));
            } else {
                added.add(Text.literal("Modes (Shift + Right Click):").formatted(Formatting.DARK_PURPLE));
                for (Mode mode : Mode.values()) {
                    if ((Mode.unlocked(stack) & mode.bit()) == 0) continue;
                    boolean active = mode == selected;
                    added.add(Text.literal((active ? "> " : "  ") + mode.title)
                            .formatted(active ? Formatting.LIGHT_PURPLE : Formatting.GRAY));
                }
            }
            lines.addAll(Math.min(1, lines.size()), added);
        });
    }
}
