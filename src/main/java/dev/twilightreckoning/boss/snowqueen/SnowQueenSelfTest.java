package dev.twilightreckoning.boss.snowqueen;

import com.mojang.authlib.GameProfile;
import dev.twilightreckoning.TwilightReckoning;
import java.util.List;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import twilightforest.entity.boss.SnowQueen;
import twilightforest.entity.monster.IceCrystal;
import twilightforest.init.TFEntities;

/**
 * Headless run of the Snow Queen fight. Only registered with TR_SELFTEST=snow_queen. Logs "QUEENTEST" lines.
 * A FakePlayer ignores all damage, so the victim is a still pig with 200 health that the Queen is made to target.
 * Every tick the pig's lost health is compared with what the fight goal's own marked hits took; anything beyond that
 * is stray damage. Ice crystals are removed as they appear (TF's summon phase is kept, not under test here).
 */
public final class SnowQueenSelfTest {
    private static int tick;
    private static SnowQueen boss;
    private static ServerPlayer player;
    private static net.minecraft.world.entity.animal.pig.Pig dummy;
    private static boolean done;
    private static double px;
    private static double pz;
    private static double py;
    private static double lastMarked;
    private static double realLoss;
    private static double strayLoss;
    private static int strayTicks;
    private static int crystals;
    private static Vec3 home;
    private static Vec3 stand;
    private static int dodgeUntil = -1;
    private static int seenSerial;
    private static boolean beamDodged;
    private static int beamHitsAtDodge;
    private static int dodgeCheckAt = -1;
    private static String dodgeKey = "";
    private static boolean decoyProbed;
    private static int decoysBeforeBreak = -1;
    private static int breakCheckAt = -1;
    private static int seenBlizzard;
    private static int laneUntil = -1;
    private static int blizzardHitsBefore = -1;
    private static boolean laneLogged;
    private static boolean strikeDodged;
    private static boolean reflectionBroken;
    private static boolean prisonHit;
    private static boolean realMirrorBroken;
    private static String lastAct = "NONE";

    private SnowQueenSelfTest() {}

    private static void log(String s) {
        TwilightReckoning.LOG.info("QUEENTEST {}", s);
    }

    private static String stats() {
        return new java.util.TreeMap<>(SnowQueenFightGoal.STATS).toString();
    }

    private static int stat(String k) {
        return SnowQueenFightGoal.STATS.getOrDefault(k, 0);
    }

