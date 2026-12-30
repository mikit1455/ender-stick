package com.enderstick.mixin;

import com.enderstick.Arrows;
import com.enderstick.EnderStick;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PersistentProjectileEntity.class)
public abstract class ArrowImpactMixin {
    @Inject(method = "onEntityHit", at = @At("HEAD"))
    private void enderstick$entity(EntityHitResult result, CallbackInfo ci) {
        PersistentProjectileEntity arrow = (PersistentProjectileEntity) (Object) this;
        ItemStack weapon = arrow.getWeaponStack();
        // все дробины наносят урон
        if (weapon != null && EnderStick.isEnder(weapon)) result.getEntity().timeUntilRegen = 0;
        Arrows.impact(arrow);
    }

    @Inject(method = "onBlockHit", at = @At("TAIL"))
    private void enderstick$block(BlockHitResult result, CallbackInfo ci) {
        Arrows.impact((PersistentProjectileEntity) (Object) this);
    }
}
