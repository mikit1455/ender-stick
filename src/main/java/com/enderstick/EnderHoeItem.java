package com.enderstick;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CropBlock;
import net.minecraft.block.Fertilizable;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** Мотыга: вспашка и сбор урожая по площади, а ещё ускорение роста. */
public class EnderHoeItem extends Item implements Ability {
    public static final String[] MODES = {"3x3", "5x5", "7x7"};

    public EnderHoeItem(Settings settings) {
        super(settings);
    }

    @Override
    public ActionResult useOnBlock(ItemUsageContext context) {
        PlayerEntity player = context.getPlayer();
        if (player == null || player.isSneaking()) return ActionResult.PASS;
        World world = context.getWorld();
        BlockPos center = context.getBlockPos();
        ItemStack stack = context.getStack();
        int radius = Ability.selected(stack, MODES.length) + 1;
        int done = 0;
        for (BlockPos pos : BlockPos.iterate(center.add(-radius, 0, -radius), center.add(radius, 0, radius))) {
            BlockState state = world.getBlockState(pos);
            if (state.getBlock() instanceof CropBlock crop && crop.isMature(state)) {
                // собрать и посадить заново
                if (!world.isClient()) {
                    Block.dropStacks(state, world, pos);
                    world.setBlockState(pos, crop.getDefaultState());
                }
                done++;
            } else if ((state.isOf(Blocks.DIRT) || state.isOf(Blocks.GRASS_BLOCK) || state.isOf(Blocks.DIRT_PATH))
                    && world.getBlockState(pos.up()).isAir()) {
                if (!world.isClient()) world.setBlockState(pos, Blocks.FARMLAND.getDefaultState());
                done++;
            }
        }
        if (done == 0) return ActionResult.PASS;
        stack.damage(1, player, context.getHand() == Hand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
        return ActionResult.SUCCESS;
    }

    @Override
    public ActionResult use(World world, PlayerEntity player, Hand hand) {
        ItemStack stack = player.getStackInHand(hand);
        if (player.isSneaking()) {
            Ability.cycle(world, player, stack, MODES);
            return ActionResult.SUCCESS;
        }
        if (!Ability.ready(world, player, "HOE")) return ActionResult.FAIL;
        Cooldowns.start(player, "HOE", 600);
        if (world instanceof ServerWorld serverWorld) {
            BlockPos center = player.getBlockPos();
            for (BlockPos pos : BlockPos.iterate(center.add(-5, -2, -5), center.add(5, 2, 5))) {
                BlockState state = world.getBlockState(pos);
                if (state.isOf(Blocks.GRASS_BLOCK) || !(state.getBlock() instanceof Fertilizable plant)
                        || !plant.isFertilizable(world, pos, state)) continue;
                plant.grow(serverWorld, serverWorld.getRandom(), pos, state);
                serverWorld.spawnParticles(ParticleTypes.HAPPY_VILLAGER,
                        pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 5, 0.3, 0.3, 0.3, 0.0);
            }
        }
        return ActionResult.SUCCESS;
    }

    @Override
    public String abilityId(ItemStack stack) {
        return "HOE";
    }

    @Override
    public List<String> tooltip(ItemStack stack) {
        List<String> lines = Ability.modes(stack, MODES, "Right Click in air: grow plants (30s)");
        lines.add("Right Click on ground: till and harvest");
        return lines;
    }
}
