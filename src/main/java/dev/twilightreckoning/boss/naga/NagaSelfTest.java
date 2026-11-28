package dev.twilightreckoning.boss.naga;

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
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import twilightforest.entity.boss.Naga;
import twilightforest.init.TFEntities;

/** Headless run of the Naga fight. Only registered with TR_SELFTEST=naga. Logs "NAGATEST" lines. */
public final class NagaSelfTest {
    private static int tick;
    private static Naga naga;
    private static ServerPlayer player;
    private static boolean done;
    private static double px;
    private static double pz;
    private static double py;

    private NagaSelfTest() {}

    private static void log(String s) {
        TwilightReckoning.LOG.info("NAGATEST {}", s);
    }

    private static String stats() {
        return NagaFightGoal.STATS.toString();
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
            for (int dx = -14; dx <= 14; dx++) {
                for (int dz = -14; dz <= 14; dz++) {
                    level.setBlockAndUpdate(new BlockPos(at.getX() + dx, fy - 1, at.getZ() + dz), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
                    for (int dy = 0; dy < 8; dy++) {
                        level.setBlockAndUpdate(new BlockPos(at.getX() + dx, fy + dy, at.getZ() + dz), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                    }
                }
            }
            naga = TFEntities.NAGA.get().create(level, EntitySpawnReason.COMMAND);
            naga.snapTo(px - 10, py, pz, 0, 0);
            naga.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.COMMAND, null);
            level.addFreshEntity(naga);
            player = FakePlayerFactory.get(level, new GameProfile(UUID.nameUUIDFromBytes(new byte[] {9}), "trnaga"));
            log("spawned naga y=" + py + " health=" + naga.getHealth());
        }
        if (naga == null) {
            return;
        }
        int t = tick - 60;
        if (player != null && !naga.isDeadOrDying()) {
            player.setHealth(player.getMaxHealth());
            player.getAbilities().invulnerable = false;
            player.setInvulnerable(false);
            player.snapTo(px, py, pz, 0, 0);
            // FakePlayer is invulnerable, so Mob.canAttack refuses it; force the field.
            try {
                java.lang.reflect.Field f = net.minecraft.world.entity.Mob.class.getDeclaredField("target");
                f.setAccessible(true);
                f.set(naga, player);
            } catch (ReflectiveOperationException e) {
                naga.setTarget(player);
            }
            if (naga.getTarget() == null && tick % 200 == 0) {
                log("settarget rejected diff=" + level.getDifficulty() + " inv=" + player.isInvulnerable() + " abil=" + player.getAbilities().invulnerable + " alive=" + player.isAlive() + " removed=" + player.isRemoved() + " creative=" + player.isCreative() + " spec=" + player.isSpectator() + " canAttack=" + naga.canAttack(player) + " lvl=" + (player.level() == level) + " hp=" + player.getHealth());
            }
        }
        if (t == 100 || t == 101 || t == 300) {
            log("diag2 target=" + naga.getTarget() + " noAi=" + naga.isNoAi() + " dim=" + naga.level().dimension() + " health=" + naga.getHealth() + " dmg=" + naga.getLastDamageSource() + " canUse=" + naga.goalSelector.getAvailableGoals().stream().filter(w -> w.getGoal() instanceof NagaFightGoal).map(w -> w.getGoal().canUse() + "/prio" + w.getPriority()).toList());
        }
        if (t == 100) {
            log("diag goals=" + naga.goalSelector.getAvailableGoals().stream().map(w -> w.getGoal().getClass().getSimpleName() + (w.isRunning() ? "*" : "")).toList());
        }
        if (t == 700 || t == 1400) {
            log("t=" + t + " stats=" + stats() + " naga=" + naga.position() + " health=" + naga.getHealth());
        }
        if (t == 1400) {
            naga.setHealth(naga.getMaxHealth() * 0.2f);
        }
        if (t == 2100) {
            float before = naga.getHealth();
            naga.invulnerableTime = 0;
            naga.hurtServer(level, level.damageSources().playerAttack(player), 4.0f);
            log("player hit: before=" + before + " after=" + naga.getHealth());
            log("END stats=" + stats() + " shed=" + naga.entityTags().contains(NagaRework.TAG_SHED) + " alive=" + naga.isAlive());
            done = true;
            server.halt(false);
        }
    }
}
