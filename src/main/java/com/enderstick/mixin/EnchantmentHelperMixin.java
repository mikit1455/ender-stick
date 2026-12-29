package com.enderstick.mixin;

import com.enderstick.HeldContext;
import com.enderstick.EnderStick;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.BiConsumer;

/** Пока палка в руке, чары брони на ней работают. */
@Mixin(EnchantmentHelper.class)
public abstract class EnchantmentHelperMixin {
    private static final String EACH = "forEachEnchantment(Lnet/minecraft/item/ItemStack;Lnet/minecraft/entity/EquipmentSlot;Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/enchantment/EnchantmentHelper$ContextAwareConsumer;)V";
    private static final String ATTRIBUTES = "applyAttributeModifiers(Lnet/minecraft/item/ItemStack;Lnet/minecraft/entity/EquipmentSlot;Ljava/util/function/BiConsumer;)V";

    private static boolean enderstick$held(ItemStack stack, EquipmentSlot slot) {
        return slot == EquipmentSlot.MAINHAND && stack.isOf(EnderStick.ITEM);
    }

    @Inject(method = EACH, at = @At("HEAD"))
    private static void enderstick$eachStart(ItemStack stack, EquipmentSlot slot, LivingEntity entity,
                                            @Coerce Object consumer, CallbackInfo ci) {
        if (enderstick$held(stack, slot)) HeldContext.ACTIVE.set(true);
    }

    @Inject(method = EACH, at = @At("RETURN"))
    private static void enderstick$eachEnd(ItemStack stack, EquipmentSlot slot, LivingEntity entity,
                                          @Coerce Object consumer, CallbackInfo ci) {
        HeldContext.ACTIVE.set(false);
    }

    @Inject(method = ATTRIBUTES, at = @At("HEAD"))
    private static void enderstick$attrStart(ItemStack stack, EquipmentSlot slot, BiConsumer<?, ?> consumer, CallbackInfo ci) {
        if (enderstick$held(stack, slot)) HeldContext.ACTIVE.set(true);
    }

    @Inject(method = ATTRIBUTES, at = @At("RETURN"))
    private static void enderstick$attrEnd(ItemStack stack, EquipmentSlot slot, BiConsumer<?, ?> consumer, CallbackInfo ci) {
        HeldContext.ACTIVE.set(false);
    }
}
