package dev.twilightreckoning.boss.dread;

import com.mojang.authlib.GameProfile;
import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.registry.TREntities;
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
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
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
 * Headless run of the Dread fight. Only registered with TR_SELFTEST=dread. Logs "DREADTEST" lines.
 * A FakePlayer ignores all damage, so the victim is a still pig with 200 health that the Dread is made to target.
 * Every tick the pig's lost health is compared with what the fight goal's own marked hits took; anything beyond that
 * is stray damage. The FakePlayer only breaks anchors and probes the Dread.
 */
public final class DreadSelfTest {
    private static int tick;
    private static DreadEntity boss;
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
    private static Vec3 stand;
    private static double standY;
    private static int holdUntil = -1;
    private static String lastAct = "NONE";
    // lash dodge
    private static int seenLash;
    private static boolean lashDodged;
    private static int lashCheckAt = -1;
    private static int lashHitsBefore;
    // anchors
    private static int breakStart = 250;
    private static int breakRound;
    private static boolean phase2Probed;
    private static boolean firstHitChecked;
    // sweep
    private static int seenSweep;
    private static int sweepCheckAt = -1;
    private static String sweepWant = "";
    private static int sweepHitsBefore;
    private static int sweepJumpsBefore;
    private static int sweepGapBefore;
    // drop
    private static int seenDrop;
    private static int dropCheckAt = -1;
    private static int dropHitsBefore;
    private static BlockPos dropTop;
    private static BlockPos floorTop;
    private static int floorCheckAt = -1;
    // darkness
    private static boolean darkSet;
    private static int seenPulse;
    private static int pulseCheckAt = -1;
    private static String pulseWant = "";
    private static int pulseHitsBefore;
    private static int pulseLightBefore;
    private static int pulseRingBefore;
    // expert
    private static boolean relightSet;
    private static int relightAt = -1;
    private static boolean relightProbed;
    private static boolean relitBroken;
    private static int killAt = -1;
    private static BlockPos anchorFoot;
    private static int passes;
    private static int fails;

    private DreadSelfTest() {}

    private static void log(String s) {
        TwilightReckoning.LOG.info("DREADTEST {}", s);
    }

    private static void check(String what, boolean ok, String detail) {
        if (ok) {
            passes++;
        } else {
            fails++;
        }
        log((ok ? "PASS " : "FAIL ") + what + " " + detail);
    }

    private static String stats() {
        return new java.util.TreeMap<>(DreadFightGoal.STATS).toString();
    }

    private static int stat(String k) {
        return DreadFightGoal.STATS.getOrDefault(k, 0);
    }

    private static String damage() {
        return String.format("realLoss=%.1f markedLoss=%.1f strayLoss=%.1f strayTicks=%d", realLoss, DreadFightGoal.markedLoss, strayLoss, strayTicks);
    }

    private static void clearLeftovers(ServerLevel level) {
        AABB box = new AABB(px - 96, py - 64, pz - 96, px + 96, py + 96, pz + 96);
        for (Entity e : level.getEntitiesOfClass(Entity.class, box)) {
            if (e == boss || e == dummy || e instanceof Player || e instanceof EndCrystal) {
                continue;
            }
            if (e instanceof Mob || e instanceof Projectile) {
                e.discard();
            }
        }
    }

    /** Hits the Dread for 4 and reports whether it took damage. */
    private static boolean probe(ServerLevel level, String what) {
        float before = boss.getHealth();
        boss.invulnerableTime = 0;
        boss.hurtServer(level, level.damageSources().playerAttack(player), 4.0f);
        float after = boss.getHealth();
        log(what + ": before=" + before + " after=" + after + " act=" + DreadFightGoal.actNow + " anchors=" + DreadFightGoal.anchorsNow.size());
        return after < before;
    }

    private static Vec3 flatDir(Vec3 from, Vec3 to) {
        Vec3 d = new Vec3(to.x - from.x, 0, to.z - from.z);
        return d.lengthSqr() < 1.0e-6 ? new Vec3(1, 0, 0) : d.normalize();
    }

    private static boolean inLight(Vec3 p) {
        for (Vec3 c : DreadFightGoal.pillarsNow) {
            if (Math.hypot(p.x - c.x, p.z - c.z) <= DreadFightGoal.pillarRadius + 0.5) {
                return true;
            }
        }
        return false;
    }

