package dev.twilightreckoning.boss.thorn;

import com.mojang.authlib.GameProfile;
import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.boss.newboss.TRNewBosses;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Headless run of the Thorn fight. Only registered with TR_SELFTEST=thorn. Logs "THORNTEST" lines.
 * A still pig with 200 health is the target; its health loss is checked against what the marked hits say they took.
 * In the slash dance the pig steps into the safe gap on every other lane, so both a dodge and a hit are seen.
 * Ends by removing Thorn and checking its walls went away.
 */
public final class ThornSelfTest {
    private static int tick;
    private static ThornEntity boss;
    private static ServerPlayer player;
    private static Pig dummy;
    private static boolean done;
    private static double px;
    private static double py;
    private static double pz;
    private static double lastMarked;
    private static double realLoss;
    private static double strayLoss;
    private static int strayTicks;
    private static Vec3 stand;
    private static int seenLane;
    private static int gapSteps;
    private static double minHover = 99;
    private static double maxHover = -99;

    private ThornSelfTest() {}

    private static void log(String s) {
        TwilightReckoning.LOG.info("THORNTEST {}", s);
    }

    private static String stats() {
        return ThornFightGoal.STATS.toString();
    }

    private static String damage() {
        return String.format("realLoss=%.1f markedLoss=%.1f strayLoss=%.1f strayTicks=%d", realLoss, ThornFightGoal.STATS.markedLoss, strayLoss, strayTicks);
    }

    private static void probe(ServerLevel level, String what) {
        float before = boss.getHealth();
        boss.invulnerableTime = 0;
        boss.hurtServer(level, level.damageSources().playerAttack(player), 4.0f);
        log(what + ": before=" + before + " after=" + boss.getHealth());
    }

    private static void buildArena(ServerLevel level, BlockPos at, int fy) {
        for (int dx = -14; dx <= 14; dx++) {
            for (int dz = -14; dz <= 14; dz++) {
                level.setBlockAndUpdate(new BlockPos(at.getX() + dx, fy - 1, at.getZ() + dz), Blocks.STONE.defaultBlockState());
                boolean ring = Math.max(Math.abs(dx), Math.abs(dz)) >= 12;
                for (int dy = 0; dy < 9; dy++) {
                    level.setBlockAndUpdate(new BlockPos(at.getX() + dx, fy + dy, at.getZ() + dz),
                            ring && dy < 5 ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.AIR.defaultBlockState());
                }
            }
        }
    }

    /** Non-air blocks inside the ring wall, above the floor: Thorn's walls and brambles, if any. */
    private static int arenaClutter(ServerLevel level) {
        int n = 0;
        for (int dx = -11; dx <= 11; dx++) {
            for (int dz = -11; dz <= 11; dz++) {
                for (int dy = 0; dy < 6; dy++) {
                    if (!level.getBlockState(BlockPos.containing(px + dx, py + dy, pz + dz)).isAir()) {
                        n++;
                    }
                }
            }
        }
        return n;
    }

