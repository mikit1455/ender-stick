package com.enderstick;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

/** Эндер кирка, топор и лопата: бур и способность на ПКМ. */
public class EnderToolItem extends Item implements Ability {
    private static boolean drilling; // чтобы бур не запускал сам себя
    private final String kind; // ORE, TREE или TREASURE

    public EnderToolItem(Settings settings, String kind) {
        super(settings);
        this.kind = kind;
    }

    @Override
    public ActionResult use(World world, PlayerEntity player, Hand hand) {
        ItemStack stack = player.getStackInHand(hand);
        if (player.isSneaking()) {
            int next = (stack.getOrDefault(EnderStick.DRILL, 0) + 1) % 3;
            stack.set(EnderStick.DRILL, next);
            if (!world.isClient()) player.sendMessage(Text.literal("Drill: " + (next + 1) + "x" + (next + 1)), true);
            return ActionResult.SUCCESS;
        }

        String id = kind;
        long left = Cooldowns.left(player, id);
        if (left > 0) {
            if (!world.isClient()) player.sendMessage(Text.literal(((left + 19) / 20) + "s"), true);
            return ActionResult.FAIL;
        }
        if (kind.equals("TREE")) {
            List<BlockPos> logs = findTree(world, player.getBlockPos());
            if (logs.isEmpty()) return ActionResult.PASS;
            Cooldowns.start(player, id, 200);
            if (player instanceof ServerPlayerEntity serverPlayer) {
                drilling = true;
                for (BlockPos pos : logs) {
                    if (stack.isEmpty()) break;
                    serverPlayer.interactionManager.tryBreakBlock(pos);
                }
                drilling = false;
            }
        } else {
            boolean treasure = kind.equals("TREASURE");
            List<BlockPos> ores = new ArrayList<>();
            BlockPos center = player.getBlockPos();
            for (BlockPos pos : BlockPos.iterate(center.add(-20, -16, -20), center.add(20, 16, 20))) {
                BlockState found = world.getBlockState(pos);
                boolean wanted = treasure
                        ? found.isOf(Blocks.CHEST) || found.isOf(Blocks.TRAPPED_CHEST) || found.isOf(Blocks.BARREL)
                        || found.isOf(Blocks.SPAWNER) || found.isOf(Blocks.SUSPICIOUS_SAND)
                        || found.isOf(Blocks.SUSPICIOUS_GRAVEL)
                        : found.isIn(ConventionalBlockTags.ORES);
                if (wanted) ores.add(pos.toImmutable());
            }
            if (ores.isEmpty()) {
                if (!world.isClient()) player.sendMessage(Text.literal(treasure ? "No treasure nearby" : "No ore nearby"), true);
                return ActionResult.FAIL;
            }
            Cooldowns.start(player, id, 1200);
            if (world instanceof ServerWorld serverWorld) {
                BlockPos chosen = ores.get(world.getRandom().nextInt(ores.size()));
                if (treasure) {
                    OreMarkers.add(serverWorld, chosen, Blocks.GLASS.getDefaultState());
                } else {
                    OreMarkers.add(serverWorld, chosen);
                }
            }
        }
        return ActionResult.SUCCESS;
    }

    /** Все брёвна, соединённые с теми, что рядом с игроком. */
    private static List<BlockPos> findTree(World world, BlockPos center) {
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> seen = new HashSet<>();
        List<BlockPos> logs = new ArrayList<>();
        for (BlockPos pos : BlockPos.iterate(center.add(-2, 0, -2), center.add(2, 2, 2))) {
            if (world.getBlockState(pos).isIn(BlockTags.LOGS) && seen.add(pos.toImmutable())) {
                queue.add(pos.toImmutable());
            }
        }
        while (!queue.isEmpty() && logs.size() < 128) {
            BlockPos pos = queue.poll();
            logs.add(pos);
            for (BlockPos near : BlockPos.iterate(pos.add(-1, 0, -1), pos.add(1, 1, 1))) {
                if (world.getBlockState(near).isIn(BlockTags.LOGS) && seen.add(near.toImmutable())) {
                    queue.add(near.toImmutable());
                }
            }
        }
        return logs;
    }

    @Override
    public boolean postMine(ItemStack stack, World world, BlockState state, BlockPos pos, LivingEntity miner) {
        if (world.isClient()) return true;
        int size = stack.getOrDefault(EnderStick.DRILL, 0) + 1;
        // в режиме бура прочность тратится вдвое быстрее
        stack.damage(size > 1 ? 2 : 1, miner, EquipmentSlot.MAINHAND);
        var tag = kind.equals("TREE") ? BlockTags.AXE_MINEABLE
                : kind.equals("TREASURE") ? BlockTags.SHOVEL_MINEABLE : BlockTags.PICKAXE_MINEABLE;
        if (drilling || size == 1 || !state.isIn(tag) || !(miner instanceof ServerPlayerEntity player)) return true;

        boolean flat = Math.abs(player.getPitch()) > 45.0f;
        Direction forward = player.getHorizontalFacing();
        Direction right = forward.rotateYClockwise();
        Direction second = flat ? forward : Direction.UP;
        int from = size == 3 ? -1 : 0;
        int to = 1;

        drilling = true;
        for (int a = from; a <= to; a++) {
            for (int b = from; b <= to; b++) {
                // 2x2 копает вправо и вниз от блока
                BlockPos other = pos.offset(right, a).offset(second, size == 2 && !flat ? -b : b);
                BlockState otherState = world.getBlockState(other);
                if (stack.isEmpty() || other.equals(pos) || !otherState.isIn(tag) || otherState.hasBlockEntity()
                        || otherState.getHardness(world, other) < 0) continue;
                player.interactionManager.tryBreakBlock(other);
            }
        }
        drilling = false;
        return true;
    }

    @Override
    public void postDamageEntity(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        stack.damage(2, attacker, EquipmentSlot.MAINHAND);
    }

    @Override
    public String abilityId(ItemStack stack) {
        return kind;
    }

    @Override
    public List<String> tooltip(ItemStack stack) {
        int size = stack.getOrDefault(EnderStick.DRILL, 0) + 1;
        String use = kind.equals("TREE") ? "Right Click: chop down tree"
                : kind.equals("ORE") ? "Right Click: highlight ore" : "Right Click: find treasure";
        return new ArrayList<>(List.of("Drill: " + size + "x" + size + " (Shift + Right Click)", use));
    }
}
