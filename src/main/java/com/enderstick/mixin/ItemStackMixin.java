package com.enderstick.mixin;

import com.enderstick.EnderStick;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Уже зачарованную палку можно снова положить на стол. */
@Mixin(ItemStack.class)
public abstract class ItemStackMixin {
    @Inject(method = "isEnchantable", at = @At("HEAD"), cancellable = true)
    private void enderstick$alwaysEnchantable(CallbackInfoReturnable<Boolean> cir) {
        if (((ItemStack) (Object) this).isOf(EnderStick.ITEM)) cir.setReturnValue(true);
    }
}
