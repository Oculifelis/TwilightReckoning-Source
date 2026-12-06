package dev.twilightreckoning.boss.alphayeti;

import com.mojang.authlib.GameProfile;
import dev.twilightreckoning.TwilightReckoning;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import twilightforest.entity.boss.AlphaYeti;
import twilightforest.init.TFEntities;

/**
 * Headless run of the Alpha Yeti fight. Only registered with TR_SELFTEST=alpha_yeti. Logs "YETITEST" lines.
 * A FakePlayer ignores all damage, so the victim is a still pig with 200 health that the yeti is made to target.
 * Damage is checked by health: every tick the pig's lost health is compared with the health the fight goal says its
 * own marked hits took; anything beyond that counts as stray damage. The fake player only signs the probe hits.
 */
public final class AlphaYetiSelfTest {
    private static int tick;
    private static AlphaYeti boss;
    private static ServerPlayer player;
    private static net.minecraft.world.entity.animal.pig.Pig dummy;
    private static Vec3 lastGap;
    private static boolean done;
    private static double px;
    private static double pz;
    private static double py;
    private static double lastMarked;
    private static double realLoss;
    private static double strayLoss;
    private static int strayTicks;
    private static int slamsSeen;
    private static int jumpUntil = -1;
    private static boolean jumpUsed;
    private static int avalanchesSeen;
    private static int gapUntil = -1;
    private static Vec3 gapSpot;
    private static boolean tiredProbed;
    private static boolean roarProbed;

    private AlphaYetiSelfTest() {}

    private static void log(String s) {
        TwilightReckoning.LOG.info("YETITEST {}", s);
    }

    private static String stats() {
        return new java.util.TreeMap<>(AlphaYetiFightGoal.STATS).toString();
    }

    private static int stat(String k) {
        return AlphaYetiFightGoal.STATS.getOrDefault(k, 0);
    }

    private static String damage() {
        return String.format("realLoss=%.1f markedLoss=%.1f strayLoss=%.1f strayTicks=%d", realLoss, AlphaYetiFightGoal.markedLoss, strayLoss, strayTicks);
    }

    private static void clearLeftovers(ServerLevel level) {
        AABB box = new AABB(px - 96, py - 64, pz - 96, px + 96, py + 96, pz + 96);
        for (Entity e : level.getEntitiesOfClass(Entity.class, box)) {
            if (e == boss || e == dummy || e instanceof Player) {
                continue;
            }
            if (e instanceof Mob || e instanceof Projectile) {
                log("removed leftover " + e.getType().getDescriptionId());
                e.discard();
            }
        }
    }

