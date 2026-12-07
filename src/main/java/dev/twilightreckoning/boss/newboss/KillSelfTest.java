package dev.twilightreckoning.boss.newboss;

import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.boss.lich.LichRework;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import twilightforest.entity.boss.Hydra;

/**
 * Headless check that kill-type damage (the kill command and the void) ends every boss, while in-fight protection
 * (the untouchable phases and the Hydra's health floor) still holds against ordinary hits. Only registered with
 * TR_SELFTEST=kill. Logs "KILLTEST" lines.
 */
public final class KillSelfTest {
    private static final String[] BOSSES = {
        "twilightforest:lich", "twilightforest:naga", "twilightforest:minoshroom", "twilightforest:hydra",
        "twilightforest:knight_phantom", "twilightforest:ur_ghast", "twilightforest:alpha_yeti", "twilightforest:snow_queen",
        "twilightreckoning:dread", "twilightreckoning:keeper", "twilightreckoning:thorn", "twilightreckoning:bog_brute"
    };
    private static final int SPACING = 40;

    private static int tick;
    private static boolean done;
    private static final List<LivingEntity> byCommand = new ArrayList<>();
    private static final List<LivingEntity> byVoid = new ArrayList<>();
    private static int fails;

    private KillSelfTest() {}

    private static void log(String s) {
        TwilightReckoning.LOG.info("KILLTEST {}", s);
    }

    private static void check(boolean ok, String what) {
        log((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    private static String name(Entity e) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString();
    }

    private static LivingEntity spawn(ServerLevel level, String id, int x, int z) {
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse(id));
        Entity e = type.create(level, EntitySpawnReason.COMMAND);
        if (!(e instanceof LivingEntity le)) {
            check(false, id + " could not be created");
            return null;
        }
        level.getChunk(x >> 4, z >> 4);
        level.setChunkForced(x >> 4, z >> 4, true);
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        le.snapTo(x + 0.5, y, z + 0.5, 0, 0);
        if (le instanceof Mob mob) {
            mob.finalizeSpawn(level, level.getCurrentDifficultyAt(new BlockPos(x, y, z)), EntitySpawnReason.COMMAND, null);
        }
        level.addFreshEntity(le);
        return le;
    }

    /** An ordinary huge hit during an untouchable phase must do nothing. */
    private static void probeUntouchable(ServerLevel level, LivingEntity boss) {
        float before = boss.getHealth();
        boss.addTag(LichRework.TAG_UNTOUCHABLE);
        boss.invulnerableTime = 0;
        boss.hurtServer(level, level.damageSources().generic(), 100000f);
        boss.removeTag(LichRework.TAG_UNTOUCHABLE);
        check(!boss.isDeadOrDying() && boss.getHealth() >= before - 0.01f,
                name(boss) + " untouchable phase holds: before=" + before + " after=" + boss.getHealth());
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        if (done) {
            return;
        }
        MinecraftServer server = event.getServer();
        ServerLevel level = server.getLevel(Level.OVERWORLD);
        if (level == null) {
            return;
        }
        tick++;
        if (tick == 60) {
            server.setDifficulty(Difficulty.HARD, true);
            BlockPos at = level.getRespawnData().pos();
            for (int i = 0; i < BOSSES.length; i++) {
                int x = at.getX() + (i - BOSSES.length / 2) * SPACING;
                LivingEntity a = spawn(level, BOSSES[i], x, at.getZ() - SPACING);
                LivingEntity b = spawn(level, BOSSES[i], x, at.getZ() + SPACING);
                if (a != null && b != null) {
                    byCommand.add(a);
                    byVoid.add(b);
                }
            }
            log("spawned " + byCommand.size() + " pairs");
        }
        if (tick == 120) {
            for (LivingEntity boss : byCommand) {
                probeUntouchable(level, boss);
                if (boss instanceof Hydra hydra) {
                    float floor = hydra.getMaxHealth() * 0.3f;
                    hydra.invulnerableTime = 0;
                    hydra.body.invulnerableTime = 0;
                    hydra.body.hurtServer(level, level.damageSources().generic(), 100000f);
                    check(!hydra.isDeadOrDying() && hydra.getHealth() >= floor - 0.5f && hydra.getHealth() < hydra.getMaxHealth(),
                            "hydra health floor holds: health=" + hydra.getHealth() + " floor=" + floor);
                }
            }
            for (LivingEntity boss : byCommand) {
                boss.invulnerableTime = 0;
                boss.kill(level);
                check(boss.isDeadOrDying(), name(boss) + " dies to the kill command: health=" + boss.getHealth());
            }
            for (LivingEntity boss : byVoid) {
                boss.invulnerableTime = 0;
                boss.hurtServer(level, level.damageSources().fellOutOfWorld(), Float.MAX_VALUE);
                check(boss.isDeadOrDying(), name(boss) + " dies to the void: health=" + boss.getHealth());
            }
        }
        if (tick == 200) {
            for (LivingEntity boss : byCommand) {
                check(boss.isDeadOrDying() || boss.isRemoved(), name(boss) + " still dead after 80 ticks: health=" + boss.getHealth());
            }
            log("END " + (fails == 0 ? "PASS" : "FAIL fails=" + fails));
            done = true;
            server.halt(false);
        }
    }
}
