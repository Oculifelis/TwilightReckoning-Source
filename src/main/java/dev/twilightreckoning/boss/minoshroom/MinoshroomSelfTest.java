package dev.twilightreckoning.boss.minoshroom;

import com.mojang.authlib.GameProfile;
import dev.twilightreckoning.TwilightReckoning;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import twilightforest.entity.boss.Minoshroom;
import twilightforest.init.TFEntities;

/** Headless run of the Minoshroom fight. Only registered with TR_SELFTEST=minoshroom. Logs "MINOTEST" lines. */
public final class MinoshroomSelfTest {
    private static int tick;
    private static Minoshroom boss;
    private static ServerPlayer player;
    private static boolean done;
    private static double px;
    private static double pz;
    private static double py;
    private static int jumpUntil = -1;
    private static boolean jumpUsed;
    private static int sweepsSeen;

    private MinoshroomSelfTest() {}

    private static void log(String s) {
        TwilightReckoning.LOG.info("MINOTEST {}", s);
    }

    private static String stats() {
        return MinoshroomFightGoal.STATS.toString();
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
            level.getChunk(at);
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    level.setChunkForced((at.getX() >> 4) + dx, (at.getZ() >> 4) + dz, true);
                }
            }
            py = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ());
            px = at.getX() + 0.5;
            pz = at.getZ() + 0.5;
            int fy = (int) py;
            // Stone floor with a wall ring at radius 12, so a charge can end in a wall.
            for (int dx = -14; dx <= 14; dx++) {
                for (int dz = -14; dz <= 14; dz++) {
                    boolean wall = Math.max(Math.abs(dx), Math.abs(dz)) >= 12;
                    level.setBlockAndUpdate(new BlockPos(at.getX() + dx, fy - 1, at.getZ() + dz), Blocks.STONE.defaultBlockState());
                    for (int dy = 0; dy < 8; dy++) {
                        level.setBlockAndUpdate(new BlockPos(at.getX() + dx, fy + dy, at.getZ() + dz),
                                wall && dy < 5 ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.AIR.defaultBlockState());
                    }
                }
            }
            boss = TFEntities.MINOSHROOM.get().create(level, EntitySpawnReason.COMMAND);
            boss.snapTo(px - 4, py, pz, 0, 0);
            boss.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.COMMAND, null);
            level.addFreshEntity(boss);
            player = FakePlayerFactory.get(level, new GameProfile(UUID.nameUUIDFromBytes(new byte[] {11}), "trmino"));
            log("spawned minoshroom y=" + py + " health=" + boss.getHealth() + " axe=" + boss.getMainHandItem());
        }
        if (boss == null) {
            return;
        }
        int t = tick - 60;
        if (player != null && !boss.isDeadOrDying()) {
            player.setHealth(player.getMaxHealth());
            player.getAbilities().invulnerable = false;
            player.setInvulnerable(false);
            // Once in phase 2, hop over the first sweep to check it can be jumped.
            int sweeps = MinoshroomFightGoal.STATS.getOrDefault("sweep", 0);
            if (sweeps > sweepsSeen) {
                sweepsSeen = sweeps;
                if (!jumpUsed) {
                    jumpUsed = true;
                    jumpUntil = t + 8;
                }
            }
            player.snapTo(px + 8, py + (t <= jumpUntil ? 1.0 : 0), pz, 0, 0);
            try {
                java.lang.reflect.Field f = net.minecraft.world.entity.Mob.class.getDeclaredField("target");
                f.setAccessible(true);
                f.set(boss, player);
            } catch (ReflectiveOperationException e) {
                boss.setTarget(player);
            }
        }
        if (t == 100) {
            log("diag goals=" + boss.goalSelector.getAvailableGoals().stream().map(w -> w.getGoal().getClass().getSimpleName() + (w.isRunning() ? "*" : "")).toList() + " target=" + boss.getTarget());
        }
        if (t == 1400) {
            log("phase1 stats=" + stats() + " boss=" + boss.position() + " health=" + boss.getHealth() + " lastDmg=" + boss.getLastDamageSource());
            boss.setHealth(boss.getMaxHealth() * 0.45f);
        }
        if (t == 3000) {
            log("phase2 stats=" + stats() + " health=" + boss.getHealth());
            boss.setHealth(boss.getMaxHealth() * 0.2f);
        }
        if (t > 3000 && t < 3100 && boss.entityTags().contains(MinoshroomRework.TAG_UNTOUCHABLE) && !boss.entityTags().contains("tr_test_probe")) {
            boss.addTag("tr_test_probe");
            float before = boss.getHealth();
            boss.invulnerableTime = 0;
            boss.hurtServer(level, level.damageSources().playerAttack(player), 4.0f);
            log("hit while breaking: before=" + before + " after=" + boss.getHealth());
        }
        if (t == 4600) {
            float before = boss.getHealth();
            boss.invulnerableTime = 0;
            boss.hurtServer(level, level.damageSources().playerAttack(player), 4.0f);
            log("player hit: before=" + before + " after=" + boss.getHealth());
            log("END stats=" + stats() + " broken=" + boss.entityTags().contains(MinoshroomRework.TAG_BROKEN)
                    + " offhand=" + boss.getOffhandItem() + " alive=" + boss.isAlive());
            done = true;
            server.halt(false);
        }
    }
}
