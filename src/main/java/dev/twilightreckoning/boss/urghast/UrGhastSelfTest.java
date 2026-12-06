package dev.twilightreckoning.boss.urghast;

import com.mojang.authlib.GameProfile;
import dev.twilightreckoning.TwilightReckoning;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import twilightforest.entity.boss.UrGhast;
import twilightforest.init.TFEntities;

/** Headless run of the Ur-Ghast fight. Only registered with TR_SELFTEST=ur_ghast. Logs "URGHASTTEST" lines. */
public final class UrGhastSelfTest {
    private static int tick;
    private static UrGhast ghast;
    private static ServerPlayer player;
    private static boolean done;
    private static double px;
    private static double pz;
    private static double py;
    private static int marked;
    private static int stray;
    private static String straySources = "";
    private static int lostTarget;
    private static int lostInShell;
    private static int tfTantrumTicks;
    private static boolean onSafe;
    private static int safeHitsBefore;
    private static int probes;

    private UrGhastSelfTest() {}

    private static void log(String s) {
        TwilightReckoning.LOG.info("URGHASTTEST {}", s);
    }

    private static String stats() {
        return new java.util.TreeMap<>(UrGhastFightGoal.STATS).toString();
    }

    private static int stat(String k) {
        return UrGhastFightGoal.STATS.getOrDefault(k, 0);
    }

    @SubscribeEvent
    public static void onPlayerDamage(LivingIncomingDamageEvent event) {
        if (player == null || event.getEntity() != player || done) {
            return;
        }
        if (UrGhastFightGoal.dealing) {
            marked++;
        } else {
            stray++;
            if (straySources.length() < 300) {
                straySources += event.getSource().getMsgId() + "/" + event.getSource().getEntity() + ";";
            }
        }
    }

    private static void hurtProbe(ServerLevel level, float amount, String what) {
        float before = ghast.getHealth();
        ghast.invulnerableTime = 0;
        ghast.hurtServer(level, level.damageSources().playerAttack(player), amount);
        probes++;
        log(what + ": before=" + before + " after=" + ghast.getHealth() + " act=" + UrGhastFightGoal.current + " tfTantrum=" + ghast.isInTantrum());
    }

