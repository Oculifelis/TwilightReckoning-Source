package dev.twilightreckoning.boss.bogbrute;

import dev.twilightreckoning.boss.Telegraph;
import dev.twilightreckoning.boss.lich.LichRework;
import dev.twilightreckoning.boss.newboss.NewBossFightGoal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Bog brute fight, "sunken ruin".
 * <ul>
 * <li>Slams crack the ground along a marked line first; up close a marked stomp ring.</li>
 * <li>Helpers climb out of the bog at marked, bubbling spots, never more than three at once.</li>
 * <li>At half health its belly bursts (marked ring) into fly swarms that chase players. The swamp's fire jets erupt on a
 * marked cycle and burn any swarm caught in them (and any player standing in them).</li>
 * <li>Expert, low health: it tears its stitches and swings its loose arm in wide marked sweeps.</li>
 * </ul>
 */
public final class BogBruteFightGoal extends NewBossFightGoal<BogBruteEntity> {
    public static final Stats STATS = new Stats();
    /** Live fly swarms, read by the headless check. */
    public static volatile int liveSwarms;

    /** Order is synced to the client as the move number; the model reads it, so add new moves at the end. */
    private enum Act { WALK, SLAM_MARK, STOMP_MARK, CALL_MARK, BURST_MARK, SWEEP_MARK }

    private static final class Swarm {
        Vec3 pos;
        final Map<UUID, Integer> bit = new HashMap<>();

        Swarm(Vec3 pos) {
            this.pos = pos;
        }
    }

    private Act act = Act.WALK;
    private int actT;
    private int attackCd = 50;
    private int callCd = 160;
    private int leakCd;
    private int next;
    private Vec3 laneA;
    private Vec3 laneB;
    private Vec3 stompAt;
    private double sweepA0;
    private double sweepA1;
    private final List<Vec3> callSpots = new ArrayList<>();
    private final List<UUID> helpers = new ArrayList<>();
    private final List<Swarm> swarms = new ArrayList<>();
    private List<Vec3> jets;
    private int jetT;

    public BogBruteFightGoal(BogBruteEntity boss) {
        super(boss, STATS);
    }

    @Override
    public boolean canUse() {
        LivingEntity t = boss.getTarget();
        return t != null && t.isAlive();
    }

    @Override
    public boolean canContinueToUse() {
        return canUse() || act == Act.BURST_MARK;
    }

    @Override
    public void stop() {
        hold();
        if (act != Act.BURST_MARK) {
            act = Act.WALK;
        }
    }

    /** The belly burst is the only act that makes the Bog Brute untouchable. */
    public boolean isBursting() {
        return act == Act.BURST_MARK;
    }

    private boolean torn(ServerLevel level) {
        return boss.flag(BogBruteEntity.F_TORN);
    }

    private double pace(ServerLevel level) {
        double p = boss.flag(BogBruteEntity.F_BURST) ? n("phase2_pace", 0.85) : 1.0;
        return torn(level) ? p * n("torn_pace", 0.8) : p;
    }

    private double floorY() {
        return boss.getY();
    }

    @Override
    public void tick() {
        if (!(boss.level() instanceof ServerLevel level)) {
            return;
        }
        boss.setAnim(act.ordinal());
        t++;
        actT++;
        if (jets == null) {
            jets = findJets(level);
        }
        tickJets(level);
        tickSwarms(level);
        countHelpers(level);
        LivingEntity target = boss.getTarget();
        if (act == Act.WALK) {
            if (!boss.flag(BogBruteEntity.F_BURST) && healthFrac() <= n("burst_at", 0.5)) {
                Telegraph.phase(level, boss);
                beginBurst();
            } else if (!torn(level) && expert(level) && healthFrac() <= n("torn_at", 0.3)) {
                boss.setFlag(BogBruteEntity.F_TORN, true);
                stat("torn");
                Telegraph.phase(level, boss);
                level.sendParticles(ParticleTypes.ITEM_SLIME, boss.getX(), boss.getY() + 2.4, boss.getZ(), 30, 0.6, 0.6, 0.6, 0.1);
            }
        }
        switch (act) {
            case WALK -> tickWalk(level, target);
            case SLAM_MARK -> tickSlam(level);
            case STOMP_MARK -> tickStomp(level);
            case CALL_MARK -> tickCall(level, target);
            case BURST_MARK -> tickBurst(level);
            case SWEEP_MARK -> tickSweep(level);
        }
    }

    // ---- Walking and picking a move -------------------------------------------------------------------------------

