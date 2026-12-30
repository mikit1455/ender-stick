package com.enderstick;

import java.util.List;

import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.world.World;

public class EnderCrossbowItem extends Item implements Ability {
    public static final String[] MODES = {"Rapid Fire", "Shotgun", "Explosive", "Hook"};
    private static final int[] DELAY = {6, 30, 60, 30};

    public EnderCrossbowItem(Settings settings) {
        super(settings);
    }

    @Override
    public ActionResult use(World world, PlayerEntity player, Hand hand) {
        ItemStack stack = player.getStackInHand(hand);
        if (player.isSneaking()) {
            Ability.cycle(world, player, stack, MODES);
            return ActionResult.SUCCESS;
        }
        int mode = Ability.selected(stack, MODES.length);
        String tag = mode == 1 ? Arrows.SHORT : mode == 2 ? Arrows.EXPLOSIVE : mode == 3 ? Arrows.HOOK : null;
        if (Cooldowns.left(player, "CROSSBOW") > 0 || !Arrows.canShoot(player, stack, tag)) {
            return ActionResult.FAIL;
        }
        int quick = Math.min(4, EnderStick.level(stack, Enchantments.QUICK_CHARGE));
        Cooldowns.start(player, "CROSSBOW", Math.max(3, DELAY[mode] - DELAY[mode] * quick / 5));
        if (world instanceof ServerWorld serverWorld) {
            if (mode == 1) {
                Arrows.shoot(serverWorld, player, stack, tag, 5, 3.0f, 2.0f, 3.0);
            } else {
                Arrows.shoot(serverWorld, player, stack, tag, 1, 2.5f, 3.2f, 2.5);
            }
            stack.damage(1, player, hand == Hand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
        }
        return ActionResult.SUCCESS;
    }

    @Override
    public String abilityId(ItemStack stack) {
        return "CROSSBOW";
    }

    @Override
    public List<String> tooltip(ItemStack stack) {
        return Ability.modes(stack, MODES, "Right Click: shoot");
    }
}