    private static double clamp(double v, double c) {
        return Math.max(c - 10.5, Math.min(c + 10.5, v));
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
            AABB box = new AABB(px - 64, py - 32, pz - 64, px + 64, py + 64, pz + 64);
            for (Entity e : level.getEntitiesOfClass(Entity.class, box)) {
                if (!(e instanceof Player) && (e instanceof Mob || e instanceof Projectile || e instanceof ItemEntity)) {
                    e.discard();
                }
            }
            buildArena(level, at, (int) py);
            boss = TRNewBosses.THORN.create(level, EntitySpawnReason.COMMAND);
            boss.snapTo(px, py + 0.4, pz, 0, 0);
            boss.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.COMMAND, null);
            boss.setHome(new Vec3(px, py, pz));
            level.addFreshEntity(boss);
            player = FakePlayerFactory.get(level, new GameProfile(UUID.nameUUIDFromBytes(new byte[] {24}), "trthorn"));
            dummy = (Pig) EntityType.PIG.create(level, EntitySpawnReason.COMMAND);
            dummy.setNoAi(true);
            dummy.setPersistenceRequired();
            dummy.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);
            stand = new Vec3(px + 6, py, pz + 6);
            dummy.snapTo(stand.x, py, stand.z, 0, 0);
            level.addFreshEntity(dummy);
            dummy.setHealth(dummy.getMaxHealth());
            log("spawned thorn y=" + py + " health=" + boss.getHealth() + "/" + boss.getMaxHealth() + " size=" + boss.getBbWidth() + "x" + boss.getBbHeight()
                    + " clutter=" + arenaClutter(level));
        }
        if (boss == null) {
            return;
        }
        int t = tick - 60;
        if (boss.isAlive() && dummy != null) {
            float loss = dummy.getMaxHealth() - dummy.getHealth();
            double marked = ThornFightGoal.STATS.markedLoss - lastMarked;
            lastMarked = ThornFightGoal.STATS.markedLoss;
            if (t > 1 && loss > 0) {
                realLoss += loss;
                if (loss > marked + 0.01) {
                    strayLoss += loss - marked;
                    strayTicks++;
                    if (strayTicks <= 5) {
                        log("stray damage t=" + t + " loss=" + loss + " marked=" + marked + " last=" + dummy.getLastDamageSource());
                    }
                }
            }
            dummy.setHealth(dummy.getMaxHealth());
            dummy.removeAllEffects();
            dummy.invulnerableTime = 0;
            dummy.hurtTime = 0;
            dummy.resetFallDistance();
            dummy.setDeltaMovement(Vec3.ZERO);
            // In the dance, step into the gap on odd lanes (only if that spot is open floor).
            int lane = ThornFightGoal.danceLaneNo;
            Vec3 gap = ThornFightGoal.danceGap;
            if (lane != seenLane && gap != null) {
                seenLane = lane;
                if (lane % 2 == 1) {
                    Vec3 g = new Vec3(clamp(gap.x, px), py, clamp(gap.z, pz));
                    BlockPos gp = BlockPos.containing(g);
                    if (level.getBlockState(gp).isAir() && level.getBlockState(gp.above()).isAir()) {
                        stand = g;
                        gapSteps++;
                    }
                }
            }
            dummy.snapTo(stand.x, py, stand.z, dummy.getYRot(), dummy.getXRot());
            try {
                java.lang.reflect.Field f = Mob.class.getDeclaredField("target");
                f.setAccessible(true);
                f.set(boss, dummy);
            } catch (ReflectiveOperationException e) {
                boss.setTarget(dummy);
            }
            double hover = boss.getY() - py;
            if (t > 40) {
                minHover = Math.min(minHover, hover);
                maxHover = Math.max(maxHover, hover);
            }
        }
        if (t == 100) {
            log("diag goals=" + boss.goalSelector.getAvailableGoals().stream().map(w -> w.getGoal().getClass().getSimpleName() + (w.isRunning() ? "*" : "")).toList() + " target=" + boss.getTarget());
        }
        if (t == 700) {
            log("phase1 stats=" + stats() + " " + damage() + String.format(" hover=%.2f..%.2f", minHover, maxHover));
            boss.setHealth(boss.getMaxHealth() * 0.55f);
        }
        if (t == 1400) {
            log("walls stats=" + stats() + " " + damage() + " changed=" + boss.changedCount() + " clutter=" + arenaClutter(level));
            probe(level, "player hit");
            boss.setHealth(boss.getMaxHealth() * 0.2f);
        }
        if (t == 2200) {
            log("dance stats=" + stats() + " " + damage() + " gapSteps=" + gapSteps + " lanesSeen=" + ThornFightGoal.danceLaneNo);
            int before = arenaClutter(level);
            boss.discard();
            log("removed clutterBefore=" + before + " clutterAfter=" + arenaClutter(level));
        }
        if (t == 2220) {
            log("END stats=" + stats() + " " + damage() + String.format(" hover=%.2f..%.2f", minHover, maxHover));
            done = true;
            server.halt(false);
        }
    }
}
