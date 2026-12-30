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

    private static final Map<String, Integer> TOTAL = new HashMap<>();

    private static long raw(PlayerEntity player, String id) {
        long left = READY.getOrDefault(key(player) + id, 0L) - now(player);
        return left > 12000 ? 0 : Math.max(0, left); // защита при смене мира
    }

    /** Сколько тиков ещё ждать, с учётом паузы после смены режима. */
    public static long left(PlayerEntity player, String id) {
        return Math.max(raw(player, id), raw(player, "LOCK"));
    }

    /** Доля оставшейся перезарядки от 0 до 1, для полоски на предмете. */
    public static float progress(PlayerEntity player, String id) {
        String used = raw(player, id) >= raw(player, "LOCK") ? id : "LOCK";
        int total = TOTAL.getOrDefault(key(player) + used, 0);
        return total <= 0 ? 0.0f : Math.min(1.0f, raw(player, used) / (float) total);
    }

    public static void start(PlayerEntity player, String id, int ticks) {
        READY.put(key(player) + id, now(player) + ticks);
        TOTAL.put(key(player) + id, ticks);
    }

    /** Три прыжка подряд, потом перезарядка 10 секунд. */
    public static void jumped(PlayerEntity player) {
        String key = key(player);
        long time = now(player);
        int count = Math.abs(time - LAST_JUMP.getOrDefault(key, -1000L)) > 200 ? 1 : JUMPS.getOrDefault(key, 0) + 1;
        LAST_JUMP.put(key, time);
        FALL.put(player.getUuid().toString(), time + 200);
        if (count >= 3) {
            start(player, Mode.WIND.name(), 200);
            count = 0;
        }
        JUMPS.put(key, count);
    }

    public static void protectFall(PlayerEntity player, int ticks) {
        FALL.put(player.getUuid().toString(), now(player) + ticks);
    }

    public static boolean isFallProtected(PlayerEntity player) {
        long left = FALL.getOrDefault(player.getUuid().toString(), 0L) - now(player);
        return left > 0 && left <= 200;
    }
}
