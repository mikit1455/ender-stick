package com.enderstick;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.BlockState;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.projectile.thrown.SplashPotionEntity;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.thrown.EnderPearlEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.consume.UseAction;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

public class EnderStickItem extends Item {
    public EnderStickItem(Settings settings) {
        super(settings);
    }

    // Копает всё, но со скоростью руки
    @Override
    public float getMiningSpeed(ItemStack stack, BlockState state) {
        return 1.0f;
    }

    @Override
    public boolean isCorrectForDrops(ItemStack stack, BlockState state) {
        return true;
    }

    @Override
    public UseAction getUseAction(ItemStack stack) {
        return Mode.selected(stack) == Mode.REFLECT ? UseAction.BLOCK : UseAction.NONE;
    }

    @Override
    public int getMaxUseTime(ItemStack stack, LivingEntity user) {
        return 60; // отражение держится 3 секунды
    }

    @Override
    public ActionResult use(World world, PlayerEntity player, Hand hand) {
        ItemStack stack = player.getStackInHand(hand);
        Mode mode = Mode.selected(stack);
        if (mode == null) return ActionResult.PASS;

        // Shift + ПКМ: следующий режим
        if (player.isSneaking()) {
            Mode next = Mode.next(stack);
            Cooldowns.start(player, "LOCK", 100); // 5 секунд после смены режима
            if (!world.isClient()) player.sendMessage(Text.literal("Mode: " + next.title), true);
            return ActionResult.SUCCESS;
        }

        long left = Cooldowns.left(player, mode.name());
        if (left > 0) {
            if (!world.isClient()) {
                player.sendMessage(Text.literal(mode.title + ": " + ((left + 19) / 20) + "s"), true);
            }
            return ActionResult.FAIL;
        }

        switch (mode) {
            case PEARL -> {
                if (world instanceof ServerWorld serverWorld) {
                    ProjectileEntity.spawnWithVelocity(EnderPearlEntity::new, serverWorld,
                            new ItemStack(Items.ENDER_PEARL), player, 0.0f, 1.5f, 1.0f);
                }
                Cooldowns.start(player, mode.name(), 600);
            }
            case DASH -> {
                Vec3d dash = player.getRotationVector().normalize().multiply(2.0);
                player.addVelocity(dash.x, dash.y, dash.z);
                player.useRiptide(20, 8.0f, stack); // врезаешься во врага и наносишь урон
                if (player.isOnGround()) player.move(MovementType.SELF, new Vec3d(0.0, 1.2, 0.0));
                world.playSoundFromEntity(null, player, SoundEvents.ITEM_TRIDENT_RIPTIDE_3.value(),
                        SoundCategory.PLAYERS, 1.0f, 1.0f);
                Cooldowns.start(player, mode.name(), 100);
            }
            case WIND -> {
                Vec3d v = player.getVelocity();
                player.setVelocity(v.x, 1.1, v.z);
                Cooldowns.jumped(player);
                if (world instanceof ServerWorld serverWorld) {
                    serverWorld.spawnParticles(ParticleTypes.GUST_EMITTER_SMALL,
                            player.getX(), player.getY(), player.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
                }
                world.playSoundFromEntity(null, player, SoundEvents.ITEM_TRIDENT_THROW.value(),
                        SoundCategory.PLAYERS, 1.0f, 0.6f);
            }
            case REFLECT -> {
                player.setCurrentHand(hand);
                Cooldowns.start(player, mode.name(), 300);
                return ActionResult.CONSUME;
            }
            case POTION, POTION2 -> throwPotion(stack, world, player, mode);
        }
        stack.damage(1, player, hand == Hand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
        return ActionResult.SUCCESS;
    }

    private void throwPotion(ItemStack stack, World world, PlayerEntity player, Mode mode) {
        List<PotionContentsComponent> all = stack.getOrDefault(EnderStick.POTIONS, List.of());
        int from = mode == Mode.POTION ? 0 : 5;
        if (all.size() <= from) return;
        List<PotionContentsComponent> potions = all.subList(from, Math.min(all.size(), from + 5));

        // время всех зелий складывается и делится на 2
        int total = 0;
        Map<RegistryEntry<StatusEffect>, Integer> effects = new LinkedHashMap<>();
        for (PotionContentsComponent potion : potions) {
            int longest = 0;
            for (StatusEffectInstance effect : potion.getEffects()) {
                longest = Math.max(longest, effect.getDuration());
                effects.merge(effect.getEffectType(), effect.getAmplifier(), Math::max);
            }
            total += longest;
        }

        if (world instanceof ServerWorld serverWorld) {
            PotionContentsComponent mix = PotionContentsComponent.DEFAULT;
            for (var entry : effects.entrySet()) {
                int duration = entry.getKey().value().isInstant() ? 1 : Math.max(1, total / 2);
                mix = mix.with(new StatusEffectInstance(entry.getKey(), duration, entry.getValue()));
            }
            ItemStack splash = new ItemStack(Items.SPLASH_POTION);
            splash.set(DataComponentTypes.POTION_CONTENTS, mix);
            SplashPotionEntity thrown = new SplashPotionEntity(serverWorld, player, splash);
            thrown.setVelocity(0.0, -1.0, 0.0, 0.6f, 0.0f); // под ноги
            ProjectileEntity.spawn(thrown, serverWorld, splash);
        }
        // 2 минуты за каждое зелье, максимум 10
        Cooldowns.start(player, mode.name(), 2400 * potions.size());
    }

    @Override
    public void postDamageEntity(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (attacker.fallDistance > 1.5 && EnderStick.level(stack, Enchantments.DENSITY) > 0) attacker.fallDistance = 0;
        stack.damage(1, attacker, EquipmentSlot.MAINHAND);
    }

    @Override
    public boolean postMine(ItemStack stack, World world, BlockState state, BlockPos pos, LivingEntity miner) {
        if (!world.isClient() && state.getHardness(world, pos) > 0) stack.damage(1, miner, EquipmentSlot.MAINHAND);
        return true;
    }

    @Override
    public void postHit(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!(attacker.getEntityWorld() instanceof ServerWorld world)) return;
        DamageSource source = attacker instanceof PlayerEntity p
                ? attacker.getDamageSources().playerAttack(p)
                : attacker.getDamageSources().mobAttack(attacker);

        // Density: удар с падения
        if (attacker.fallDistance > 1.5) {
            float perBlock = EnchantmentHelper.getSmashDamagePerFallenBlock(world, stack, target, source, 0.0f);
            if (perBlock > 0) {
                target.timeUntilRegen = 0;
                target.damage(world, source, (float) (perBlock * attacker.fallDistance));
            }
        }

        // Multishot: широкий взмах по всем перед тобой
        int multishot = EnderStick.level(stack, Enchantments.MULTISHOT);
        if (multishot <= 0) return;
        double radius = 2.0 + 0.5 * Math.min(multishot, 6);
        Vec3d look = attacker.getRotationVector();
        for (LivingEntity other : world.getEntitiesByClass(LivingEntity.class,
                attacker.getBoundingBox().expand(radius), e -> e != attacker && e != target && e.isAlive())) {
            if (attacker.isTeammate(other) || attacker.distanceTo(other) > radius) continue;
            Vec3d to = new Vec3d(other.getX() - attacker.getX(), 0, other.getZ() - attacker.getZ()).normalize();
            if (to.dotProduct(new Vec3d(look.x, 0, look.z).normalize()) < 0.3) continue;
            float damage = EnchantmentHelper.getDamage(world, stack, other, source, 2.0f);
            if (other.damage(world, source, damage)) {
                other.takeKnockback(0.4 + 0.2 * EnderStick.level(stack, Enchantments.KNOCKBACK),
                        attacker.getX() - other.getX(), attacker.getZ() - other.getZ());
            }
        }
    }
}
