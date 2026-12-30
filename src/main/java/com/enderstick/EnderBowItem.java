package com.enderstick;

import java.util.List;

import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.consume.UseAction;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.world.World;

public class EnderBowItem extends Item implements Ability {
    public static final String[] MODES = {"Ender Bow", "Sniper", "Shotgun", "Explosive", "Demolition"};

    public EnderBowItem(Settings settings) {
        super(settings);
    }

    public static int mode(ItemStack stack) {
        return Ability.selected(stack, MODES.length);
    }

    private static String tag(ItemStack stack) {
        return switch (mode(stack)) {
            case 2 -> Arrows.SHORT;
            case 3 -> Arrows.EXPLOSIVE;
            case 4 -> Arrows.DEMOLISH;
            default -> null;
        };
    }

    @Override
    public UseAction getUseAction(ItemStack stack) {
        return UseAction.BOW;
    }

    @Override
    public int getMaxUseTime(ItemStack stack, LivingEntity user) {
        return 72000;
    }

    @Override
    public ActionResult use(World world, PlayerEntity player, Hand hand) {
        ItemStack stack = player.getStackInHand(hand);
        if (player.isSneaking()) {
            Ability.cycle(world, player, stack, MODES);
            return ActionResult.SUCCESS;
        }
        if (!Ability.ready(world, player, "BOW") || !Arrows.canShoot(player, stack, tag(stack))) {
            return ActionResult.FAIL;
        }
        player.setCurrentHand(hand);
        return ActionResult.CONSUME;
    }

    @Override
    public boolean onStoppedUsing(ItemStack stack, World world, LivingEntity user, int remainingUseTicks) {
        if (!(user instanceof PlayerEntity player)) return false;
        int mode = mode(stack);
        int used = getMaxUseTime(stack, user) - remainingUseTicks;
        // снайпер: полный натяг совпадает с картинкой (1 сек), баланс перезарядкой после выстрела
        int draw = mode == 0 ? 12 : mode == 2 ? 15 : 20;
        draw = Math.max(4, draw - draw * Math.min(3, LongLevel.quick(stack)) / 5);
        float pull = Math.min(1.0f, used / (float) draw);
        if (pull < (mode == 1 ? 1.0f : 0.3f)) return false;
        if (mode == 1) Cooldowns.start(player, "BOW", 40);
        if (world instanceof ServerWorld serverWorld) {
            switch (mode) {
                case 1 -> Arrows.shoot(serverWorld, player, stack, null, 1, 2.5f, 4.5f, 5.0);
                case 2 -> Arrows.shoot(serverWorld, player, stack, Arrows.SHORT, 8, 2.5f, 1.8f * pull, 2.5);
                default -> Arrows.shoot(serverWorld, player, stack, tag(stack), 1, 2.5f, 3.0f * pull, 2.0);
            }
            stack.damage(1, player, EquipmentSlot.MAINHAND);
        }
        return true;
    }

    @Override
    public String abilityId(ItemStack stack) {
        return "BOW";
    }

    @Override
    public List<String> tooltip(ItemStack stack) {
        return Ability.modes(stack, MODES, "Explosive modes need TNT");
    }

    private static final class LongLevel {
        static int quick(ItemStack stack) {
            return EnderStick.level(stack, Enchantments.QUICK_CHARGE);
        }
    }
}
