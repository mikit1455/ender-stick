package com.enderstick;

import java.util.List;

import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.world.World;

public class EnderSpearItem extends Item implements Ability {
    public static final String[] MODES = {"Speed", "High Jump", "Slow Falling"};

    public EnderSpearItem(Settings settings) {
        super(settings);
    }

    // пока копьё в руке, действует выбранный бонус
    @Override
    public void inventoryTick(ItemStack stack, ServerWorld world, Entity entity, EquipmentSlot slot) {
        if (slot != EquipmentSlot.MAINHAND || !(entity instanceof PlayerEntity player)) return;
        int mode = Ability.selected(stack, MODES.length);
        var effect = mode == 0 ? StatusEffects.SPEED : mode == 1 ? StatusEffects.JUMP_BOOST : StatusEffects.SLOW_FALLING;
        int amplifier = mode == 0 ? 1 : mode == 1 ? 2 : 0;
        player.addStatusEffect(new StatusEffectInstance(effect, 15, amplifier, true, false));
        if (mode == 1) Cooldowns.protectFall(player, 40);
    }

    @Override
    public ActionResult use(World world, PlayerEntity player, Hand hand) {
        ItemStack stack = player.getStackInHand(hand);
        if (player.isSneaking()) {
            Ability.cycle(world, player, stack, MODES);
            return ActionResult.SUCCESS;
        }
        if (!Ability.ready(world, player, "SPEAR")) return ActionResult.FAIL;
        Cooldowns.start(player, "SPEAR", 200);
        if (world instanceof ServerWorld serverWorld) {
            DamageSource source = player.getDamageSources().playerAttack(player);
            for (LivingEntity target : serverWorld.getEntitiesByClass(LivingEntity.class,
                    player.getBoundingBox().expand(6.0), e -> e != player && e.isAlive())) {
                if (player.isTeammate(target) || player.distanceTo(target) > 6.0f) continue;
                float damage = EnchantmentHelper.getDamage(serverWorld, stack, target, source, 10.0f);
                if (target.damage(serverWorld, source, damage)) {
                    EnchantmentHelper.onTargetDamaged(serverWorld, target, source, stack);
                    target.takeKnockback(1.0, player.getX() - target.getX(), player.getZ() - target.getZ());
                }
                serverWorld.spawnParticles(ParticleTypes.SWEEP_ATTACK,
                        target.getX(), target.getY() + 1.0, target.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
            }
            stack.damage(2, player, EquipmentSlot.MAINHAND);
        }
        return ActionResult.SUCCESS;
    }

    @Override
    public void postDamageEntity(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        stack.damage(1, attacker, EquipmentSlot.MAINHAND);
    }

    @Override
    public String abilityId(ItemStack stack) {
        return "SPEAR";
    }

    @Override
    public List<String> tooltip(ItemStack stack) {
        return Ability.modes(stack, MODES, "Right Click: strike all around (10s)");
    }
}
