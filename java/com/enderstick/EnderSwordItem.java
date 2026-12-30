package com.enderstick;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.AttributeModifierSlot;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.world.World;

public class EnderSwordItem extends Item implements Ability {
    public static final String[] MODES = {"Loot", "Damage", "Knockback"};

    public EnderSwordItem(Settings settings) {
        super(settings);
    }

    public static AttributeModifiersComponent stats(double damage) {
        return AttributeModifiersComponent.builder()
                .add(EntityAttributes.ATTACK_DAMAGE, new EntityAttributeModifier(Item.BASE_ATTACK_DAMAGE_MODIFIER_ID,
                        damage, EntityAttributeModifier.Operation.ADD_VALUE), AttributeModifierSlot.MAINHAND)
                .add(EntityAttributes.ATTACK_SPEED, new EntityAttributeModifier(Item.BASE_ATTACK_SPEED_MODIFIER_ID,
                        -2.4, EntityAttributeModifier.Operation.ADD_VALUE), AttributeModifierSlot.MAINHAND)
                .build();
    }

    @Override
    public ActionResult use(World world, PlayerEntity player, Hand hand) {
        ItemStack stack = player.getStackInHand(hand);
        if (player.isSneaking()) {
            int mode = Ability.cycle(world, player, stack, MODES);
            stack.set(DataComponentTypes.ATTRIBUTE_MODIFIERS, stats(mode == 1 ? 10.0 : 6.0));
            return ActionResult.SUCCESS;
        }
        if (!Ability.ready(world, player, "SWORD")) return ActionResult.FAIL;
        Cooldowns.start(player, "SWORD", 1200);
        if (world instanceof ServerWorld serverWorld) {
            for (LivingEntity enemy : serverWorld.getEntitiesByClass(LivingEntity.class,
                    player.getBoundingBox().expand(50.0), e -> e instanceof Monster && e.isAlive())) {
                Highlights.add(serverWorld, enemy);
            }
        }
        return ActionResult.SUCCESS;
    }

    @Override
    public void postHit(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (Ability.selected(stack, MODES.length) == 2) {
            target.takeKnockback(1.5, attacker.getX() - target.getX(), attacker.getZ() - target.getZ());
        }
    }

    @Override
    public void postDamageEntity(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        stack.damage(1, attacker, EquipmentSlot.MAINHAND);
    }

    @Override
    public String abilityId(ItemStack stack) {
        return "SWORD";
    }

    @Override
    public List<String> tooltip(ItemStack stack) {
        return new ArrayList<>(Ability.modes(stack, MODES, "Right Click: highlight enemies (60s)"));
    }
}
