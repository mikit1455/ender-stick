package com.enderstick;

import java.util.ArrayList;
import java.util.List;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.LivingEntity;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.Team;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Formatting;

/** Красная подсветка врагов на 30 секунд. */
public final class Highlights {
    private static final String TEAM = "enderstick_red";
    private record Marked(LivingEntity entity, ServerWorld world, long until) {}
    private static final List<Marked> MARKED = new ArrayList<>();

    private Highlights() {}

    public static void add(ServerWorld world, LivingEntity entity) {
        Scoreboard scoreboard = world.getServer().getScoreboard();
        Team team = scoreboard.getTeam(TEAM);
        if (team == null) team = scoreboard.addTeam(TEAM);
        team.setColor(Formatting.RED);
        if (entity.getScoreboardTeam() == null) {
            scoreboard.addScoreHolderToTeam(entity.getNameForScoreboard(), team);
        }
        entity.setGlowing(true);
        MARKED.add(new Marked(entity, world, world.getTime() + 600));
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> MARKED.removeIf(marked -> {
            boolean done = marked.entity().isRemoved() || marked.world().getTime() >= marked.until();
            if (done) {
                marked.entity().setGlowing(false);
                Scoreboard scoreboard = server.getScoreboard();
                String name = marked.entity().getNameForScoreboard();
                Team team = scoreboard.getScoreHolderTeam(name);
                if (team != null && team == scoreboard.getTeam(TEAM)) scoreboard.removeScoreHolderFromTeam(name, team);
            }
            return done;
        }));
    }
}
