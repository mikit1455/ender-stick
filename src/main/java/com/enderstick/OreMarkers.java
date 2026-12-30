package com.enderstick;

import java.util.ArrayList;
import java.util.List;

import com.enderstick.mixin.BlockDisplayAccessor;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

/** Подсветка руды: светящаяся копия блока, видна сквозь стены. */
public final class OreMarkers {
    private static final String TAG = "enderstick_marker";
    private record Marker(Entity entity, ServerWorld world, BlockPos pos, Block block, long until) {}
    private static final List<Marker> MARKERS = new ArrayList<>();

    private OreMarkers() {}

    public static void add(ServerWorld world, BlockPos pos) {
        add(world, pos, world.getBlockState(pos));
    }

    /** shown: каким блоком подсветить (сундуки подсвечиваются стеклом). */
    public static void add(ServerWorld world, BlockPos pos, BlockState shown) {
        DisplayEntity.BlockDisplayEntity display = EntityType.BLOCK_DISPLAY.create(world, SpawnReason.TRIGGERED);
        if (display == null) return;
        ((BlockDisplayAccessor) display).enderstick$setBlockState(shown);
        display.refreshPositionAfterTeleport(pos.getX(), pos.getY(), pos.getZ());
        display.setGlowing(true);
        display.addCommandTag(TAG);
        MARKERS.add(new Marker(display, world, pos, world.getBlockState(pos).getBlock(), world.getTime() + 600));
        world.spawnEntity(display);
    }

    public static void register() {
        // гаснет через 30 секунд или когда руду сломали
        ServerTickEvents.END_SERVER_TICK.register(server -> MARKERS.removeIf(marker -> {
            boolean done = marker.world().getTime() >= marker.until()
                    || !marker.world().getBlockState(marker.pos()).isOf(marker.block());
            if (done) marker.entity().discard();
            return done;
        }));
        // убрать метки, оставшиеся в мире после выхода из игры
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (entity.getCommandTags().contains(TAG)
                    && MARKERS.stream().noneMatch(marker -> marker.entity() == entity)) {
                MARKERS.add(new Marker(entity, world, entity.getBlockPos(),
                        world.getBlockState(entity.getBlockPos()).getBlock(), 0L));
            }
        });
    }
}
