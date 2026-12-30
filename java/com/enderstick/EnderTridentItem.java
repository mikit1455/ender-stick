package com.enderstick;

import java.util.List;

import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.consume.UseAction;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

public class EnderTridentItem extends Item implements Ability {
    public static final String[] MODES = {"Thunder", "Vortex", "Teleport"};

    public EnderTridentItem(Settings settings) {
        super(settings);
    }

    @Override
    public UseAction getUseAction(ItemStack stack) {
        return UseAction.TRIDENT;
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
        if (!Ability.ready(world, player, "TRIDENT")) return ActionResult.FAIL;
        player.setCurrentHand(hand);
        return ActionResult.CONSUME;
    }

    @Override
    public boolean onStoppedUsing(ItemStack stack, World world, LivingEntity user, int remainingUseTicks) {
        if (!(user instanceof PlayerEntity player)) return false;
        if (getMaxUseTime(stack, user) - remainingUseTicks < 10) return false;

        // Riptide: рывок вместо броска
        if (EnderStick.level(stack, Enchantments.RIPTIDE) > 0) {
            float power = Math.min(EnchantmentHelper.getTridentSpinAttackStrength(stack, player), 6.0f);
            Vec3d dash = player.getRotationVector().normalize().multiply(power);
            player.addVelocity(dash.x, dash.y, dash.z);
            player.useRiptide(20, 8.0f, stack);
            if (player.isOnGround()) player.move(MovementType.SELF, new Vec3d(0.0, 1.2, 0.0));
            Cooldowns.start(player, "TRIDENT", 60);
            return true;
        }

        Cooldowns.start(player, "TRIDENT", 20);
        if (world instanceof ServerWorld serverWorld) {
            boolean keep = Arrows.free(player, stack);
            stack.damage(1, player, EquipmentSlot.MAINHAND);
            if (stack.isEmpty()) return true;
            ItemStack thrown = stack.copyWithCount(1);
            ThrownTridentEntity entity = new ThrownTridentEntity(EnderStick.THROWN, player, world, thrown);
            entity.setVelocity(player, player.getPitch(), player.getYaw(), 0.0f, 2.5f, 0.5f);
            entity.setup(keep, EnderStick.level(stack, Enchantments.LOYALTY),
                    Ability.selected(stack, MODES.length));
            ProjectileEntity.spawn(entity, serverWorld, thrown);
            world.playSoundFromEntity(null, player, SoundEvents.ITEM_TRIDENT_THROW.value(),
                    SoundCategory.PLAYERS, 1.0f, 1.0f);
            if (!keep) stack.decrement(1);
        }
        return true;
    }

    @Override
    public void postDamageEntity(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        stack.damage(1, attacker, EquipmentSlot.MAINHAND);
    }

    @Override
    public String abilityId(ItemStack stack) {
        return "TRIDENT";
    }

    @Override
    public List<String> tooltip(ItemStack stack) {
        return Ability.modes(stack, MODES, "Hold Right Click: throw");
    }
}
