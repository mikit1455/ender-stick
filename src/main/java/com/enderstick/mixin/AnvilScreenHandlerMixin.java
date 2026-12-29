package com.enderstick.mixin;

import com.enderstick.EnderStick;
import com.enderstick.Mode;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.entity.effect.StatusEffectInstance;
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
        if (!left.isOf(EnderStick.ITEM) || right.isEmpty()) return;

        // Открытие режима
        Mode mode = null;
        int amount = 1;
        PotionContentsComponent potion = null;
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

        if (mode != null) {
            boolean useless = right.getCount() < amount
                    || (mode != Mode.POTION && (Mode.unlocked(left) & mode.bit()) != 0);
            if (useless) {
                enderstick$nothing(self, ci);
                return;
            }
            ItemStack result = left.copy();
            result.set(EnderStick.MODES, Mode.unlocked(left) | mode.bit());
            result.set(EnderStick.SELECTED, mode.ordinal());
            if (potion != null) result.set(DataComponentTypes.POTION_CONTENTS, potion);
            enderstick$offer(self, result, 5, amount, ci);
            return;
        }

        // Чары с книги или со второй палки
        ItemEnchantmentsComponent added;
        if (right.isOf(EnderStick.ITEM)) {
            added = right.getEnchantments();
        } else if (right.isOf(Items.ENCHANTED_BOOK)) {
            added = right.getOrDefault(DataComponentTypes.STORED_ENCHANTMENTS, ItemEnchantmentsComponent.DEFAULT);
        } else {
            return;
        }

        ItemStack result = left.copy();
        ItemEnchantmentsComponent.Builder builder = new ItemEnchantmentsComponent.Builder(left.getEnchantments());
        for (var entry : added.getEnchantmentEntries()) {
            var enchantment = entry.getKey();
            if (EnderStick.banned(enchantment)) continue;
            boolean single = enchantment.value().getMaxLevel() == 1 && !enchantment.matchesKey(Enchantments.MULTISHOT);
            int sum = builder.getLevel(enchantment) + entry.getIntValue();
            builder.set(enchantment, Math.min(single ? 1 : EnderStick.MAX_LEVEL, sum));
        }
        EnchantmentHelper.set(result, builder.build());
        if (right.isOf(EnderStick.ITEM)) {
            result.set(EnderStick.MODES, Mode.unlocked(left) | Mode.unlocked(right));
        }
        if (result.getEnchantments().equals(left.getEnchantments()) && Mode.unlocked(result) == Mode.unlocked(left)) {
            enderstick$nothing(self, ci);
            return;
        }
        // не выше 39, иначе наковальня пишет "слишком дорого"
        enderstick$offer(self, result, Math.min(39, Math.max(1, EnderStick.surcharge(result))), 0, ci);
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
