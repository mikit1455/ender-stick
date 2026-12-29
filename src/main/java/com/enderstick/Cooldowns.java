package com.enderstick;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.entity.player.PlayerEntity;

/** Отдельная перезарядка для каждого режима. */
public final class Cooldowns {
    private static final Map<String, Long> READY = new HashMap<>();
    private static final Map<String, Long> FALL = new HashMap<>();
    private static final Map<String, Integer> JUMPS = new HashMap<>();
    private static final Map<String, Long> LAST_JUMP = new HashMap<>();

    private Cooldowns() {}

    private static String key(PlayerEntity player) {
        return player.getUuid() + ":" + player.getEntityWorld().isClient();
    }

    private static long now(PlayerEntity player) {
        return player.getEntityWorld().getTime();
    }

    /** Сколько тиков ещё ждать. */
    public static long left(PlayerEntity player, Mode mode) {
        long left = READY.getOrDefault(key(player) + mode, 0L) - now(player);
        return left > 6000 ? 0 : Math.max(0, left); // защита при смене мира
    }

    public static void start(PlayerEntity player, Mode mode, int ticks) {
        READY.put(key(player) + mode, now(player) + ticks);
    }

    /** Три прыжка подряд, потом перезарядка 10 секунд. */
    public static void jumped(PlayerEntity player) {
        String key = key(player);
        long time = now(player);
        int count = Math.abs(time - LAST_JUMP.getOrDefault(key, -1000L)) > 200 ? 1 : JUMPS.getOrDefault(key, 0) + 1;
        LAST_JUMP.put(key, time);
        FALL.put(player.getUuid().toString(), time + 200);
        if (count >= 3) {
            start(player, Mode.WIND, 200);
            count = 0;
        }
        JUMPS.put(key, count);
    }

    public static boolean isFallProtected(PlayerEntity player) {
        long left = FALL.getOrDefault(player.getUuid().toString(), 0L) - now(player);
        return left > 0 && left <= 200;
    }
}
