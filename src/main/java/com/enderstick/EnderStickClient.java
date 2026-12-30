package com.enderstick;

import java.util.ArrayList;
import java.util.List;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

public class EnderStickClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(EnderStick.THROWN, ThrownTridentRenderer::new);
        ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> {
            if (!EnderStick.isEnder(stack)) return;
            List<Text> added = new ArrayList<>();
            if (stack.getItem() instanceof Ability ability) {
                for (String line : ability.tooltip(stack)) {
                    added.add(Text.literal(line).formatted(line.startsWith("> ")
                            ? Formatting.LIGHT_PURPLE : Formatting.GRAY));
                }
                lines.addAll(Math.min(1, lines.size()), added);
                return;
            }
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
                    if (mode == Mode.POTION || mode == Mode.POTION2) {
                        List<PotionContentsComponent> potions = stack.getOrDefault(EnderStick.POTIONS, List.of());
                        int from = mode == Mode.POTION ? 0 : 5;
                        for (int i = from; i < Math.min(potions.size(), from + 5); i++) {
                            for (StatusEffectInstance effect : potions.get(i).getEffects()) {
                                added.add(Text.literal("    ").append(effect.getEffectType().value().getName())
                                        .append(" " + (effect.getAmplifier() + 1)).formatted(Formatting.BLUE));
                            }
                        }
                    }
                }
            }
            lines.addAll(Math.min(1, lines.size()), added);
        });
    }
}