    private static boolean inAnySquare(double x, double z, double pad) {
        int h = DreadFightGoal.squareHalf;
        for (BlockPos c : DreadFightGoal.squaresNow) {
            if (x >= c.getX() - h - pad && x < c.getX() + h + 1 + pad && z >= c.getZ() - h - pad && z < c.getZ() + h + 1 + pad) {
                return true;
            }
        }
        return false;
    }

    private static void place(Vec3 at, double y, int until) {
        stand = at;
        standY = y;
        holdUntil = until;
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
            clearLeftovers(level);
            int fy = (int) py;
            // Stone floor 41 by 41, four blocks deep so dropped squares leave real pits, clear sky above.
            for (int dx = -20; dx <= 20; dx++) {
                for (int dz = -20; dz <= 20; dz++) {
                    for (int dy = 1; dy <= 4; dy++) {
                        level.setBlockAndUpdate(new BlockPos(at.getX() + dx, fy - dy, at.getZ() + dz), Blocks.STONE.defaultBlockState());
                    }
                    for (int dy = 0; dy < 14; dy++) {
                        level.setBlockAndUpdate(new BlockPos(at.getX() + dx, fy + dy, at.getZ() + dz), Blocks.AIR.defaultBlockState());
                    }
                }
            }
            boss = TREntities.DREAD.get().create(level, EntitySpawnReason.COMMAND);
            boss.snapTo(px, py, pz, 0, 0);
            boss.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.COMMAND, null);
            level.addFreshEntity(boss);
            player = FakePlayerFactory.get(level, new GameProfile(UUID.nameUUIDFromBytes(new byte[] {41}), "trdread"));
            player.snapTo(px + 5, py, pz + 3, 0, 0);
            dummy = (net.minecraft.world.entity.animal.pig.Pig) EntityType.PIG.create(level, EntitySpawnReason.COMMAND);
            dummy.setNoAi(true);
            dummy.setPersistenceRequired();
            dummy.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);
            dummy.snapTo(px + 5, py, pz + 1, 0, 0);
            level.addFreshEntity(dummy);
            dummy.setHealth(dummy.getMaxHealth());
            stand = new Vec3(px + 5, py, pz + 1);
            standY = py;
            log("spawned dread y=" + py + " health=" + boss.getHealth() + " size=" + boss.getBbWidth() + "x" + boss.getBbHeight());
        }
        if (boss == null) {
            return;
        }
        int t = tick - 60;
        if (t == 20) {
            clearLeftovers(level);
        }
        if (!DreadFightGoal.actNow.equals(lastAct)) {
            lastAct = DreadFightGoal.actNow;
            if (!lastAct.equals("NONE") && !lastAct.equals("RECOVER")) {
                log("act " + lastAct + " t=" + t + " phase=" + DreadFightGoal.phaseNow + " health=" + boss.getHealth());
            }
        }
        if (t == 100) {
            log("diag goals=" + boss.goalSelector.getAvailableGoals().stream().map(w -> w.getGoal().getClass().getSimpleName() + (w.isRunning() ? "*" : "")).toList()
                    + " target=" + boss.getTarget() + " anchors=" + DreadFightGoal.anchorsNow.size());
        }
        if (t % 500 == 0) {
            log("status t=" + t + " phase=" + DreadFightGoal.phaseNow + " act=" + DreadFightGoal.actNow + " health=" + boss.getHealth()
                    + " anchors=" + DreadFightGoal.anchorsNow.size() + " ledger=" + DreadFightGoal.ledgerSize + " " + damage());
        }

        if (dummy != null && boss.isAlive()) {
            float loss = dummy.getMaxHealth() - dummy.getHealth();
            double marked = DreadFightGoal.markedLoss - lastMarked;
            lastMarked = DreadFightGoal.markedLoss;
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
        }

        // Phase 1: the Dread cannot be hurt while anchors stand; dodge the first lash by stepping off its line.
        if (t == 40) {
            check("phase1 dread immune", !probe(level, "probe with anchors up"), "anchors=" + DreadFightGoal.anchorsNow.size());
            anchorFoot = DreadFightGoal.anchorsNow.isEmpty() ? null : BlockPos.containing(DreadFightGoal.anchorsNow.get(0).position()).below();
            check("four anchors", DreadFightGoal.anchorsNow.size() == 4, "count=" + DreadFightGoal.anchorsNow.size()
                    + " pillarTop=" + (anchorFoot == null ? "none" : level.getBlockState(anchorFoot).getBlock().getDescriptionId()));
        }
        if (DreadFightGoal.lineSerial != seenLash) {
            seenLash = DreadFightGoal.lineSerial;
            if (!lashDodged && DreadFightGoal.phaseNow == 1) {
                lashDodged = true;
                Vec3 d = DreadFightGoal.lineDir;
                Vec3 side = new Vec3(-d.z, 0, d.x);
                Vec3 here = new Vec3(dummy.getX(), py, dummy.getZ());
                double off = here.subtract(DreadFightGoal.lineStart).multiply(1, 0, 1).dot(side);
                double want = DreadFightGoal.lineHalf + 1.2;
                Vec3 to = here.add(side.scale(off >= 0 ? want - off : -want - off));
                lashHitsBefore = stat("lash_hit");
                // Only this lash strikes in the window; the next in the volley strikes 8 ticks after it.
                lashCheckAt = t + 26;
                place(to, py, lashCheckAt);
                log("dodging lash t=" + t + " from " + DreadFightGoal.lineStart + " dir " + d + " to " + to);
            }
        }
        if (t == lashCheckAt) {
            check("lash dodge", stat("lash_hit") == lashHitsBefore, "hits during dodge=" + (stat("lash_hit") - lashHitsBefore) + " lashes=" + stat("lash"));
        }

        // Break the anchors: one FakePlayer hit every 6 ticks on the first standing anchor.
        boolean breaking = (t >= breakStart && breakRound == 0 && DreadFightGoal.phaseNow == 1)
                || (relightAt > 0 && t >= relightAt + 120 && !relitBroken);
        if (breaking && t % 6 == 0 && !DreadFightGoal.anchorsNow.isEmpty()) {
            EndCrystal c = DreadFightGoal.anchorsNow.get(0);
            int hitsBefore = stat("anchor_hit");
            player.snapTo(c.getX() + 1.5, c.getY() - 2, c.getZ(), 0, 0);
            boolean took = c.hurtServer(level, level.damageSources().playerAttack(player), 5.0f);
            if (!firstHitChecked) {
                firstHitChecked = true;
                check("anchor counts hits, no blast", !c.isRemoved() && !took && stat("anchor_hit") == hitsBefore + 1,
                        "removed=" + c.isRemoved() + " hurt=" + took + " hits=" + stat("anchor_hit") + " answers=" + stat("anchor_answer"));
            }
        }
        if (!phase2Probed && DreadFightGoal.phaseNow == 2 && DreadFightGoal.anchorsNow.isEmpty()) {
            phase2Probed = true;
            breakRound = 1;
            check("anchors broken opens phase 2", stat("anchor_broken") == 4 && probe(level, "probe after anchors broken"),
                    "broken=" + stat("anchor_broken") + " t=" + t + " pillarTop=" + (anchorFoot == null ? "none" : level.getBlockState(anchorFoot).getBlock().getDescriptionId()));
        }

        // Phase 2 sweeps: jump the first, stand in the gap for the second, get hit by the third.
        if (DreadFightGoal.sweepSerial != seenSweep) {
            seenSweep = DreadFightGoal.sweepSerial;
            Vec3 c = DreadFightGoal.sweepCentre;
            Vec3 dir = flatDir(c, new Vec3(dummy.getX(), py, dummy.getZ()));
            int end = t + 32 + 30 + 2;
            sweepHitsBefore = stat("sweep_hit");
            sweepJumpsBefore = stat("sweep_jumped");
            sweepGapBefore = stat("sweep_gap_safe");
            sweepCheckAt = end;
            double gapMid = (DreadFightGoal.sweepGapIn + DreadFightGoal.sweepGapOut) / 2;
            if (seenSweep == 1) {
                sweepWant = "jump";
                place(c.add(dir.scale(DreadFightGoal.sweepGapOut + 1.0)), py + 1.0, end);
            } else if (seenSweep == 2) {
                sweepWant = "gap";
                place(c.add(dir.scale(gapMid)), py, end);
            } else if (seenSweep == 3) {
                sweepWant = "hit";
                place(c.add(dir.scale(DreadFightGoal.sweepGapOut + 1.0)), py, end);
            } else {
                sweepWant = "";
                sweepCheckAt = -1;
            }
            log("sweep " + seenSweep + " t=" + t + " centre=" + c + " gap=" + String.format("%.2f-%.2f", DreadFightGoal.sweepGapIn, DreadFightGoal.sweepGapOut) + " plan=" + sweepWant);
        }
        if (t == sweepCheckAt) {
            int hits = stat("sweep_hit") - sweepHitsBefore;
            int jumps = stat("sweep_jumped") - sweepJumpsBefore;
            int gaps = stat("sweep_gap_safe") - sweepGapBefore;
            String d = "hits=" + hits + " jumped=" + jumps + " gap=" + gaps;
            switch (sweepWant) {
                case "jump" -> check("sweep jumped", hits == 0 && jumps == 1, d);
                case "gap" -> check("sweep gap safe", hits == 0 && gaps == 1, d);
                case "hit" -> check("sweep hits when standing", hits == 1 && stat("sweep_hit_dmg") > 0, d);
                default -> { }
            }
        }

        // Dropping floor: step out of the first, stand on the second.
        if (DreadFightGoal.dropSerial != seenDrop) {
            seenDrop = DreadFightGoal.dropSerial;
            int end = t + 40 + 2;
            dropHitsBefore = stat("drop_hit");
            BlockPos first = DreadFightGoal.squaresNow.get(0);
            dropTop = new BlockPos(first.getX(), (int) py - 1, first.getZ());
            if (seenDrop == 1) {
                Vec3 here = new Vec3(dummy.getX(), py, dummy.getZ());
                Vec3 out = here;
                for (int k = 0; k < 16; k++) {
                    double a = k * Math.PI / 8;
                    Vec3 cand = here.add(Math.cos(a) * (DreadFightGoal.squareHalf + 2.5), 0, Math.sin(a) * (DreadFightGoal.squareHalf + 2.5));
                    if (!inAnySquare(cand.x, cand.z, 0.5) && Math.hypot(cand.x - px, cand.z - pz) < 17) {
                        out = cand;
                        break;
                    }
                }
                place(out, py, end);
                dropCheckAt = end;
                floorTop = dropTop;
                floorCheckAt = t + 40 + 100 + 5;
                log("drop 1 t=" + t + " squares=" + DreadFightGoal.squaresNow + " stepping to " + out);
            } else if (seenDrop == 2) {
                // Stand in the middle of the first square.
                place(new Vec3(first.getX() + 0.5, py, first.getZ() + 0.5), py, end);
                dropCheckAt = end;
                log("drop 2 t=" + t + " standing in square " + first);
            }
        }
        if (t == dropCheckAt) {
            int hits = stat("drop_hit") - dropHitsBefore;
            boolean pit = level.getBlockState(dropTop).isAir();
            if (seenDrop == 1) {
                check("drop square dodged and opened", hits == 0 && pit, "hits=" + hits + " pitOpen=" + pit + " ledger=" + DreadFightGoal.ledgerSize);
            } else if (seenDrop == 2) {
                check("drop square hits when standing", hits == 1 && stat("drop_hit_dmg") > 0, "hits=" + hits + " pitOpen=" + pit);
            }
            dropCheckAt = -1;
        }
        if (t == floorCheckAt) {
            check("floor comes back", level.getBlockState(floorTop).is(Blocks.STONE), "block=" + level.getBlockState(floorTop).getBlock().getDescriptionId()
                    + " restored=" + stat("floor_restored"));
        }

        // Phase 3 once the sweeps and drops are tried.
        if (!darkSet && phase2Probed && ((seenSweep >= 3 && seenDrop >= 2 && sweepCheckAt < t && dropCheckAt < 0 && t > floorCheckAt) || t > 6000)) {
            darkSet = true;
            log("phase2 stats=" + stats() + " " + damage());
            boss.setHealth(boss.getMaxHealth() * 0.38f);
        }
        if (DreadFightGoal.pulseSerial != seenPulse) {
            seenPulse = DreadFightGoal.pulseSerial;
            Vec3 c = DreadFightGoal.pulseCentre;
            Vec3 dir = flatDir(c, new Vec3(dummy.getX(), py, dummy.getZ()));
            int end = t + 44 + 2;
            pulseHitsBefore = stat("pulse_hit");
            pulseLightBefore = stat("pulse_safe_light");
            pulseRingBefore = stat("pulse_safe_ring");
            pulseCheckAt = end;
            if (seenPulse == 1 && !DreadFightGoal.pillarsNow.isEmpty()) {
                pulseWant = "light";
                place(DreadFightGoal.pillarsNow.get(0), py, end);
            } else if (seenPulse == 2) {
                pulseWant = "ring";
                Vec3 at = c.add(dir.scale(DreadFightGoal.ringRadius));
                for (int k = 0; k < 16 && inLight(at); k++) {
                    double a = k * Math.PI / 8;
                    at = c.add(Math.cos(a) * DreadFightGoal.ringRadius, 0, Math.sin(a) * DreadFightGoal.ringRadius);
                }
                place(at, py, end);
            } else if (seenPulse == 3) {
                pulseWant = "hit";
                double r = DreadFightGoal.ringRadius + DreadFightGoal.ringHalf + 1.5;
                if (r > 18) {
                    r = Math.max(1.5, DreadFightGoal.ringRadius - DreadFightGoal.ringHalf - 1.5);
                }
                Vec3 at = c.add(dir.scale(r));
                for (int k = 0; k < 16 && inLight(at); k++) {
                    double a = k * Math.PI / 8;
                    at = c.add(Math.cos(a) * r, 0, Math.sin(a) * r);
                }
                place(at, py, end);
            } else {
                pulseWant = "";
                pulseCheckAt = -1;
            }
            log("pulse " + seenPulse + " t=" + t + " centre=" + c + " ring=" + String.format("%.2f", DreadFightGoal.ringRadius) + " pillars=" + DreadFightGoal.pillarsNow + " plan=" + pulseWant);
        }
        if (t == pulseCheckAt) {
            int hits = stat("pulse_hit") - pulseHitsBefore;
            int light = stat("pulse_safe_light") - pulseLightBefore;
            int ring = stat("pulse_safe_ring") - pulseRingBefore;
            String d = "hits=" + hits + " light=" + light + " ring=" + ring;
            switch (pulseWant) {
                case "light" -> check("pulse safe in light pillar", hits == 0 && light == 1, d);
                case "ring" -> check("pulse safe on ring", hits == 0 && ring == 1, d);
                case "hit" -> check("pulse hits outside safe areas", hits == 1 && stat("pulse_hit_dmg") > 0, d);
                default -> { }
            }
        }

        // Expert: relight at 30 percent, the Dread is out of reach again until they break.
        if (!relightSet && seenPulse >= 3 && t > pulseCheckAt && DreadFightGoal.phaseNow == 3) {
            relightSet = true;
            log("phase3 stats=" + stats() + " " + damage());
            boss.setHealth(boss.getMaxHealth() * 0.28f);
            relightAt = t;
        }
        if (relightAt > 0 && t == relightAt + 10 && !relightProbed) {
            relightProbed = true;
            check("expert relight", stat("expert_relight") == 1 && DreadFightGoal.anchorsNow.size() == 4 && !probe(level, "probe with relit anchors"),
                    "anchors=" + DreadFightGoal.anchorsNow.size());
        }
        if (relightProbed && !relitBroken && DreadFightGoal.anchorsNow.isEmpty()) {
            relitBroken = true;
            check("relit anchors broken, dread open again", stat("anchor_broken") == 8 && probe(level, "probe after relit anchors broken"),
                    "broken=" + stat("anchor_broken"));
            killAt = t + 100;
        }
        if (t == killAt) {
            log("kill stats=" + stats() + " " + damage() + " ledger=" + DreadFightGoal.ledgerSize);
            boss.hurtServer(level, level.damageSources().genericKill(), Float.MAX_VALUE);
        }
        if (killAt > 0 && t == killAt + 60) {
            List<EndCrystal> left = level.getEntitiesOfClass(EndCrystal.class, new AABB(px - 40, py - 20, pz - 40, px + 40, py + 30, pz + 40),
                    e -> e.entityTags().contains(DreadFightGoal.TAG_ANCHOR));
            check("cleanup after death", left.isEmpty() && DreadFightGoal.ledgerSize == 0 && !boss.isAlive(),
                    "anchorsLeft=" + left.size() + " ledger=" + DreadFightGoal.ledgerSize + " alive=" + boss.isAlive());
            check("no stray damage", strayLoss < 0.01, damage());
            log("END t=" + t + " passes=" + passes + " fails=" + fails + " stats=" + stats() + " " + damage());
            done = true;
            server.halt(false);
            return;
        }
        if (t == 12000) {
            log("END t=" + t + " TIMEOUT passes=" + passes + " fails=" + fails + " phase=" + DreadFightGoal.phaseNow + " stats=" + stats() + " " + damage());
            done = true;
            server.halt(false);
            return;
        }

        if (dummy != null && boss.isAlive()) {
            if (t > holdUntil) {
                stand = new Vec3(px + 5, py, pz + 1);
                standY = py;
            }
            dummy.snapTo(stand.x, standY, stand.z, 0, 0);
            try {
                java.lang.reflect.Field f = Mob.class.getDeclaredField("target");
                f.setAccessible(true);
                f.set(boss, dummy);
            } catch (ReflectiveOperationException e) {
                boss.setTarget(dummy);
            }
        }
    }
}
