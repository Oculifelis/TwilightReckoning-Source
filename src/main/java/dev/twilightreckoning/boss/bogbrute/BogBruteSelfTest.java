package dev.twilightreckoning.boss.bogbrute;

import com.mojang.authlib.GameProfile;
import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.boss.newboss.TRNewBosses;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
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
 * Headless run of the bog brute fight. Only registered with TR_SELFTEST=bog_brute. Logs "BRUTETEST" lines.
 * A still pig with 200 health is the target. Its health loss is split into marked hits, hits from helpers, burning
 * after a fire jet, and anything else (stray). The number of helpers alive is checked every tick against the cap.
 * After the belly bursts the pig stands on a vent so the swarms follow it into the jets.
 */
public final class BogBruteSelfTest {
    private static int tick;
    private static BogBruteEntity boss;
    private static ServerPlayer player;
    private static Pig dummy;
    private static boolean done;
    private static double px;
    private static double py;
    private static double pz;
    private static double lastMarked;
    private static double realLoss;
    private static double strayLoss;
    private static double helperLoss;
    private static double burnLoss;
    private static int strayTicks;
    private static int maxHelpers;
    private static int maxSwarms;
    private static boolean burstProbed;

    private BogBruteSelfTest() {}

    private static void log(String s) {
        TwilightReckoning.LOG.info("BRUTETEST {}", s);
    }

    private static String stats() {
        return BogBruteFightGoal.STATS.toString();
    }

    private static String damage() {
        return String.format("realLoss=%.1f markedLoss=%.1f helperLoss=%.1f burnLoss=%.1f strayLoss=%.1f strayTicks=%d maxHelpers=%d maxSwarms=%d",
                realLoss, BogBruteFightGoal.STATS.markedLoss, helperLoss, burnLoss, strayLoss, strayTicks, maxHelpers, maxSwarms);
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
                level.setBlockAndUpdate(new BlockPos(at.getX() + dx, fy - 1, at.getZ() + dz), Blocks.MUD.defaultBlockState());
                boolean ring = Math.max(Math.abs(dx), Math.abs(dz)) >= 12;
                for (int dy = 0; dy < 9; dy++) {
                    level.setBlockAndUpdate(new BlockPos(at.getX() + dx, fy + dy, at.getZ() + dz),
                            ring && dy < 5 ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.AIR.defaultBlockState());
                }
            }
        }
    }

    private static int helpersAlive(ServerLevel level) {
        return level.getEntitiesOfClass(Mob.class, new AABB(px - 40, py - 20, pz - 40, px + 40, py + 20, pz + 40),
                m -> m.isAlive() && m.entityTags().contains(BogBruteEntity.TAG_HELPER)).size();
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
            boss = TRNewBosses.BOG_BRUTE.create(level, EntitySpawnReason.COMMAND);
            boss.snapTo(px - 6, py, pz, 0, 0);
            boss.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.COMMAND, null);
            boss.setHome(new Vec3(px, py, pz));
            level.addFreshEntity(boss);
            player = FakePlayerFactory.get(level, new GameProfile(UUID.nameUUIDFromBytes(new byte[] {25}), "trbrute"));
            dummy = (Pig) EntityType.PIG.create(level, EntitySpawnReason.COMMAND);
            dummy.setNoAi(true);
            dummy.setPersistenceRequired();
            dummy.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);
            dummy.snapTo(px + 6, py, pz, 0, 0);
            level.addFreshEntity(dummy);
            dummy.setHealth(dummy.getMaxHealth());
            log("spawned bog brute y=" + py + " health=" + boss.getHealth() + "/" + boss.getMaxHealth() + " size=" + boss.getBbWidth() + "x" + boss.getBbHeight());
        }
        if (boss == null) {
            return;
        }
        int t = tick - 60;
        if (boss.isAlive() && dummy != null) {
            float loss = dummy.getMaxHealth() - dummy.getHealth();
            double marked = BogBruteFightGoal.STATS.markedLoss - lastMarked;
            lastMarked = BogBruteFightGoal.STATS.markedLoss;
            if (t > 1 && loss > 0) {
                realLoss += loss;
                if (loss > marked + 0.01) {
                    double extra = loss - marked;
                    DamageSource src = dummy.getLastDamageSource();
                    Entity by = src == null ? null : src.getEntity();
                    if (by != null && by.entityTags().contains(BogBruteEntity.TAG_HELPER)) {
                        helperLoss += extra;
                    } else if (src != null && src.is(DamageTypeTags.IS_FIRE)) {
                        burnLoss += extra;
                    } else {
                        strayLoss += extra;
                        strayTicks++;
                        if (strayTicks <= 5) {
                            log("stray damage t=" + t + " loss=" + loss + " marked=" + marked + " last=" + src);
                        }
                    }
                }
            }
            dummy.setHealth(dummy.getMaxHealth());
            dummy.removeAllEffects();
            dummy.invulnerableTime = 0;
            dummy.hurtTime = 0;
            dummy.resetFallDistance();
            dummy.setDeltaMovement(Vec3.ZERO);
            // After the burst, stand on the first vent so the swarms follow it into the jets.
            Vec3 stand = t >= 900 && t < 1500
                    ? new Vec3(px + Math.cos(Math.PI / 4) * 8, py, pz + Math.sin(Math.PI / 4) * 8)
                    : new Vec3(px + 6, py, pz);
            dummy.snapTo(stand.x, py, stand.z, dummy.getYRot(), dummy.getXRot());
            try {
                java.lang.reflect.Field f = Mob.class.getDeclaredField("target");
                f.setAccessible(true);
                f.set(boss, dummy);
            } catch (ReflectiveOperationException e) {
                boss.setTarget(dummy);
            }
            maxHelpers = Math.max(maxHelpers, helpersAlive(level));
            maxSwarms = Math.max(maxSwarms, BogBruteFightGoal.liveSwarms);
        }
        if (t == 100) {
            log("diag goals=" + boss.goalSelector.getAvailableGoals().stream().map(w -> w.getGoal().getClass().getSimpleName() + (w.isRunning() ? "*" : "")).toList() + " target=" + boss.getTarget());
        }
        if (t == 700) {
            log("phase1 stats=" + stats() + " " + damage() + " helpersNow=" + helpersAlive(level));
            boss.setHealth(boss.getMaxHealth() * 0.45f);
        }
        if (t > 700 && !burstProbed && boss.entityTags().contains("tr_untouchable")) {
            burstProbed = true;
            probe(level, "hit while bursting");
        }
        if (t == 1500) {
            log("swarm stats=" + stats() + " " + damage() + " swarmsNow=" + BogBruteFightGoal.liveSwarms);
            probe(level, "player hit");
            boss.setHealth(boss.getMaxHealth() * 0.25f);
        }
        if (t == 2200) {
            log("torn stats=" + stats() + " " + damage() + " helpersNow=" + helpersAlive(level));
            boss.discard();
        }
        if (t == 2205) {
            log("removed helpersLeft=" + helpersAlive(level) + " swarmsLeft=" + BogBruteFightGoal.liveSwarms);
        }
        if (t == 2220) {
            log("END stats=" + stats() + " " + damage());
            done = true;
            server.halt(false);
        }
    }
}
