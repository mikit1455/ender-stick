package com.enderstick.mixin;

import com.enderstick.EnderBowItem;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Приближение в режиме снайпера. */
@Mixin(AbstractClientPlayerEntity.class)
public abstract class SniperZoomMixin {
    @Inject(method = "getFovMultiplier", at = @At("RETURN"), cancellable = true)
    private void enderstick$zoom(boolean firstPerson, float scale, CallbackInfoReturnable<Float> cir) {
        AbstractClientPlayerEntity player = (AbstractClientPlayerEntity) (Object) this;
        ItemStack stack = player.getActiveItem();
        if (firstPerson && player.isUsingItem() && stack.getItem() instanceof EnderBowItem
                && EnderBowItem.mode(stack) == 1) {
            cir.setReturnValue(0.2f);
        }
    }
}