    private static void shell(ServerLevel level, boolean build) {
        BlockPos c = BlockPos.containing(px + 3, py, pz + 1);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int dy = 0; dy <= 3; dy++) {
                    boolean wall = Math.abs(dx) == 2 || Math.abs(dz) == 2 || dy == 3;
                    if (wall) {
                        level.setBlockAndUpdate(c.offset(dx, dy, dz), build ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
                    }
                }
            }
        }
    }

    private static void clearLeftovers(ServerLevel level) {
        AABB box = new AABB(px - 96, py - 64, pz - 96, px + 96, py + 96, pz + 96);
        for (Entity e : level.getEntitiesOfClass(Entity.class, box)) {
            if (e == ghast || e instanceof Player) {
                continue;
            }
            if (e instanceof Mob || e instanceof net.minecraft.world.entity.projectile.Projectile) {
                e.discard();
                if (e instanceof UrGhast) {
                    log("removed leftover ur-ghast");
                }
            }
        }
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
            for (int dx = -4; dx <= 4; dx++) {
                for (int dz = -4; dz <= 4; dz++) {
                    level.setChunkForced((at.getX() >> 4) + dx, (at.getZ() >> 4) + dz, true);
                }
            }
            py = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ());
            px = at.getX() + 0.5;
            pz = at.getZ() + 0.5;
            int fy = (int) py;
            for (int dx = -24; dx <= 24; dx++) {
                for (int dz = -24; dz <= 24; dz++) {
                    level.setBlockAndUpdate(new BlockPos(at.getX() + dx, fy - 1, at.getZ() + dz), Blocks.STONE.defaultBlockState());
                    for (int dy = 0; dy < 13; dy++) {
                        BlockPos p = new BlockPos(at.getX() + dx, fy + dy, at.getZ() + dz);
                        if (!level.getBlockState(p).isAir()) {
                            level.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
                        }
                    }
                }
            }
            clearLeftovers(level);
            BlockPos home = new BlockPos(at.getX(), fy, at.getZ());
            ghast = TFEntities.UR_GHAST.get().create(level, EntitySpawnReason.COMMAND);
            ghast.snapTo(px, py + 10, pz, 0, 0);
            ghast.finalizeSpawn(level, level.getCurrentDifficultyAt(home), EntitySpawnReason.COMMAND, null);
            ghast.setRestrictionPoint(GlobalPos.of(level.dimension(), home));
            level.addFreshEntity(ghast);
            player = FakePlayerFactory.get(level, new GameProfile(UUID.nameUUIDFromBytes(new byte[] {21}), "trurghast"));
            player.snapTo(px + 3, py, pz + 1, 0, 0);
            log("spawned ur-ghast y=" + py + " health=" + ghast.getMaxHealth() + " size=" + ghast.getBbWidth() + "x" + ghast.getBbHeight());
        }
        if (ghast == null) {
            return;
        }
        int t = tick - 60;
        if (t < 400 || t % 20 == 0) {
            clearLeftovers(level);
        }
        if (!ghast.isAlive()) {
            log("END early: ghast dead stats=" + stats());
            done = true;
            server.halt(false);
            return;
        }
        player.setHealth(player.getMaxHealth());
        player.getAbilities().invulnerable = false;
        player.setInvulnerable(false);
        // The target is set once; after that only the fight goal keeps it.
        if (t == 20) {
            try {
                java.lang.reflect.Field f = Mob.class.getDeclaredField("target");
                f.setAccessible(true);
                f.set(ghast, player);
            } catch (ReflectiveOperationException e) {
                ghast.setTarget(player);
            }
        }
        if (t > 20 && ghast.getTarget() != player) {
            lostTarget++;
            if (t >= 1100 && t < 1400) {
                lostInShell++;
            }
        }
        if (ghast.isInTantrum()) {
            tfTantrumTicks++;
        }
        // Stand in the marked safe zone during the first tantrum and the grief; elsewhere a fixed spot.
        String act = UrGhastFightGoal.current;
        Vec3 safe = UrGhastFightGoal.lastSafe;
        boolean wantSafe = safe != null && (("TANTRUM".equals(act) && t > 1800 && t < 3000) || "GRIEF".equals(act));
        if (wantSafe && !onSafe) {
            onSafe = true;
            safeHitsBefore = stat("tantrum_hit") + stat("grief_hit");
            log("standing on safe zones for " + act);
        }
        if (!wantSafe && onSafe) {
            onSafe = false;
            log("left safe zones: new tantrum/grief hits=" + (stat("tantrum_hit") + stat("grief_hit") - safeHitsBefore)
                    + " safeChecks=" + stat("tantrum_safe") + "/" + stat("grief_safe"));
        }
        if (wantSafe) {
            player.snapTo(safe.x, safe.y, safe.z, 0, 0);
        } else {
            player.snapTo(px + 3, py, pz + 1, 0, 0);
        }
        if (t == 100) {
            log("diag goals=" + ghast.goalSelector.getAvailableGoals().stream().map(w -> w.getGoal().getClass().getSimpleName() + (w.isRunning() ? "*" : "")).toList()
                    + " targets=" + ghast.targetSelector.getAvailableGoals().stream().map(w -> w.getGoal().getClass().getSimpleName()).toList()
                    + " target=" + ghast.getTarget());
        }
        if (t == 1100) {
            shell(level, true);
            log("player sealed in stone");
        }
        if (t == 1400) {
            shell(level, false);
            log("shell removed lostInShell=" + lostInShell + " pos=" + ghast.position());
        }
        if (t == 1800) {
            log("phase1 stats=" + stats() + " marked=" + marked + " stray=" + stray + " lost=" + lostTarget);
            ghast.setHealth(ghast.getMaxHealth() * 0.6f);
        }
        boolean shielded = ghast.entityTags().contains(UrGhastRework.TAG_UNTOUCHABLE);
        if (t > 1800 && t < 3000 && shielded && "TANTRUM".equals(act) && !ghast.entityTags().contains("tr_test_probe1")) {
            ghast.addTag("tr_test_probe1");
            hurtProbe(level, 6.0f, "hit during tantrum");
        }
        if (t > 1800 && t < 3000 && stat("weary") > 0 && !shielded && "TANTRUM".equals(act) && !ghast.entityTags().contains("tr_test_probe2")) {
            ghast.addTag("tr_test_probe2");
            hurtProbe(level, 6.0f, "hit while weary");
        }
        if (t == 3700) {
            log("phase2 stats=" + stats() + " marked=" + marked + " stray=" + stray + " lost=" + lostTarget);
            ghast.setHealth(ghast.getMaxHealth() * 0.3f);
        }
        if (t > 4600 && "NONE".equals(act) && !ghast.entityTags().contains("tr_test_probe3")) {
            ghast.addTag("tr_test_probe3");
            hurtProbe(level, 20.0f, "big hit (TF tantrum check)");
        }
        if (t == 4700 || t == 4701) {
            log("after big hit tfTantrum=" + ghast.isInTantrum() + " target=" + (ghast.getTarget() == player));
        }
        if (t == 5600) {
            log("phase3 stats=" + stats() + " marked=" + marked + " stray=" + stray + " lost=" + lostTarget);
            ghast.setHealth(ghast.getMaxHealth() * 0.12f);
        }
        if (t > 5600 && "GRIEF".equals(act) && shielded && !ghast.entityTags().contains("tr_test_probe4")) {
            ghast.addTag("tr_test_probe4");
            hurtProbe(level, 6.0f, "hit during grief");
        }
        if (t > 5600 && stat("grief_collapse") > 0 && !shielded && !ghast.entityTags().contains("tr_test_probe5")) {
            ghast.addTag("tr_test_probe5");
            hurtProbe(level, 6.0f, "hit during collapse");
        }
        if (t == 7400) {
            log("END stats=" + stats() + " marked=" + marked + " stray=" + stray + " straySources=" + straySources + " lost=" + lostTarget
                    + " lostInShell=" + lostInShell + " tfTantrumTicks=" + tfTantrumTicks + " probes=" + probes
                    + " health=" + ghast.getHealth() + " tags=" + ghast.entityTags());
            done = true;
            server.halt(false);
        }
    }
}