    private static void probe(ServerLevel level, String what, boolean arrow) {
        float before = boss.getHealth();
        boss.invulnerableTime = 0;
        if (arrow) {
            AbstractArrow a = (AbstractArrow) EntityType.ARROW.create(level, EntitySpawnReason.COMMAND);
            a.snapTo(boss.getX(), boss.getY() + 2, boss.getZ(), 0, 0);
            boss.hurtServer(level, level.damageSources().arrow(a, player), 4.0f);
        } else {
            boss.hurtServer(level, level.damageSources().playerAttack(player), 4.0f);
        }
        log(what + ": before=" + before + " after=" + boss.getHealth() + " tired=" + boss.isTired());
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
            clearLeftovers(level);
            int fy = (int) py;
            // Stone floor with a wall ring at radius 10, so a charge can end in a wall.
            for (int dx = -12; dx <= 12; dx++) {
                for (int dz = -12; dz <= 12; dz++) {
                    boolean wall = Math.max(Math.abs(dx), Math.abs(dz)) >= 10;
                    level.setBlockAndUpdate(new BlockPos(at.getX() + dx, fy - 1, at.getZ() + dz), Blocks.STONE.defaultBlockState());
                    for (int dy = 0; dy < 9; dy++) {
                        level.setBlockAndUpdate(new BlockPos(at.getX() + dx, fy + dy, at.getZ() + dz),
                                wall && dy < 7 ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.AIR.defaultBlockState());
                    }
                }
            }
            boss = TFEntities.ALPHA_YETI.get().create(level, EntitySpawnReason.COMMAND);
            boss.snapTo(px - 5, py, pz, 0, 0);
            boss.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.COMMAND, null);
            level.addFreshEntity(boss);
            player = FakePlayerFactory.get(level, new GameProfile(UUID.nameUUIDFromBytes(new byte[] {17}), "tryeti"));
            dummy = (net.minecraft.world.entity.animal.pig.Pig) EntityType.PIG.create(level, EntitySpawnReason.COMMAND);
            dummy.setNoAi(true);
            dummy.setPersistenceRequired();
            dummy.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);
            dummy.snapTo(px + 5, py, pz, 0, 0);
            level.addFreshEntity(dummy);
            dummy.setHealth(dummy.getMaxHealth());
            log("spawned alpha yeti y=" + py + " health=" + boss.getHealth() + " size=" + boss.getBbWidth() + "x" + boss.getBbHeight());
        }
        if (boss == null) {
            return;
        }
        int t = tick - 60;
        if (t == 20) {
            clearLeftovers(level);
        }
        if (dummy != null && !boss.isDeadOrDying()) {
            // Health check first: what was lost since last tick, against what the goal's marked hits took.
            float loss = dummy.getMaxHealth() - dummy.getHealth();
            double marked = AlphaYetiFightGoal.markedLoss - lastMarked;
            lastMarked = AlphaYetiFightGoal.markedLoss;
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
            if (!dummy.isAlive()) {
                log("dummy died t=" + t);
            }
            dummy.setHealth(dummy.getMaxHealth());
            dummy.removeAllEffects();
            dummy.invulnerableTime = 0;
            dummy.hurtTime = 0;
            dummy.resetFallDistance();
            dummy.setDeltaMovement(Vec3.ZERO);

            // Hop over the first slam ring.
            int slams = stat("slam");
            if (slams > slamsSeen) {
                slamsSeen = slams;
                if (!jumpUsed) {
                    jumpUsed = true;
                    jumpUntil = t + 20;
                    log("jumping the slam ring");
                }
            }
            // Stand in the gap for the first avalanche; stay put for the rest.
            // The goal picks the gap on the first warning tick; follow the first one only.
            if (AlphaYetiFightGoal.gapBase != null && AlphaYetiFightGoal.gapBase != lastGap) {
                lastGap = AlphaYetiFightGoal.gapBase;
                avalanchesSeen++;
                if (avalanchesSeen == 1) {
                    Vec3 base = AlphaYetiFightGoal.gapBase;
                    Vec3 d = AlphaYetiFightGoal.gapDir;
                    Vec3 here = new Vec3(px + 5, py, pz);
                    double along = here.subtract(base).multiply(1, 0, 1).dot(d);
                    gapSpot = base.add(d.scale(along));
                    gapUntil = t + 110;
                    log("moving into the avalanche gap at " + gapSpot);
                }
            }
            if (t <= gapUntil && gapSpot != null) {
                dummy.snapTo(gapSpot.x, py, gapSpot.z, 0, 0);
            } else {
                dummy.snapTo(px + 5, py + (t <= jumpUntil ? 1.0 : 0), pz, 0, 0);
            }
            try {
                java.lang.reflect.Field f = Mob.class.getDeclaredField("target");
                f.setAccessible(true);
                f.set(boss, dummy);
            } catch (ReflectiveOperationException e) {
                boss.setTarget(dummy);
            }
        }
        if (t == 100) {
            log("diag goals=" + boss.goalSelector.getAvailableGoals().stream().map(w -> w.getGoal().getClass().getSimpleName() + (w.isRunning() ? "*" : "")).toList() + " target=" + boss.getTarget());
            probe(level, "arrow before any melee hit", true);
        }
        if (!tiredProbed && boss.isTired()) {
            tiredProbed = true;
            probe(level, "arrow while tired", true);
        }
        if (t == 1400) {
            log("phase1 stats=" + stats() + " " + damage() + " health=" + boss.getHealth());
            boss.setHealth(boss.getMaxHealth() * 0.6f);
        }
        if (t == 2800) {
            log("phase2 stats=" + stats() + " " + damage() + " health=" + boss.getHealth());
            boss.setHealth(boss.getMaxHealth() * 0.3f);
        }
        if (t == 4400) {
            log("phase3 stats=" + stats() + " " + damage() + " health=" + boss.getHealth());
            boss.setHealth(boss.getMaxHealth() * 0.2f);
        }
        if (t > 4400 && !roarProbed && boss.entityTags().contains(AlphaYetiRework.TAG_UNTOUCHABLE)) {
            roarProbed = true;
            probe(level, "hit while roaring", false);
        }
        if (t == 6000) {
            probe(level, "player hit", false);
            log("END stats=" + stats() + " " + damage() + " whiteout=" + boss.entityTags().contains(AlphaYetiRework.TAG_WHITEOUT)
                    + " alive=" + boss.isAlive() + " goals=" + boss.goalSelector.getAvailableGoals().stream().map(w -> w.getGoal().getClass().getSimpleName()).toList());
            done = true;
            server.halt(false);
        }
    }
}