    private void tickWalk(ServerLevel level, LivingEntity target) {
        if (target == null) {
            hold();
            return;
        }
        double d = boss.distanceTo(target);
        if (d > 3.0 && (t % 10 == 0 || boss.getNavigation().isDone())) {
            boss.getNavigation().moveTo(target, n("walk_speed", 1.0));
        }
        boss.getLookControl().setLookAt(target, 10, 10);
        if (boss.flag(BogBruteEntity.F_BURST) && swarms.size() < (int) n("swarm_cap", 3) && --leakCd <= 0) {
            // Below half health the open belly keeps leaking flies, up to the cap.
            swarms.add(new Swarm(boss.position().add(0, 1.6, 0)));
            stat("swarm_leak");
            leakCd = (int) n("swarm_leak_ticks", 300);
        }
        if (--callCd <= 0 && helpers.size() < helperCap()) {
            beginCall(level, target);
            return;
        }
        if (--attackCd > 0) {
            return;
        }
        if (torn(level) && next % 2 == 0) {
            beginSweep(target);
        } else if (d <= n("stomp_trigger", 4.0)) {
            beginStomp();
        } else if (d <= n("slam_length", 10) + 1) {
            beginSlam(target);
        } else {
            attackCd = 10;
            return;
        }
        next++;
    }

    private int helperCap() {
        // Hard cap of three, whatever the tuning says.
        return Math.min(3, (int) n("helper_cap", 3));
    }

    private void endAttack(ServerLevel level) {
        act = Act.WALK;
        actT = 0;
        hitThisAct.clear();
        attackCd = (int) (n("attack_gap", 45) * pace(level));
    }

    // ---- Slam crack line ------------------------------------------------------------------------------------------

    private void beginSlam(LivingEntity target) {
        Vec3 dir = flatTo(boss.position(), target.position());
        laneA = boss.position().add(dir.scale(0.8));
        laneB = laneA.add(dir.scale(n("slam_length", 10)));
        face(dir);
        hold();
        act = Act.SLAM_MARK;
        actT = 0;
        hitThisAct.clear();
        stat("slam_mark");
    }

