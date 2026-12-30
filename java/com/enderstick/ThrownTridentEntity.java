package com.enderstick;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.storage.ReadView;
import net.minecraft.storage.WriteView;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

public class ThrownTridentEntity extends PersistentProjectileEntity {
    private boolean copy;          // копия (Infinity, Multishot): подобрать нельзя, сама исчезает
    private boolean dealtDamage;
    private int loyalty;
    private int mode = -1;
    private final Set<Integer> hit = new HashSet<>();

    public ThrownTridentEntity(EntityType<? extends ThrownTridentEntity> type, World world) {
        super(type, world);
    }

    public ThrownTridentEntity(EntityType<? extends ThrownTridentEntity> type, LivingEntity owner, World world, ItemStack stack) {
        super(type, owner, world, stack, stack);
    }

    public void setup(boolean copy, int loyalty, int mode) {
        this.mode = mode;
        this.copy = copy;
        this.loyalty = loyalty;
        if (copy) this.pickupType = PickupPermission.CREATIVE_ONLY;
    }

    @Override
    protected ItemStack getDefaultItemStack() {
        return new ItemStack(EnderStick.TRIDENT);
    }

    @Override
    protected SoundEvent getHitSound() {
        return SoundEvents.ITEM_TRIDENT_HIT_GROUND;
    }

    // Как трезубец: в земле не исчезает
    @Override
    protected void age() {
        if (copy) super.age();
    }

    @Override
    public void tick() {
        if (inGroundTime > 4) dealtDamage = true;
        Entity owner = getOwner();
        // Loyalty: возвращается к хозяину
        if (loyalty > 0 && (dealtDamage || isNoClip()) && !getEntityWorld().isClient()) {
            if (owner instanceof PlayerEntity player && player.isAlive() && !player.isSpectator()
                    && player.getEntityWorld() == getEntityWorld()) {
                setNoClip(true);
                Vec3d to = player.getEyePos().subtract(getX(), getY(), getZ());
                int speed = Math.min(loyalty, 10);
                setPosition(getX(), getY() + to.y * 0.015 * speed, getZ());
                setVelocity(getVelocity().multiply(0.95).add(to.normalize().multiply(0.05 * speed)));
            } else {
                setNoClip(false);
            }
        }
        super.tick();
    }

    @Override
    protected boolean tryPickup(PlayerEntity player) {
        if (copy) {
            // копия, вернувшаяся по Loyalty, просто пропадает
            if (isNoClip() && getOwner() == player) return true;
            return false;
        }
        return super.tryPickup(player)
                || (isNoClip() && getOwner() == player && player.getInventory().insertStack(asItemStack()));
    }

    @Override
    protected boolean canHit(Entity entity) {
        return !dealtDamage && !hit.contains(entity.getId()) && super.canHit(entity);
    }

    @Override
    protected void onEntityHit(EntityHitResult result) {
        if (!(getEntityWorld() instanceof ServerWorld world)) return;
        Entity target = result.getEntity();
        ItemStack stack = getWeaponStack() == null ? asItemStack() : getWeaponStack();
        hit.add(target.getId());
        special(world);

        DamageSource source = getDamageSources().trident(this, getOwner() == null ? this : getOwner());
        int power = EnderStick.level(stack, Enchantments.POWER);
        float base = 9.0f + (power > 0 ? 0.5f * (power + 1) : 0.0f);
        float damage = EnchantmentHelper.getDamage(world, stack, target, source, base);

        target.timeUntilRegen = 0; // чтобы все снаряды Multishot засчитались
        if (target.damage(world, source, damage)) {
            EnchantmentHelper.onTargetDamaged(world, target, source, stack);
            int fire = EnderStick.level(stack, Enchantments.FLAME) + EnderStick.level(stack, Enchantments.FIRE_ASPECT);
            if (fire > 0) target.setOnFireFor(4.0f * fire);
            int punch = EnderStick.level(stack, Enchantments.PUNCH) + EnderStick.level(stack, Enchantments.KNOCKBACK);
            if (punch > 0 && target instanceof LivingEntity living) {
                Vec3d v = getVelocity();
                living.takeKnockback(0.5 * punch, -v.x, -v.z);
            }
            if (EnderStick.level(stack, Enchantments.CHANNELING) > 0 && world.isSkyVisible(target.getBlockPos())) {
                LightningEntity bolt = EntityType.LIGHTNING_BOLT.create(world, SpawnReason.TRIGGERED);
                if (bolt != null) {
                    bolt.refreshPositionAfterTeleport(target.getX(), target.getY(), target.getZ());
                    world.spawnEntity(bolt);
                }
            }
        }

        if (hit.size() > EnderStick.level(stack, Enchantments.PIERCING)) {
            dealtDamage = true;
            setVelocity(getVelocity().multiply(-0.02, -0.1, -0.02));
        }
    }

    @Override
    protected void onBlockHit(BlockHitResult result) {
        super.onBlockHit(result);
        if (getEntityWorld() instanceof ServerWorld world) special(world);
    }

    /** Действие режима в точке удара, один раз за бросок. */
    private void special(ServerWorld world) {
        int used = mode;
        mode = -1;
        Entity owner = getOwner();
        if (used == 0) {
            LightningEntity bolt = EntityType.LIGHTNING_BOLT.create(world, SpawnReason.TRIGGERED);
            if (bolt != null) {
                bolt.refreshPositionAfterTeleport(getX(), getY(), getZ());
                world.spawnEntity(bolt);
            }
        } else if (used == 1) {
            for (LivingEntity pulled : world.getEntitiesByClass(LivingEntity.class,
                    getBoundingBox().expand(7.0), e -> e != owner && e.isAlive())) {
                Vec3d to = new Vec3d(getX() - pulled.getX(), getY() - pulled.getY(), getZ() - pulled.getZ());
                pulled.addVelocity(to.x * 0.25, 0.3 + to.y * 0.15, to.z * 0.25);
            }
        } else if (used == 2 && owner instanceof PlayerEntity player && player.getEntityWorld() == world) {
            player.requestTeleport(getX(), getY(), getZ());
        }
    }

    @Override
    protected void writeCustomData(WriteView view) {
        super.writeCustomData(view);
        view.putBoolean("Copy", copy);
        view.putBoolean("DealtDamage", dealtDamage);
        view.putInt("Loyalty", loyalty);
    }

    @Override
    protected void readCustomData(ReadView view) {
        super.readCustomData(view);
        copy = view.getBoolean("Copy", false);
        dealtDamage = view.getBoolean("DealtDamage", false);
        loyalty = view.getInt("Loyalty", 0);
    }
}
