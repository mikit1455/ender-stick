package com.enderstick.mixin;

import com.enderstick.Ability;
import com.enderstick.Cooldowns;
import com.enderstick.EnderStick;
import com.enderstick.Mode;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Белая полоска перезарядки на предмете, не блокирует смену режима. */
@Mixin(DrawContext.class)
public abstract class DrawContextMixin {
    @Inject(method = "drawCooldownProgress", at = @At("TAIL"))
    private void enderstick$cooldown(ItemStack stack, int x, int y, CallbackInfo ci) {
        var player = MinecraftClient.getInstance().player;
        if (player == null || !EnderStick.isEnder(stack)) return;
        String id;
        if (stack.getItem() instanceof Ability ability) {
            id = ability.abilityId(stack);
        } else {
            Mode mode = Mode.selected(stack);
            if (mode == null) return;
            id = mode.name();
        }
        float progress = Cooldowns.progress(player, id);
        if (progress <= 0.0f) return;
        int top = y + (int) Math.floor(16.0f * (1.0f - progress));
        ((DrawContext) (Object) this).fill(x, top, x + 16, y + 16, 0x7FFFFFFF);
    }
}