    private void tickSlam(ServerLevel level) {
        hold();
        int warn = warn(n("slam_warn", 42) * pace(level), n("slam_damage", 9));
        double half = n("slam_half", 1.0);
        if (actT < warn && actT % 3 == 1) {
            lane(level, laneA, laneB, half, Telegraph.WARN);
        }
        if (actT == warn) {
            stat("slam");
            Vec3 d = laneB.subtract(laneA);
            BlockPos under = BlockPos.containing(boss.position()).below();
            BlockParticleOption crack = new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(under).isAir() ? Blocks.MUD.defaultBlockState() : level.getBlockState(under));
            for (double s = 0; s <= 1.0; s += 0.1) {
                Vec3 q = laneA.add(d.scale(s));
                level.sendParticles(crack, q.x, q.y + 0.2, q.z, 6, half * 0.5, 0.2, half * 0.5, 0.1);
            }
            for (LivingEntity p : victims(level)) {
                if (onFloor(p, laneA.y, 2.0) && segDist(p, laneA, laneB) <= half + margin()) {
                    hurt(level, p, n("slam_damage", 9), boss.position(), n("slam_push", 0.8), "slam_hit");
                }
            }
        }
        if (actT >= warn + 10) {
            endAttack(level);
        }
    }

    // ---- Stomp ring -----------------------------------------------------------------------------------------------

    private void beginStomp() {
        stompAt = boss.position();
        hold();
        act = Act.STOMP_MARK;
        actT = 0;
        stat("stomp_mark");
    }

    private void tickStomp(ServerLevel level) {
        hold();
        int warn = warn(n("stomp_warn", 30) * pace(level), n("stomp_damage", 7));
        double r = n("stomp_radius", 3.5);
        if (actT < warn && actT % 3 == 1) {
            Telegraph.circle(level, stompAt, r, (double) actT / warn, Telegraph.WARN);
        }
        if (actT == warn) {
            stat("stomp");
            Telegraph.burst(level, stompAt, r, Telegraph.WARN);
            for (LivingEntity p : victims(level)) {
                if (onFloor(p, stompAt.y, 1.5) && flatDist(p, stompAt) <= r + margin()) {
                    hurt(level, p, n("stomp_damage", 7), stompAt, n("stomp_push", 1.0), "stomp_hit");
                }
            }
        }
        if (actT >= warn + 8) {
            endAttack(level);
        }
    }

    // ---- Helpers --------------------------------------------------------------------------------------------------

    private void countHelpers(ServerLevel level) {
        helpers.removeIf(id -> {
            Entity e = level.getEntity(id);
            return e == null || !e.isAlive();
        });
    }

    private void beginCall(ServerLevel level, LivingEntity target) {
        callSpots.clear();
        int want = Math.min((int) n("helpers_per_call", 2), helperCap() - helpers.size());
        for (int i = 0; i < want; i++) {
            double a = boss.getRandom().nextDouble() * Math.PI * 2;
            double r = 3 + boss.getRandom().nextDouble() * 3;
            // Mud and soul sand sit a little low, so start from the rounded feet height and allow one step up or down.
            BlockPos base = BlockPos.containing(boss.getX() + Math.cos(a) * r, Math.floor(boss.getY() + 0.5), boss.getZ() + Math.sin(a) * r);
            for (int dy : new int[] {0, 1, -1}) {
                BlockPos p = base.above(dy);
                if (level.getBlockState(p).getCollisionShape(level, p).isEmpty()
                        && level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty()
                        && !level.getBlockState(p.below()).getCollisionShape(level, p.below()).isEmpty()) {
                    callSpots.add(new Vec3(p.getX() + 0.5, p.getY(), p.getZ() + 0.5));
                    break;
                }
            }
        }
        callCd = (int) (n("call_interval", 400) * pace(level));
        if (callSpots.isEmpty()) {
            stat("call_no_room");
            return;
        }
        hold();
        act = Act.CALL_MARK;
        actT = 0;
        stat("call_mark");
    }

    private void tickCall(ServerLevel level, LivingEntity target) {
        hold();
        int warn = (int) n("call_warn", 40);
        if (actT < warn && actT % 3 == 1) {
            for (Vec3 c : callSpots) {
                Telegraph.circle(level, c, 0.8, (double) actT / warn, Telegraph.RUNE);
                level.sendParticles(ParticleTypes.BUBBLE_POP, c.x, c.y + 0.1, c.z, 4, 0.4, 0.05, 0.4, 0.02);
                level.sendParticles(ParticleTypes.SPLASH, c.x, c.y + 0.1, c.z, 4, 0.4, 0.05, 0.4, 0.02);
            }
        }
        if (actT == warn) {
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse(text("helper_entity", "minecraft:drowned")));
            for (Vec3 c : callSpots) {
                if (helpers.size() >= helperCap()) {
                    break;
                }
                Entity e = type.create(level, EntitySpawnReason.MOB_SUMMONED);
                if (!(e instanceof Mob mob)) {
                    if (e != null) {
                        e.discard();
                    }
                    continue;
                }
                mob.snapTo(c.x, c.y, c.z, boss.getRandom().nextFloat() * 360, 0);
                mob.finalizeSpawn(level, level.getCurrentDifficultyAt(BlockPos.containing(c)), EntitySpawnReason.MOB_SUMMONED, null);
                mob.addTag(BogBruteEntity.TAG_HELPER);
                mob.setPersistenceRequired();
                if (target != null) {
                    mob.setTarget(target);
                }
                level.addFreshEntity(mob);
                helpers.add(mob.getUUID());
                stat("helper");
                level.sendParticles(ParticleTypes.SPLASH, c.x, c.y + 0.5, c.z, 20, 0.4, 0.4, 0.4, 0.1);
            }
            STATS.counts.merge("helpers_max", helpers.size(), Integer::max);
        }
        if (actT >= warn + 5) {
            endAttack(level);
        }
    }

    void clearHelpers(ServerLevel level) {
        for (UUID id : helpers) {
            Entity e = level.getEntity(id);
            if (e != null) {
                e.discard();
            }
        }
        helpers.clear();
        swarms.clear();
        liveSwarms = 0;
    }

    public int helperCount() {
        return helpers.size();
    }

    // ---- Belly burst and fly swarms -------------------------------------------------------------------------------

    private void beginBurst() {
        boss.setFlag(BogBruteEntity.F_BURST, true);
        boss.addTag(LichRework.TAG_UNTOUCHABLE);
        stompAt = boss.position();
        hold();
        act = Act.BURST_MARK;
        actT = 0;
        stat("burst_mark");
    }

    private void tickBurst(ServerLevel level) {
        hold();
        int warn = warn(n("burst_warn", 38), n("burst_damage", 5));
        double r = n("burst_radius", 3.0);
        if (actT < warn && actT % 3 == 1) {
            Telegraph.circle(level, stompAt, r, (double) actT / warn, Telegraph.WARN);
            level.sendParticles(ParticleTypes.ITEM_SLIME, boss.getX(), boss.getY() + 1.6, boss.getZ(), 3, 0.4, 0.3, 0.4, 0.02);
        }
        if (actT == warn) {
            stat("burst");
            Telegraph.burst(level, stompAt, r, Telegraph.WARN);
            for (LivingEntity p : victims(level)) {
                if (onFloor(p, stompAt.y, 2.0) && flatDist(p, stompAt) <= r + margin()) {
                    hurt(level, p, n("burst_damage", 5), stompAt, n("burst_push", 0.8), "burst_hit");
                }
            }
            int count = (int) n("burst_swarms", 2);
            for (int i = 0; i < count && swarms.size() < (int) n("swarm_cap", 3); i++) {
                swarms.add(new Swarm(boss.position().add((i - 0.5) * 1.2, 1.6, 0)));
                stat("swarm");
            }
            leakCd = (int) n("swarm_leak_ticks", 300);
        }
        if (actT >= warn + 10) {
            boss.removeTag(LichRework.TAG_UNTOUCHABLE);
            endAttack(level);
        }
    }

    private void tickSwarms(ServerLevel level) {
        liveSwarms = swarms.size();
        if (swarms.isEmpty()) {
            return;
        }
        double r = n("swarm_radius", 1.2);
        double speed = n("swarm_speed", 0.12);
        int every = (int) n("swarm_bite_ticks", 20);
        List<LivingEntity> vs = victims(level);
        for (Swarm s : swarms) {
            LivingEntity near = null;
            double best = Double.MAX_VALUE;
            for (LivingEntity p : vs) {
                double d = p.position().add(0, 1.0, 0).distanceToSqr(s.pos);
                if (d < best) {
                    best = d;
                    near = p;
                }
            }
            if (near != null) {
                Vec3 want = near.position().add(0, 1.0, 0).subtract(s.pos);
                double len = want.length();
                if (len > 1.0e-3) {
                    s.pos = s.pos.add(want.scale(Math.min(speed, len) / len));
                }
            }
            level.sendParticles(ParticleTypes.SMOKE, s.pos.x, s.pos.y, s.pos.z, 3, r * 0.4, r * 0.4, r * 0.4, 0.0);
            level.sendParticles(ParticleTypes.MYCELIUM, s.pos.x, s.pos.y, s.pos.z, 4, r * 0.5, r * 0.5, r * 0.5, 0.0);
            if (t % 5 == 0) {
                // Its reach on the floor: a body touching this ring gets bitten.
                Telegraph.circle(level, new Vec3(s.pos.x, Math.floor(s.pos.y - 1.0), s.pos.z), r, 1.0, Telegraph.WARN);
            }
            AABB box = new AABB(s.pos, s.pos).inflate(r);
            for (LivingEntity p : vs) {
                Integer last = s.bit.get(p.getUUID());
                if ((last == null || t - last >= every) && p.getBoundingBox().intersects(box)) {
                    s.bit.put(p.getUUID(), t);
                    hurt(level, p, n("swarm_damage", 2), null, 0, "swarm_hit");
                }
            }
        }
    }

    // ---- Fire jets ------------------------------------------------------------------------------------------------

    private List<Vec3> findJets(ServerLevel level) {
        List<Vec3> out = new ArrayList<>();
        int rad = (int) n("jet_search", 20);
        BlockPos h = BlockPos.containing(boss.home());
        Block jet = BuiltInRegistries.BLOCK.getValue(Identifier.parse("twilightforest:fire_jet"));
        Block encased = BuiltInRegistries.BLOCK.getValue(Identifier.parse("twilightforest:encased_fire_jet"));
        for (BlockPos p : BlockPos.betweenClosed(h.offset(-rad, -3, -rad), h.offset(rad, 3, rad))) {
            BlockState s = level.getBlockState(p);
            if ((jet != Blocks.AIR && s.is(jet)) || (encased != Blocks.AIR && s.is(encased))) {
                out.add(new Vec3(p.getX() + 0.5, p.getY() + 1, p.getZ() + 0.5));
                if (out.size() >= 12) {
                    break;
                }
            }
        }
        if (out.isEmpty()) {
            // No jets in reach: four vents in a ring round the arena.
            double r = n("vent_radius", 8);
            for (int i = 0; i < 4; i++) {
                double a = Math.PI / 4 + i * Math.PI / 2;
                out.add(new Vec3(h.getX() + 0.5 + Math.cos(a) * r, boss.home().y, h.getZ() + 0.5 + Math.sin(a) * r));
            }
        }
        STATS.counts.put("jets", out.size());
        return out;
    }

    private void tickJets(ServerLevel level) {
        int cycle = (int) n("jet_interval", 120);
        int warn = warn(n("jet_warn", 38), n("jet_damage", 4));
        int burn = (int) n("jet_burn", 20);
        double r = n("jet_radius", 1.5);
        jetT = (jetT + 1) % cycle;
        if (jetT % 20 == 0) {
            for (Vec3 j : jets) {
                level.sendParticles(ParticleTypes.SMOKE, j.x, j.y + 0.1, j.z, 2, 0.2, 0.05, 0.2, 0.01);
            }
        }
        int start = cycle - warn - burn;
        if (jetT >= start && jetT < start + warn && (jetT - start) % 3 == 0) {
            for (Vec3 j : jets) {
                Telegraph.circle(level, j, r, (double) (jetT - start) / warn, Telegraph.WARN);
            }
        }
        if (jetT >= start + warn) {
            if (jetT == start + warn) {
                stat("jet");
            }
            if ((jetT - start - warn) % 3 == 0) {
                // Keep the burning vents marked while they burn.
                for (Vec3 j : jets) {
                    Telegraph.circle(level, j, r, 1.0, Telegraph.WARN);
                }
            }
            for (Vec3 j : jets) {
                level.sendParticles(ParticleTypes.FLAME, j.x, j.y + 1.2, j.z, 6, r * 0.3, 1.0, r * 0.3, 0.02);
                for (int i = swarms.size() - 1; i >= 0; i--) {
                    Swarm s = swarms.get(i);
                    double dx = s.pos.x - j.x;
                    double dz = s.pos.z - j.z;
                    if (Math.sqrt(dx * dx + dz * dz) <= r + n("swarm_radius", 1.2) && s.pos.y < j.y + 4) {
                        level.sendParticles(ParticleTypes.LAVA, s.pos.x, s.pos.y, s.pos.z, 8, 0.4, 0.4, 0.4, 0.0);
                        swarms.remove(i);
                        stat("swarm_burned");
                    }
                }
                if ((jetT - start - warn) % 10 == 0) {
                    for (LivingEntity p : victims(level)) {
                        if (onFloor(p, j.y, 3.0) && flatDist(p, j) <= r + margin()) {
                            hurt(level, p, n("jet_damage", 4), null, 0, "jet_hit");
                            p.igniteForSeconds((float) n("jet_fire_seconds", 3));
                        }
                    }
                }
            }
        }
    }

    // ---- Expert: torn arm sweep -----------------------------------------------------------------------------------

    private void beginSweep(LivingEntity target) {
        Vec3 d = flatTo(boss.position(), target.position());
        double mid = Math.atan2(d.z, d.x);
        double half = Math.toRadians(n("sweep_degrees", 220)) / 2;
        sweepA0 = mid - half;
        sweepA1 = mid + half;
        stompAt = boss.position();
        hold();
        face(d);
        act = Act.SWEEP_MARK;
        actT = 0;
        stat("sweep_mark");
    }

    private void tickSweep(ServerLevel level) {
        hold();
        int warn = warn(n("sweep_warn", 40), n("sweep_damage", 10));
        double r = n("sweep_radius", 7);
        if (actT < warn && actT % 3 == 1) {
            Telegraph.sector(level, stompAt, sweepA0, sweepA1, 0, r, Telegraph.WARN);
        }
        if (actT == warn) {
            stat("sweep");
            for (LivingEntity p : victims(level)) {
                double d = flatDist(p, stompAt);
                if (!onFloor(p, stompAt.y, 2.5) || d > r + margin()) {
                    continue;
                }
                double a = Math.atan2(p.getZ() - stompAt.z, p.getX() - stompAt.x);
                double pad = d < 0.5 ? Math.PI : Math.asin(Math.min(1, margin() / d));
                double rel = a - sweepA0;
                rel = ((rel % (Math.PI * 2)) + Math.PI * 2) % (Math.PI * 2);
                double span = sweepA1 - sweepA0;
                if (rel <= span + pad || rel >= Math.PI * 2 - pad) {
                    hurt(level, p, n("sweep_damage", 10), stompAt, n("sweep_push", 1.4), "sweep_hit");
                }
            }
            for (double a = sweepA0; a <= sweepA1; a += 0.3) {
                level.sendParticles(ParticleTypes.SWEEP_ATTACK, stompAt.x + Math.cos(a) * r * 0.6, stompAt.y + 1.2, stompAt.z + Math.sin(a) * r * 0.6, 1, 0, 0, 0, 0);
            }
        }
        if (actT >= warn + 10) {
            endAttack(level);
        }
    }
}
