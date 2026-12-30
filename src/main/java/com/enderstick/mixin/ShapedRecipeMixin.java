package com.enderstick.mixin;

import com.enderstick.EnderStick;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.ShapedRecipe;
import net.minecraft.recipe.input.CraftingRecipeInput;
import net.minecraft.registry.RegistryWrapper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Чары с вещи в центре и с палок переходят на эндер оружие. */
@Mixin(ShapedRecipe.class)
public abstract class ShapedRecipeMixin {
    @Inject(method = "craft(Lnet/minecraft/recipe/input/CraftingRecipeInput;Lnet/minecraft/registry/RegistryWrapper$WrapperLookup;)Lnet/minecraft/item/ItemStack;",
            at = @At("RETURN"))
    private void enderstick$keepEnchantments(CraftingRecipeInput input, RegistryWrapper.WrapperLookup registries,
                                             CallbackInfoReturnable<ItemStack> cir) {
        ItemStack result = cir.getReturnValue();
        if (!EnderStick.isTool(result)) return;
        ItemEnchantmentsComponent all = result.getEnchantments();
        for (ItemStack stack : input.getStacks()) {
            all = EnderStick.sum(all, stack.getEnchantments());
        }
        EnchantmentHelper.set(result, all);
    }
}
