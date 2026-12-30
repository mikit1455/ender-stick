package com.enderstick.mixin;

import java.util.ArrayList;
import java.util.List;

import com.enderstick.EnderStick;
import com.enderstick.Mode;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.screen.AnvilScreenHandler;
import net.minecraft.screen.Property;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Наковальня: открывает режимы и складывает уровни чар. */
@Mixin(AnvilScreenHandler.class)
public abstract class AnvilScreenHandlerMixin {
    @Shadow @Final private Property levelCost;
    @Shadow private int repairItemUsage;
    @Shadow private String newItemName;

    @Inject(method = "updateResult", at = @At("HEAD"), cancellable = true)
    private void enderstick$combine(CallbackInfo ci) {
        AnvilScreenHandler self = (AnvilScreenHandler) (Object) this;
        ItemStack left = self.getSlot(0).getStack();
        ItemStack right = self.getSlot(1).getStack();
        if (!EnderStick.isEnder(left) || right.isEmpty()) return;

        // Эндер палка + оружие = эндер оружие (копьё с Lunge открывает рывок)
        if (left.isOf(EnderStick.ITEM) && EnderStick.level(right, Enchantments.LUNGE) == 0) {
            Item made = enderstick$weapon(right);
            if (made != null) {
                ItemStack tool = new ItemStack(made);
                EnchantmentHelper.set(tool, EnderStick.sum(left.getEnchantments(), right.getEnchantments()));
                enderstick$offer(self, tool, 10, 0, ci);
                return;
            }
        }

        // Открытие режима
        Mode mode = null;
        int amount = 1;
        PotionContentsComponent potion = null;
        if (left.isOf(EnderStick.ITEM)) {
        if (right.isOf(Items.ENDER_PEARL)) {
            mode = Mode.PEARL;
        } else if (right.isOf(Items.BREEZE_ROD)) {
            mode = Mode.WIND;
            amount = 32;
        } else if (right.isOf(Items.DIAMOND_HELMET) || right.isOf(Items.DIAMOND_CHESTPLATE)
                || right.isOf(Items.DIAMOND_LEGGINGS) || right.isOf(Items.DIAMOND_BOOTS)) {
            mode = Mode.REFLECT;
        } else if (Registries.ITEM.getId(right.getItem()).getPath().endsWith("_spear")
                && EnderStick.level(right, Enchantments.LUNGE) > 0) {
            mode = Mode.DASH;
        } else if (right.isOf(Items.POTION) || right.isOf(Items.SPLASH_POTION) || right.isOf(Items.LINGERING_POTION)) {
            potion = right.getOrDefault(DataComponentTypes.POTION_CONTENTS, PotionContentsComponent.DEFAULT);
            boolean any = false;
            for (StatusEffectInstance effect : potion.getEffects()) {
                if (effect.getEffectType().value().getCategory() == StatusEffectCategory.HARMFUL) return;
                any = true;
            }
            if (any) mode = Mode.POTION;
        }
        }

        if (mode != null) {
            boolean useless = right.getCount() < amount
                    || (mode != Mode.POTION && (Mode.unlocked(left) & mode.bit()) != 0)
                    || (mode == Mode.POTION && left.getOrDefault(EnderStick.POTIONS, List.of()).size() >= 10);
            if (useless) {
                enderstick$nothing(self, ci);
                return;
            }
            ItemStack result = left.copy();
            if (potion != null) {
                List<PotionContentsComponent> potions =
                        new ArrayList<>(left.getOrDefault(EnderStick.POTIONS, List.of()));
                potions.add(potion);
                result.set(EnderStick.POTIONS, List.copyOf(potions));
                if (potions.size() > 5) mode = Mode.POTION2;
            }
            result.set(EnderStick.MODES, Mode.unlocked(left) | mode.bit());
            result.set(EnderStick.SELECTED, mode.ordinal());
            enderstick$offer(self, result, 5, amount, ci);
            return;
        }

        // Чары с книги или со второй палки
        ItemEnchantmentsComponent added;
        if (right.isOf(left.getItem())) {
            added = right.getEnchantments();
        } else if (right.isOf(Items.ENCHANTED_BOOK)) {
            added = right.getOrDefault(DataComponentTypes.STORED_ENCHANTMENTS, ItemEnchantmentsComponent.DEFAULT);
        } else {
            return;
        }

        ItemStack result = left.copy();
        EnchantmentHelper.set(result, EnderStick.sum(left.getEnchantments(), added));
        if (right.isOf(EnderStick.ITEM) && left.isOf(EnderStick.ITEM)) {
            result.set(EnderStick.MODES, Mode.unlocked(left) | Mode.unlocked(right));
        }
        if (result.getEnchantments().equals(left.getEnchantments()) && Mode.unlocked(result) == Mode.unlocked(left)) {
            enderstick$nothing(self, ci);
            return;
        }
        // не выше 39, иначе наковальня пишет "слишком дорого"
        enderstick$offer(self, result, Math.min(39, Math.max(1, EnderStick.surcharge(result))), 0, ci);
    }

    private Item enderstick$weapon(ItemStack stack) {
        if (stack.isOf(Items.DIAMOND_PICKAXE)) return EnderStick.PICKAXE;
        if (stack.isOf(Items.DIAMOND_AXE)) return EnderStick.AXE;
        if (stack.isOf(Items.DIAMOND_SHOVEL)) return EnderStick.SHOVEL;
        if (stack.isOf(Items.DIAMOND_HOE)) return EnderStick.HOE;
        if (stack.isOf(Items.DIAMOND_SWORD)) return EnderStick.SWORD;
        if (stack.isOf(Items.DIAMOND_SPEAR)) return EnderStick.SPEAR;
        if (stack.isOf(Items.BOW)) return EnderStick.BOW;
        if (stack.isOf(Items.CROSSBOW)) return EnderStick.CROSSBOW;
        if (stack.isOf(Items.TRIDENT)) return EnderStick.TRIDENT;
        return null;
    }

    private void enderstick$offer(AnvilScreenHandler self, ItemStack result, int cost, int used, CallbackInfo ci) {
        if (newItemName != null && !newItemName.isBlank() && !newItemName.equals(result.getName().getString())) {
            result.set(DataComponentTypes.CUSTOM_NAME, Text.literal(newItemName));
        }
        repairItemUsage = used;
        levelCost.set(cost);
        self.getSlot(2).setStack(result);
        self.sendContentUpdates();
        ci.cancel();
    }

    private void enderstick$nothing(AnvilScreenHandler self, CallbackInfo ci) {
        self.getSlot(2).setStack(ItemStack.EMPTY);
        levelCost.set(0);
        ci.cancel();
    }
}