    private static String damage() {
        return String.format("realLoss=%.1f markedLoss=%.1f strayLoss=%.1f strayTicks=%d crystals=%d", realLoss, SnowQueenFightGoal.markedLoss, strayLoss, strayTicks, crystals);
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

    private static void probe(ServerLevel level, Entity who, String what) {
        if (!(who instanceof SnowQueen q)) {
            return;
        }
        float before = q.getHealth();
        q.invulnerableTime = 0;
        q.hurtServer(level, level.damageSources().playerAttack(player), 4.0f);
        log(what + ": before=" + before + " after=" + q.getHealth() + " act=" + SnowQueenFightGoal.actNow);
    }

    /** Side step off the newest marked line, measured from where the pig stands. */
    private static Vec3 sideStep(double extra) {
        Vec3 d = SnowQueenFightGoal.lineDir;
        Vec3 side = new Vec3(-d.z, 0, d.x);
        Vec3 here = new Vec3(dummy.getX(), py, dummy.getZ());
        double off = here.subtract(SnowQueenFightGoal.lineStart).multiply(1, 0, 1).dot(side);
        double want = SnowQueenFightGoal.lineHalf + extra;
        double move = off >= 0 ? want - off : -want - off;
        // Step toward the arena centre when that side is clear.
        Vec3 out = here.add(side.scale(move));
        if (out.distanceTo(home) > 8) {
            out = here.add(side.scale(off >= 0 ? -want - off : want - off));
        }
        return out;
    }

    private static BlockPos farthestMirror(boolean far) {
        List<BlockPos> m = SnowQueenFightGoal.mirrorsNow;
        BlockPos best = null;
        double bestD = far ? -1 : Double.MAX_VALUE;
        for (BlockPos p : m) {
            double d = boss.distanceToSqr(p.getX() + 0.5, boss.getY(), p.getZ() + 0.5);
            if (far ? d > bestD : d < bestD) {
                bestD = d;
                best = p;
            }
        }
        return best;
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
            home = new Vec3(px, py, pz);
            clearLeftovers(level);
            int fy = (int) py;
            // Open stone floor, 41 by 41, clear sky above.
            for (int dx = -20; dx <= 20; dx++) {
                for (int dz = -20; dz <= 20; dz++) {
                    level.setBlockAndUpdate(new BlockPos(at.getX() + dx, fy - 1, at.getZ() + dz), Blocks.STONE.defaultBlockState());
                    for (int dy = 0; dy < 14; dy++) {
                        level.setBlockAndUpdate(new BlockPos(at.getX() + dx, fy + dy, at.getZ() + dz), Blocks.AIR.defaultBlockState());
                    }
                }
            }
            boss = TFEntities.SNOW_QUEEN.get().create(level, EntitySpawnReason.COMMAND);
            boss.snapTo(px - 4, py + 5, pz, 0, 0);
            boss.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.COMMAND, null);
            level.addFreshEntity(boss);
            player = FakePlayerFactory.get(level, new GameProfile(UUID.nameUUIDFromBytes(new byte[] {23}), "trqueen"));
            dummy = (net.minecraft.world.entity.animal.pig.Pig) EntityType.PIG.create(level, EntitySpawnReason.COMMAND);
            dummy.setNoAi(true);
            dummy.setPersistenceRequired();
            dummy.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);
            dummy.snapTo(px + 4, py, pz, 0, 0);
            level.addFreshEntity(dummy);
            dummy.setHealth(dummy.getMaxHealth());
            stand = new Vec3(px + 4, py, pz);
            log("spawned snow queen y=" + py + " health=" + boss.getHealth() + " size=" + boss.getBbWidth() + "x" + boss.getBbHeight());
        }
        if (boss == null) {
            return;
        }
        int t = tick - 60;
        if (t == 20) {
            clearLeftovers(level);
        }
        // TF's summon phase: crystals are removed at once so they never hit the pig.
        for (IceCrystal c : level.getEntitiesOfClass(IceCrystal.class, new AABB(px - 64, py - 32, pz - 64, px + 64, py + 64, pz + 64))) {
            crystals++;
            c.discard();
        }
        if (!SnowQueenFightGoal.actNow.equals(lastAct)) {
            lastAct = SnowQueenFightGoal.actNow;
            if (!lastAct.equals("NONE") && !lastAct.equals("RECOVER")) {
                log("act " + lastAct + " t=" + t + " phase=" + boss.getCurrentPhase() + " health=" + boss.getHealth()
                        + " queenY=" + String.format("%.1f", boss.getY() - py) + " decoys=" + SnowQueenFightGoal.decoysNow.size());
            }
        }
        if (dummy != null && !boss.isDeadOrDying()) {
            float loss = dummy.getMaxHealth() - dummy.getHealth();
            double marked = SnowQueenFightGoal.markedLoss - lastMarked;
            lastMarked = SnowQueenFightGoal.markedLoss;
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

            // New marked line: dodge the first beam and the first prison strike by stepping off it.
            if (SnowQueenFightGoal.lineSerial != seenSerial) {
                seenSerial = SnowQueenFightGoal.lineSerial;
                String key = SnowQueenFightGoal.lineKey;
                boolean dodge = (key.equals("beam_hit") && !beamDodged) || (key.equals("prison_strike_hit") && !strikeDodged);
                if (dodge) {
                    if (key.equals("beam_hit")) {
                        beamDodged = true;
                        // Decoy beams are off in form 1; the next beam cannot start before this one is over.
                        dodgeCheckAt = t + (int) (30 + 16 + 3);
                    } else {
                        strikeDodged = true;
                        // The next strike's sweep starts later than this one ends.
                        dodgeCheckAt = t + (int) (26 + 16 + 1);
                    }
                    dodgeKey = key;
                    beamHitsAtDodge = stat(key);
                    stand = sideStep(1.2);
                    dodgeUntil = dodgeCheckAt;
                    log("dodging " + key + " t=" + t + " line from " + SnowQueenFightGoal.lineStart + " dir " + SnowQueenFightGoal.lineDir
                            + " stepping to " + stand);
                }
            }
            if (t == dodgeCheckAt) {
                log("dodge result " + dodgeKey + ": hits during dodge=" + (stat(dodgeKey) - beamHitsAtDodge));
            }
            // Stand in a calm lane for the first blizzard.
            if (SnowQueenFightGoal.blizzardSerial != seenBlizzard) {
                seenBlizzard = SnowQueenFightGoal.blizzardSerial;
                if (seenBlizzard == 1) {
                    Vec3 base = SnowQueenFightGoal.laneBases.get(0);
                    Vec3 d = SnowQueenFightGoal.laneDir;
                    double along = new Vec3(dummy.getX(), py, dummy.getZ()).subtract(base).multiply(1, 0, 1).dot(d);
                    stand = base.add(d.scale(Math.max(-6, Math.min(6, along))));
                    laneUntil = t + 120;
                    dodgeUntil = laneUntil;
                    blizzardHitsBefore = stat("blizzard_hit");
                    log("moving into a calm lane at " + stand + " lanes=" + SnowQueenFightGoal.laneBases);
                }
            }
            if (t == laneUntil) {
                log("lane result: blizzard hits in lane=" + (stat("blizzard_hit") - blizzardHitsBefore) + " pulses=" + stat("blizzard_pulse"));
            }
            if (t > dodgeUntil) {
                stand = new Vec3(px + 4, py, pz);
            }
            dummy.snapTo(stand.x, py, stand.z, 0, 0);
            try {
                java.lang.reflect.Field f = Mob.class.getDeclaredField("target");
                f.setAccessible(true);
                f.set(boss, dummy);
            } catch (ReflectiveOperationException e) {
                boss.setTarget(dummy);
            }
        }
        if (t == 100) {
            log("diag goals=" + boss.goalSelector.getAvailableGoals().stream().map(w -> w.getGoal().getClass().getSimpleName() + (w.isRunning() ? "*" : "")).toList()
                    + " target=" + boss.getTarget() + " phase=" + boss.getCurrentPhase());
        }
        if (t % 500 == 0) {
            log("status t=" + t + " phase=" + boss.getCurrentPhase() + " act=" + SnowQueenFightGoal.actNow + " health=" + boss.getHealth()
                    + " queenY=" + String.format("%.1f", boss.getY() - py) + " " + damage());
        }

        // Form 2: hit a decoy, then break one mirror.
        List<SnowQueen> decoys = SnowQueenFightGoal.decoysNow;
        if (!decoyProbed && !decoys.isEmpty() && SnowQueenFightGoal.prisonCentre == null && SnowQueenFightGoal.actNow.equals("NONE")) {
            decoyProbed = true;
            SnowQueen d = decoys.get(0);
            float hb = d.getHealth();
            d.invulnerableTime = 0;
            d.hurtServer(level, level.damageSources().playerAttack(player), 6.0f);
            log("decoy hit: health " + hb + " -> " + d.getHealth() + " alive=" + d.isAlive() + " ignored=" + stat("decoy_hit_ignored")
                    + " decoys=" + decoys.size() + " mirrorBlocks=" + SnowQueenFightGoal.mirrorsNow.size() + " bossBarVisible=" + d.getBossBar().isVisible());
            BlockPos m = SnowQueenFightGoal.mirrorsNow.isEmpty() ? null : SnowQueenFightGoal.mirrorsNow.get(0);
            if (m != null) {
                decoysBeforeBreak = decoys.size();
                level.setBlockAndUpdate(m, Blocks.AIR.defaultBlockState());
                breakCheckAt = t + 3;
                log("broke mirror block at " + m);
            }
        }
        if (t == breakCheckAt) {
            log("mirror break: decoys " + decoysBeforeBreak + " -> " + SnowQueenFightGoal.decoysNow.size() + " shattered=" + stat("decoy_shattered"));
        }

        // Expert prison: break a reflection's mirror in the first prison, hit the real Queen in the second,
        // break her own mirror in the third.
        if (SnowQueenFightGoal.actNow.equals("PRISON")) {
            int prisons = stat("prison");
            if (prisons == 1 && !reflectionBroken && stat("prison_glint") >= 3) {
                reflectionBroken = true;
                BlockPos m = farthestMirror(true);
                if (m != null) {
                    level.setBlockAndUpdate(m, Blocks.AIR.defaultBlockState());
                    log("broke a reflection's mirror at " + m + " reflections=" + SnowQueenFightGoal.decoysNow.size());
                }
            }
            if (prisons == 2 && !prisonHit) {
                prisonHit = true;
                probe(level, boss, "hit the real Queen in the prison");
                log("after prison hit: act=" + SnowQueenFightGoal.actNow + " broken=" + stat("prison_broken") + " mirrors=" + SnowQueenFightGoal.mirrorsNow.size());
            }
            if (prisons == 3 && !realMirrorBroken) {
                realMirrorBroken = true;
                BlockPos m = farthestMirror(false);
                if (m != null) {
                    level.setBlockAndUpdate(m, Blocks.AIR.defaultBlockState());
                    log("broke the real Queen's mirror at " + m);
                }
            }
        }
        if (t == 1500) {
            log("phase1 stats=" + stats() + " " + damage() + " health=" + boss.getHealth());
            boss.setHealth(boss.getMaxHealth() * 0.6f);
        }
        if (t == 3000) {
            log("phase2 stats=" + stats() + " " + damage() + " health=" + boss.getHealth());
            boss.setHealth(boss.getMaxHealth() * 0.3f);
        }
        if (t == 4500) {
            log("phase3 stats=" + stats() + " " + damage() + " health=" + boss.getHealth());
            boss.setHealth(boss.getMaxHealth() * 0.2f);
        }
        if (t == 8000 || (t > 4500 && realMirrorBroken && SnowQueenFightGoal.actNow.equals("NONE") && stat("prison") >= 3)) {
            log("END t=" + t + " stats=" + stats() + " " + damage() + " prisonTag=" + boss.entityTags().contains(SnowQueenRework.TAG_PRISON)
                    + " alive=" + boss.isAlive() + " health=" + boss.getHealth() + " mirrorsLeft=" + SnowQueenFightGoal.mirrorsNow.size()
                    + " goals=" + boss.goalSelector.getAvailableGoals().stream().map(w -> w.getGoal().getClass().getSimpleName()).toList());
            done = true;
            server.halt(false);
        }
    }
}
