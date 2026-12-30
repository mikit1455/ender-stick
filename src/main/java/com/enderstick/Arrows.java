package com.enderstick;

import java.util.ArrayList;
import java.util.List;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.BlockState;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.item.ArrowItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

/** Стрельба из эндер лука и арбалета и всё, что происходит со стрелами. */
public final class Arrows {
    public static final String EXPLOSIVE = "es_explosive";
    public static final String DEMOLISH = "es_demolish";
    public static final String HOOK = "es_hook";
    public static final String SHORT = "es_short";
    private static final String TRAIL = "es_trail";

    private record Flying(PersistentProjectileEntity arrow, ServerWorld world, long born) {}
    private static final List<Flying> FLYING = new ArrayList<>();

    private Arrows() {}

    public static ItemStack find(PlayerEntity player, java.util.function.Predicate<ItemStack> wanted) {
        for (int i = 0; i < player.getInventory().size(); i++) {
            ItemStack stack = player.getInventory().getStack(i);
            if (!stack.isEmpty() && wanted.test(stack)) return stack;
        }
        return ItemStack.EMPTY;
    }

    public static boolean free(PlayerEntity player, ItemStack weapon) {
        return player.isInCreativeMode() || EnderStick.level(weapon, Enchantments.INFINITY) > 0;
    }

    /** Есть ли чем стрелять (и динамит, если режим взрывной). */
    public static boolean canShoot(PlayerEntity player, ItemStack weapon, String tag) {
        boolean needsTnt = tag != null && (tag.equals(EXPLOSIVE) || tag.equals(DEMOLISH));
        if (needsTnt && !player.isInCreativeMode() && find(player, s -> s.isOf(Items.TNT)).isEmpty()) return false;
        return free(player, weapon) || !find(player, s -> s.getItem() instanceof ArrowItem).isEmpty();
    }

    public static void shoot(ServerWorld world, PlayerEntity player, ItemStack stack, String tag,
                             int count, float spread, float speed, double damage) {
        if (!canShoot(player, stack, tag)) return;
        boolean free = free(player, stack);
        ItemStack found = find(player, s -> s.getItem() instanceof ArrowItem);
        ItemStack ammo = found.isEmpty() ? new ItemStack(Items.ARROW) : found.copyWithCount(1);
        ItemStack weapon = stack.copy();
        int total = Math.min(16, count * EnchantmentHelper.getProjectileCount(world, stack, player, 1));

        for (int i = 0; i < total; i++) {
            PersistentProjectileEntity arrow =
                    ((ArrowItem) ammo.getItem()).createArrow(world, ammo, player, weapon);
            float offset = i == 0 ? 0.0f : ((i + 1) / 2) * spread * (i % 2 == 0 ? 1 : -1);
            float lift = count > 1 ? (i % 3 - 1) * 2.0f : 0.0f;
            arrow.setVelocity(player, player.getPitch() + lift, player.getYaw() + offset, 0.0f, speed, 0.3f);
            arrow.setDamage(damage);
            if (i > 0 || free) arrow.pickupType = PersistentProjectileEntity.PickupPermission.CREATIVE_ONLY;
            if (tag != null) arrow.addCommandTag(tag);
            arrow.addCommandTag(TRAIL);
            ProjectileEntity.spawn(arrow, world, ammo);
            FLYING.add(new Flying(arrow, world, world.getTime()));
        }
        if (!free) found.decrement(1);
        if (tag != null && (tag.equals(EXPLOSIVE) || tag.equals(DEMOLISH)) && !player.isInCreativeMode()) {
            find(player, s -> s.isOf(Items.TNT)).decrement(1);
        }
        world.playSoundFromEntity(null, player, SoundEvents.ENTITY_ARROW_SHOOT, SoundCategory.PLAYERS, 1.0f, 1.0f);
    }

    /** Вызывается, когда стрела во что-то попала. */
    public static void impact(PersistentProjectileEntity arrow) {
        if (!(arrow.getEntityWorld() instanceof ServerWorld world)) return;
        arrow.getCommandTags().remove(TRAIL);
        Entity owner = arrow.getOwner();
        if (arrow.getCommandTags().remove(EXPLOSIVE)) {
            boom(world, arrow);
            for (LivingEntity target : world.getEntitiesByClass(LivingEntity.class,
                    arrow.getBoundingBox().expand(4.0), e -> e != owner && e.isAlive())) {
                target.timeUntilRegen = 0;
                target.damage(world, world.getDamageSources().explosion(arrow, owner), 14.0f);
            }
            arrow.discard();
        } else if (arrow.getCommandTags().remove(DEMOLISH)) {
            boom(world, arrow);
            BlockPos center = arrow.getBlockPos();
            for (BlockPos pos : BlockPos.iterate(center.add(-2, -2, -2), center.add(2, 2, 2))) {
                BlockState state = world.getBlockState(pos);
                float hardness = state.getHardness(world, pos);
                if (state.isAir() || state.hasBlockEntity() || hardness < 0 || hardness > 40) continue;
                if (pos.getSquaredDistance(center) <= 6.5) world.breakBlock(pos, true, owner);
            }
            arrow.discard();
        } else if (arrow.getCommandTags().remove(HOOK) && owner instanceof ServerPlayerEntity player
                && player.getEntityWorld() == world) {
            Vec3d to = new Vec3d(arrow.getX() - player.getX(), arrow.getY() - player.getY(),
                    arrow.getZ() - player.getZ());
            double power = Math.min(2.8, 0.5 + to.length() * 0.08);
            Vec3d pull = to.normalize().multiply(power).add(0.0, 0.35, 0.0);
            player.setVelocity(pull);
            player.networkHandler.sendPacket(new EntityVelocityUpdateS2CPacket(player));
            Cooldowns.protectFall(player, 100);
        }
    }

    private static void boom(ServerWorld world, Entity at) {
        world.spawnParticles(ParticleTypes.EXPLOSION_EMITTER, at.getX(), at.getY(), at.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
        world.playSoundFromEntity(null, at, SoundEvents.ITEM_TRIDENT_THROW.value(), SoundCategory.PLAYERS, 1.0f, 1.0f);
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> FLYING.removeIf(flying -> {
            PersistentProjectileEntity arrow = flying.arrow();
            long age = flying.world().getTime() - flying.born();
            if (arrow.isRemoved() || age > 200) return true;
            if (arrow.getCommandTags().contains(SHORT) && age > 6) {
                arrow.discard();
                return true;
            }
            // эндер след
            if (arrow.getCommandTags().contains(TRAIL)) {
                flying.world().spawnParticles(ParticleTypes.PORTAL,
                        arrow.getX(), arrow.getY(), arrow.getZ(), 4, 0.05, 0.05, 0.05, 0.0);
            }
            return false;
        }));
    }
}
