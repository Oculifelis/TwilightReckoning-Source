package dev.twilightreckoning.boss.urghast;

import dev.twilightreckoning.boss.BossTuning;
import dev.twilightreckoning.boss.Telegraph;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import twilightforest.entity.boss.UrGhast;
import twilightforest.init.TFSounds;

/**
 * The reworked Ur-Ghast. It holds its target for as long as that player stays in the arena, seen or not, and every
 * hit it deals is marked on the floor first at the exact size of the hit area. Phase 1 it circles high and picks
 * among ember barrages (staggered circles), tear lanes (a sweeping strip) and breath wedges, never the same attack
 * twice in a row. At 66% health it throws a tantrum: it rises, cannot be hurt, calls ghastlings to the traps and
 * rains tears on every arena sector but one marked safe sector, then sinks down weary for a punish window. Phase 2
 * it drops into the tower, flies lower and adds fire pillars. At 33% a longer tantrum, then phase 3 adds a marked
 * body dive and shorter wind-ups. Expert (tuning "expert_mode"): at 15% a last grief of alternating ring eruptions,
 * a long collapse, then every attack is followed by a marked echo. TF's ghast traps still pull it down; a trap ends
 * a tantrum. TF's own damage-counted tantrum and its unmarked tear damage are held off.
 */
public final class UrGhastFightGoal extends Goal {
    /** Counters for the headless check. */
    public static final Map<String, Integer> STATS = new ConcurrentHashMap<>();
    /** True while this goal is dealing damage, so the headless check can tell marked hits from any other damage. */
    public static volatile boolean dealing;
    /** A floor point inside the latest marked safe zone of a tantrum or grief. For the headless check. */
    public static volatile Vec3 lastSafe;
    /** Name of the running act, for the headless check. */
    public static volatile String current = "NONE";

    private static Field trapField;
    private static boolean trapFieldTried;
    private static Field phaseField;
    private static boolean phaseFieldTried;

    private enum Act { NONE, BARRAGE, LANE, SWEEP, PILLARS, DIVE, ECHO, TANTRUM, GRIEF }

    private enum Step { WARN, STRIKE, EXPOSED }

    private final UrGhast boss;
    private boolean ready;
    private Vec3 centre = Vec3.ZERO;
    private double groundY;
    private LivingEntity prey;
    private int cd = 60;
    private Act lastPick = Act.NONE;
    // ---- running act
    private Act act = Act.NONE;
    private Step step = Step.WARN;
    private int t;
    private double scale = 1.0;
    private int warn;
    private final List<Vec3> spots = new ArrayList<>();
    private boolean[] struck = new boolean[0];
    private final List<Vec3> lanes = new ArrayList<>();
    private final List<Vec3> laneStarts = new ArrayList<>();
    private double[] fronts = new double[0];
    private double len;
    private double hw;
    private Vec3 start = Vec3.ZERO;
    private double aim;
    private final Set<UUID> hit = new HashSet<>();
    // ---- tantrum and grief
    private int waves;
    private int wave = -1;
    private int safeSector = -1;
    private double rot;
    private boolean weary;

    public UrGhastFightGoal(UrGhast boss) {
        this.boss = boss;
        // Active attacks are not saved. Clear a saved tantrum shield.
        boss.removeTag(UrGhastRework.TAG_UNTOUCHABLE);
        this.setFlags(EnumSet.of(Flag.MOVE));
    }

    private static double n(String key, double fallback) {
        return BossTuning.num(UrGhastRework.NAME, key, fallback);
    }

    private static void stat(String key) {
        STATS.merge(key, 1, Integer::sum);
    }

    @Override
    public boolean canUse() {
        return boss.isAlive();
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void stop() {
        boss.removeTag(UrGhastRework.TAG_UNTOUCHABLE);
        boss.setCharging(false);
        act = Act.NONE;
        current = "NONE";
    }

    private static boolean expert(ServerLevel level) {
        String mode = BossTuning.text(UrGhastRework.NAME, "expert_mode", "hard");
        return mode.equals("always") || (mode.equals("hard") && level.getDifficulty() == Difficulty.HARD);
    }

    private boolean has(String tag) {
        return boss.entityTags().contains(tag);
    }

    /** Pushes TF's damage-to-next-tantrum counter out of reach, so even one big hit cannot start TF's own tantrum. */
    private void holdOffPhaseCounter() {
        if (!phaseFieldTried) {
            phaseFieldTried = true;
            try {
                phaseField = UrGhast.class.getDeclaredField("damageUntilNextPhase");
                phaseField.setAccessible(true);
            } catch (ReflectiveOperationException | RuntimeException e) {
                phaseField = null;
            }
        }
        if (phaseField != null) {
            try {
                phaseField.setFloat(boss, 1.0e9f);
                return;
            } catch (IllegalAccessException | RuntimeException e) {
                phaseField = null;
            }
        }
        boss.resetDamageUntilNextPhase();
    }

    /** TF's ghast trap counts down a private timer while it holds the Ur-Ghast. */
    private boolean trapped() {
        if (!trapFieldTried) {
            trapFieldTried = true;
            try {
                trapField = UrGhast.class.getDeclaredField("inTrapCounter");
                trapField.setAccessible(true);
            } catch (ReflectiveOperationException | RuntimeException e) {
                trapField = null;
            }
        }
        if (trapField == null) {
            return false;
        }
        try {
            return trapField.getInt(boss) > 0;
        } catch (IllegalAccessException e) {
            return false;
        }
    }

    /** Top of the first solid block at or below fromY, so markers sit on the real floor. */
    private static double floorAt(ServerLevel level, double x, double z, double fromY, int depth) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(Mth.floor(x), Mth.floor(fromY + 0.5), Mth.floor(z));
        for (int i = 0; i < depth; i++) {
            BlockState s = level.getBlockState(m);
            VoxelShape shape = s.getCollisionShape(level, m);
            if (!shape.isEmpty()) {
                return m.getY() + shape.max(Direction.Axis.Y);
            }
            m.move(0, -1, 0);
        }
        return fromY;
    }

    private void setupHome(ServerLevel level) {
        if (boss.getRestrictionPoint() == null) {
            double floor = floorAt(level, boss.getX(), boss.getZ(), boss.getY(), 48);
            boss.setRestrictionPoint(GlobalPos.of(level.dimension(), BlockPos.containing(boss.getX(), floor, boss.getZ())));
        }
        BlockPos h = boss.getRestrictionPoint().pos();
        groundY = floorAt(level, h.getX() + 0.5, h.getZ() + 0.5, h.getY() + 1, 16);
        centre = new Vec3(h.getX() + 0.5, groundY, h.getZ() + 0.5);
    }

    private double flatDist(Vec3 a, double x, double z) {
        double dx = x - a.x;
        double dz = z - a.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    private void steer(Vec3 dest, double maxSpeed) {
        Vec3 d = dest.subtract(boss.position());
        if (d.length() > maxSpeed) {
            d = d.normalize().scale(maxSpeed);
        }
        boss.setDeltaMovement(d);
        boss.hurtMarked = true;
    }

    private void hold() {
        boss.setDeltaMovement(Vec3.ZERO);
        boss.hurtMarked = true;
    }

    private int phase() {
        return has(UrGhastRework.TAG_TANTRUM2) ? 3 : has(UrGhastRework.TAG_TANTRUM1) ? 2 : 1;
    }

    private double hoverY() {
        return groundY + (phase() == 1 ? n("sky_height", 10) : n("tower_height", 5));
    }

    // ================================================================ target

    private boolean valid(ServerLevel level, LivingEntity e) {
        if (e == null || !e.isAlive() || e.level() != level) {
            return false;
        }
        if (e instanceof Player p && (p.isSpectator() || p.isCreative())) {
            return false;
        }
        return flatDist(centre, e.getX(), e.getZ()) <= n("leash_radius", 40)
                && e.getY() >= groundY - n("leash_below", 8) && e.getY() <= groundY + 48;
    }

    /** Keeps the target while it stays in the arena, seen or not; TF's trap and tantrum code clears it every tick. */
    private LivingEntity holdTarget(ServerLevel level) {
        LivingEntity cur = boss.getTarget();
        if (valid(level, cur)) {
            prey = cur;
            return prey;
        }
        if (valid(level, prey)) {
            boss.setTarget(prey);
            stat("target_restored");
            return prey;
        }
        prey = null;
        double best = Double.MAX_VALUE;
        for (Player p : level.players()) {
            if (valid(level, p)) {
                double d = p.distanceToSqr(boss);
                if (d < best) {
                    best = d;
                    prey = p;
                }
            }
        }
        if (prey != null) {
            stat("target_acquired");
        }
        boss.setTarget(prey);
        return prey;
    }

    private List<Player> victims(ServerLevel level) {
        List<Player> out = new ArrayList<>();
        for (Player p : level.players()) {
            if (!p.isSpectator() && !p.isCreative() && p.isAlive() && flatDist(centre, p.getX(), p.getZ()) < 64) {
                out.add(p);
            }
        }
        if (prey instanceof Player p && !out.contains(p) && p.level() == level && p.isAlive()) {
            out.add(p);
        }
        return out;
    }

    private void hurt(ServerLevel level, Player p, double damage, Vec3 from, String key) {
        dealing = true;
        try {
            p.hurtServer(level, boss.damageSources().mobAttack(boss), (float) damage);
        } finally {
            dealing = false;
        }
        if (from != null) {
            Vec3 push = new Vec3(p.getX() - from.x, 0, p.getZ() - from.z);
            if (push.lengthSqr() > 1.0e-4) {
                push = push.normalize();
                p.knockback(0.6, -push.x, -push.z);
            }
        }
        stat(key);
        stat("hit_total");
    }

    private static boolean inHeight(Player p, double lowY, double highY) {
        return p.getY() < highY && p.getY() + p.getBbHeight() > lowY;
    }

    private boolean once(Player p, int index) {
        UUID key = new UUID(p.getUUID().getMostSignificantBits(), p.getUUID().getLeastSignificantBits() + index);
        return hit.add(key);
    }

    // ================================================================ markers

    /** Ring on the floor drawn as short Telegraph lines, so it glows and a red ring counts as a warning. */
    private static void ring(ServerLevel level, Vec3 c, double r, int color) {
        int n = Math.max(12, (int) (r * 2));
        Vec3 prev = null;
        for (int i = 0; i <= n; i++) {
            double a = Math.PI * 2 * i / n;
            Vec3 p = new Vec3(c.x + Math.cos(a) * r, c.y, c.z + Math.sin(a) * r);
            if (prev != null) {
                Telegraph.line(level, prev, p, color);
            }
            prev = p;
        }
    }

    /** Ring band between rIn and rOut: both edges plus a middle line. */
    private static void band(ServerLevel level, Vec3 c, double rIn, double rOut, int color) {
        if (rIn > 0.05) {
            ring(level, c, rIn, color);
        }
        ring(level, c, rOut, color);
        ring(level, c, (rIn + rOut) / 2, color);
    }

    private static void rect(ServerLevel level, Vec3 a, Vec3 d, double length, double half, int color) {
        Telegraph.lane(level, a, a.add(d.scale(length)), half, color);
    }

    /** Square outline of the Ur-Ghast's own footprint (its hitbox is a square box). */
    private static void square(ServerLevel level, Vec3 c, double half, int color) {
        rect(level, new Vec3(c.x - half, c.y + 0.02, c.z), new Vec3(1, 0, 0), half * 2, half, color);
    }

    private Vec3 mouth() {
        return boss.position().add(0, boss.getBbHeight() * 0.35, 0);
    }

    /** Embers falling from the mouth onto a mark, arriving when the mark strikes. */
    private void fallTrail(ServerLevel level, Vec3 to, int ticksLeft, boolean tears) {
        if (ticksLeft < 0 || ticksLeft > 8) {
            return;
        }
        Vec3 from = mouth();
        double f = 1.0 - ticksLeft / 8.0;
        Vec3 p = from.add(to.subtract(from).scale(f));
        level.sendParticles(tears ? ParticleTypes.FALLING_WATER : ParticleTypes.FLAME, p.x, p.y, p.z, 4, 0.3, 0.3, 0.3, 0.01);
        if (!tears) {
            level.sendParticles(ParticleTypes.LARGE_SMOKE, p.x, p.y + 0.5, p.z, 1, 0.2, 0.2, 0.2, 0.0);
        }
    }

    // ================================================================ tick

    @Override
    public void tick() {
        if (!(boss.level() instanceof ServerLevel level) || !boss.isAlive()) {
            return;
        }
        if (!ready) {
            ready = true;
            setupHome(level);
        }
        boss.noPhysics = true;
        // TF counts damage into its own tantrum, which clears the target and rains unmarked tears; hold it off.
        holdOffPhaseCounter();
        if (boss.isInTantrum()) {
            boss.setInTantrum(false);
            stat("tf_tantrum_blocked");
        }
        LivingEntity target = holdTarget(level);
        if (trapped()) {
            onTrapped();
        } else if (act == Act.NONE) {
            idle(level, target);
        } else {
            t++;
            tickAct(level, target);
        }
        // TF's no-clip move control keeps steering at its last wanted point; ask it for nothing.
        boss.getMoveControl().setWantedPosition(boss.getX() + 1, boss.getY(), boss.getZ(), 0.0);
    }

    /** A ghast trap has hold of it: drop the attack, end a tantrum, and let the trap pull. */
    private void onTrapped() {
        stat("trapped_ticks");
        if (act != Act.NONE) {
            if (act == Act.TANTRUM || act == Act.GRIEF) {
                stat("trap_ended_" + act.name().toLowerCase());
            }
            boss.removeTag(UrGhastRework.TAG_UNTOUCHABLE);
            boss.setCharging(false);
            act = Act.NONE;
            current = "NONE";
            cd = 40;
        }
    }

    private void orbit() {
        int ph = phase();
        double r = ph == 1 ? n("sky_orbit_radius", 6) : n("tower_orbit_radius", 8);
        double a = Math.toRadians(boss.tickCount * n("orbit_degrees_per_tick", 0.8));
        Vec3 dest = new Vec3(centre.x + Math.cos(a) * r, hoverY() + Math.sin(boss.tickCount / 20.0) * 0.6, centre.z + Math.sin(a) * r);
        steer(dest, n("orbit_speed", 0.3));
    }

    private void idle(ServerLevel level, LivingEntity target) {
        orbit();
        if (target == null) {
            return;
        }
        float frac = boss.getHealth() / boss.getMaxHealth();
        if (!has(UrGhastRework.TAG_TANTRUM1) && frac <= n("tantrum1_health", 0.66)) {
            boss.addTag(UrGhastRework.TAG_TANTRUM1);
            stat("phase2");
            Telegraph.phase(level, boss);
            begin(level, Act.TANTRUM, target);
            return;
        }
        if (!has(UrGhastRework.TAG_TANTRUM2) && frac <= n("tantrum2_health", 0.33)) {
            boss.addTag(UrGhastRework.TAG_TANTRUM2);
            stat("phase3");
            Telegraph.phase(level, boss);
            begin(level, Act.TANTRUM, target);
            return;
        }
        if (expert(level) && has(UrGhastRework.TAG_TANTRUM2) && !has(UrGhastRework.TAG_GRIEF) && frac <= n("expert_health", 0.15)) {
            boss.addTag(UrGhastRework.TAG_GRIEF);
            Telegraph.phase(level, boss);
            begin(level, Act.GRIEF, target);
            return;
        }
        if (--cd > 0) {
            return;
        }
        List<Act> pool = new ArrayList<>(List.of(Act.BARRAGE, Act.LANE, Act.SWEEP));
        if (phase() >= 2) {
            pool.add(Act.PILLARS);
        }
        if (phase() >= 3) {
            pool.add(Act.DIVE);
        }
        if (pool.size() > 1) {
            pool.remove(lastPick);
        }
        Act pick = pool.get(boss.getRandom().nextInt(pool.size()));
        lastPick = pick;
        begin(level, pick, target);
    }

    /** Wind-up after the phase 3 and Expert scales, never below the shared minimum (longer still for big hits). */
    private int windup(String key, double fallback, double damage) {
        return Telegraph.windup(UrGhastRework.NAME, n(key, fallback) * scale, damage);
    }

    /** A floor point near the target, kept inside the arena. */
    private Vec3 floorPoint(ServerLevel level, double x, double z, double fromY, double margin) {
        double lim = n("arena_radius", 20) - margin;
        Vec3 rel = new Vec3(x - centre.x, 0, z - centre.z);
        if (rel.length() > lim) {
            rel = rel.normalize().scale(Math.max(0, lim));
        }
        double px = centre.x + rel.x;
        double pz = centre.z + rel.z;
        return new Vec3(px, floorAt(level, px, pz, Math.max(fromY, groundY) + 1, 16), pz);
    }

    private void begin(ServerLevel level, Act a, LivingEntity target) {
        act = a;
        current = a.name();
        step = Step.WARN;
        t = 0;
        hit.clear();
        spots.clear();
        lanes.clear();
        laneStarts.clear();
        weary = false;
        wave = -1;
        safeSector = -1;
        scale = phase() >= 3 ? n("phase3_windup_scale", 0.8) : 1.0;
        if (expert(level)) {
            scale *= n("expert_windup_scale", 0.85);
        }
        Vec3 tp = floorPoint(level, target.getX(), target.getZ(), target.getY(), 0);
        switch (a) {
            case BARRAGE -> {
                int count = (int) n("barrage_count", 3) + (phase() >= 3 ? 1 : 0);
                spots.add(tp);
                for (int i = 1; i < count; i++) {
                    double ang = boss.getRandom().nextDouble() * Math.PI * 2;
                    double d = Mth.lerp(boss.getRandom().nextDouble(), n("barrage_spread_min", 3), n("barrage_spread_max", 6));
                    spots.add(floorPoint(level, tp.x + Math.cos(ang) * d, tp.z + Math.sin(ang) * d, tp.y, 0));
                }
                warn = windup("barrage_windup", 38, n("barrage_damage", 8));
            }
            case ECHO -> {
                spots.add(tp);
                warn = windup("echo_windup", 38, n("echo_damage", 6));
            }
            case PILLARS -> {
                int count = (int) n("pillar_count", 5);
                spots.add(tp);
                double base = boss.getRandom().nextDouble() * Math.PI * 2;
                for (int i = 1; i < count; i++) {
                    double ang = base + Math.PI * 2 * i / (count - 1);
                    double d = n("pillar_ring", 4.5);
                    spots.add(floorPoint(level, tp.x + Math.cos(ang) * d, tp.z + Math.sin(ang) * d, tp.y, 0));
                }
                warn = windup("pillar_windup", 44, n("pillar_damage", 8));
            }
            case LANE -> {
                int count = phase() >= 3 ? 2 : 1;
                double half = n("lane_half_length", 20);
                double ang = boss.getRandom().nextDouble() * Math.PI;
                for (int i = 0; i < count; i++) {
                    double laneAng = ang + i * Math.PI / 2;
                    Vec3 d = new Vec3(Math.cos(laneAng), 0, Math.sin(laneAng));
                    lanes.add(d);
                    laneStarts.add(tp.subtract(d.scale(half)));
                }
                fronts = new double[count];
                len = half * 2;
                hw = n("lane_half_width", 1.5);
                warn = windup("lane_windup", 44, n("lane_damage", 6));
            }
            case SWEEP -> {
                start = new Vec3(boss.getX(), groundY, boss.getZ());
                aim = Math.atan2(tp.z - start.z, tp.x - start.x);
                len = n("sweep_range", 16);
                warn = windup("sweep_windup", 38, n("sweep_damage", 9));
            }
            case DIVE -> {
                double half = boss.getBbWidth() / 2.0;
                Vec3 c = floorPoint(level, target.getX(), target.getZ(), target.getY(), half);
                start = new Vec3(c.x, groundY, c.z);
                hw = half;
                warn = windup("dive_windup", 50, n("dive_damage", 12));
            }
            case TANTRUM -> {
                waves = (int) n("tantrum_waves", 3) + (phase() >= 3 ? (int) n("tantrum2_extra_waves", 1) : 0);
                boss.addTag(UrGhastRework.TAG_UNTOUCHABLE);
                boss.spawnGhastsAtTraps(level);
                boss.playSound(TFSounds.UR_GHAST_TANTRUM.get(), 4.0f, boss.getVoicePitch());
                warn = windup("tantrum_windup", 50, n("tantrum_damage", 6));
                stat("tantrum");
            }
            case GRIEF -> {
                waves = (int) n("grief_turns", 4);
                boss.addTag(UrGhastRework.TAG_UNTOUCHABLE);
                boss.playSound(TFSounds.UR_GHAST_TANTRUM.get(), 4.0f, boss.getVoicePitch() * 0.8f);
                warn = windup("grief_windup", 50, n("grief_damage", 8));
                stat("grief");
            }
            default -> { }
        }
        struck = new boolean[spots.size()];
        if (a != Act.TANTRUM && a != Act.GRIEF) {
            boss.setCharging(true);
            boss.playSound(TFSounds.UR_GHAST_WARN.get(), 3.0f, boss.getVoicePitch());
        }
        stat("warn_" + a.name().toLowerCase());
    }

    private void next(Step s) {
        step = s;
        t = 0;
    }

    private void finish() {
        boss.removeTag(UrGhastRework.TAG_UNTOUCHABLE);
        boss.setCharging(false);
        act = Act.NONE;
        current = "NONE";
        int ph = phase();
        cd = (int) (ph == 1 ? n("cooldown", 60) : ph == 2 ? n("phase2_cooldown", 50) : n("phase3_cooldown", 40));
    }

    /** After a strike: in Expert's last stand an echo follows every attack, otherwise a punish window. */
    private void afterStrike(ServerLevel level, LivingEntity target) {
        boss.setCharging(false);
        stat(act.name().toLowerCase() + "_done");
        if (has(UrGhastRework.TAG_GRIEF) && act != Act.ECHO && act != Act.GRIEF && act != Act.DIVE && target != null) {
            stat("echo_follow");
            begin(level, Act.ECHO, target);
            return;
        }
        next(Step.EXPOSED);
    }

    private void tickAct(ServerLevel level, LivingEntity target) {
        switch (act) {
            case TANTRUM -> tickTantrum(level, target);
            case GRIEF -> tickGrief(level, target);
            default -> {
                if (step == Step.EXPOSED) {
                    tickExposed(level);
                } else if (target == null && step == Step.WARN) {
                    // nobody left to aim at: drop the attack quietly
                    finish();
                } else {
                    switch (act) {
                        case BARRAGE -> tickSpots(level, target, n("barrage_radius", 2.5), n("barrage_stagger", 6), n("barrage_band", 3),
                                n("barrage_damage", 8), "barrage_hit", false);
                        case ECHO -> tickSpots(level, target, n("echo_radius", 3), 0, n("barrage_band", 3), n("echo_damage", 6), "echo_hit", false);
                        case PILLARS -> tickSpots(level, target, n("pillar_radius", 1.8), n("pillar_stagger", 8), n("pillar_height", 6),
                                n("pillar_damage", 8), "pillar_hit", true);
                        case LANE -> tickLane(level, target);
                        case SWEEP -> tickSweep(level, target);
                        case DIVE -> tickDive(level, target);
                        default -> finish();
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- barrage, pillars, echo

    /** Circles strike one after another; each stays marked until it lands. */
    private void tickSpots(ServerLevel level, LivingEntity target, double r, double stagger, double band, double damage, String key, boolean pillar) {
        if (step == Step.WARN) {
            next(Step.STRIKE);
        }
        hold();
        boolean all = true;
        for (int i = 0; i < spots.size(); i++) {
            if (struck[i]) {
                continue;
            }
            Vec3 c = spots.get(i);
            int at = warn + (int) Math.round(i * stagger);
            if (t < at) {
                all = false;
                if (t % 3 == 1) {
                    Telegraph.circle(level, c, r, Math.min(1.0, (double) t / at), Telegraph.WARN);
                }
                if (!pillar) {
                    fallTrail(level, c.add(0, 0.5, 0), at - t, false);
                } else if (at - t < 10 && t % 2 == 0) {
                    level.sendParticles(ParticleTypes.SMOKE, c.x, c.y + 0.2, c.z, 3, r * 0.4, 0.05, r * 0.4, 0.01);
                }
                continue;
            }
            struck[i] = true;
            if (pillar) {
                for (int h = 0; h < (int) band; h++) {
                    level.sendParticles(ParticleTypes.FLAME, c.x, c.y + h + 0.5, c.z, 6, r * 0.4, 0.4, r * 0.4, 0.02);
                }
                level.sendParticles(ParticleTypes.LAVA, c.x, c.y + 0.2, c.z, 4, r * 0.3, 0.1, r * 0.3, 0.0);
            } else {
                Telegraph.burst(level, c, r, Telegraph.WARN);
                level.sendParticles(ParticleTypes.EXPLOSION, c.x, c.y + 0.3, c.z, 1, 0, 0, 0, 0);
                level.sendParticles(ParticleTypes.FLAME, c.x, c.y + 0.3, c.z, 12, r * 0.4, 0.2, r * 0.4, 0.02);
            }
            stat(key.replace("_hit", "_strike"));
            for (Player p : victims(level)) {
                if (flatDist(c, p.getX(), p.getZ()) <= r && inHeight(p, c.y - 0.5, c.y + band) && once(p, i + 1)) {
                    hurt(level, p, damage, c, key);
                }
            }
        }
        if (all) {
            afterStrike(level, target);
        }
    }

    // ---------------------------------------------------------------- tear lane

    private void tickLane(ServerLevel level, LivingEntity target) {
        hold();
        double band = n("lane_band", 3);
        if (step == Step.WARN) {
            if (t % 3 == 1) {
                for (int i = 0; i < lanes.size(); i++) {
                    rect(level, laneStarts.get(i).add(0, 0.02, 0), lanes.get(i), len, hw, Telegraph.WARN);
                }
            }
            if (t % 4 == 0) {
                Vec3 m = mouth();
                level.sendParticles(ParticleTypes.FALLING_WATER, m.x, m.y, m.z, 6, 2.0, 0.5, 2.0, 0.0);
            }
            if (t >= warn) {
                java.util.Arrays.fill(fronts, 0);
                next(Step.STRIKE);
                stat("strike_lane");
            }
            return;
        }
        double speed = n("lane_speed", 0.8);
        boolean all = true;
        for (int i = 0; i < lanes.size(); i++) {
            Vec3 d = lanes.get(i);
            Vec3 s = laneStarts.get(i);
            double prev = fronts[i];
            fronts[i] = Math.min(len, fronts[i] + speed);
            if (fronts[i] < len) {
                all = false;
                if (t % 3 == 0) {
                    // the part not yet swept stays marked
                    rect(level, s.add(d.scale(fronts[i])).add(0, 0.02, 0), d, len - fronts[i], hw, Telegraph.WARN);
                }
            }
            Vec3 at = s.add(d.scale(fronts[i]));
            level.sendParticles(ParticleTypes.FALLING_WATER, at.x, at.y + 3.0, at.z, 8, hw * 0.5, 1.0, hw * 0.5, 0.0);
            level.sendParticles(ParticleTypes.SPLASH, at.x, at.y + 0.1, at.z, 6, hw * 0.5, 0.05, hw * 0.5, 0.0);
            for (Player p : victims(level)) {
                Vec3 rel = new Vec3(p.getX() - s.x, 0, p.getZ() - s.z);
                double along = rel.dot(d);
                double lateral = Math.abs(rel.x * -d.z + rel.z * d.x);
                if (along >= prev && along <= fronts[i] && lateral <= hw && inHeight(p, s.y - 0.5, s.y + band) && once(p, i + 1)) {
                    hurt(level, p, n("lane_damage", 6), at, "lane_hit");
                }
            }
        }
        if (all) {
            afterStrike(level, target);
        }
    }

    // ---------------------------------------------------------------- breath wedge

    private void tickSweep(ServerLevel level, LivingEntity target) {
        hold();
        double half = Math.toRadians(n("sweep_degrees", 60) / 2.0);
        if (step == Step.WARN) {
            if (t % 3 == 1) {
                Telegraph.sector(level, start, aim - half, aim + half, 0, len, Telegraph.WARN);
            }
            if (t >= warn) {
                next(Step.STRIKE);
            }
            return;
        }
        boss.playSound(TFSounds.UR_GHAST_SHOOT.get(), 3.0f, boss.getVoicePitch());
        for (int i = 0; i < 40; i++) {
            double a = aim - half + 2 * half * boss.getRandom().nextDouble();
            double r = len * Math.sqrt(boss.getRandom().nextDouble());
            level.sendParticles(ParticleTypes.FLAME, start.x + Math.cos(a) * r, start.y + 0.4, start.z + Math.sin(a) * r, 2, 0.2, 0.3, 0.2, 0.01);
        }
        stat("strike_sweep");
        double band = n("sweep_band", 2.5);
        for (Player p : victims(level)) {
            double dx = p.getX() - start.x;
            double dz = p.getZ() - start.z;
            double dist = Math.sqrt(dx * dx + dz * dz);
            double diff = Math.abs(Mth.wrapDegrees(Math.toDegrees(Math.atan2(dz, dx) - aim)));
            if (dist <= len && Math.toRadians(diff) <= half && inHeight(p, start.y - 0.5, start.y + band) && once(p, 1)) {
                hurt(level, p, n("sweep_damage", 9), start, "sweep_hit");
            }
        }
        afterStrike(level, target);
    }

    // ---------------------------------------------------------------- body dive

    private void tickDive(ServerLevel level, LivingEntity target) {
        if (step == Step.WARN) {
            steer(new Vec3(start.x, groundY + n("tower_height", 5), start.z), 0.5);
            if (t % 3 == 1) {
                square(level, start, hw, Telegraph.WARN);
            }
            if (t >= warn) {
                boss.setPos(start.x, boss.getY(), start.z);
                next(Step.STRIKE);
            }
            return;
        }
        double y = Math.max(groundY, boss.getY() - n("dive_speed", 1.0));
        boss.setPos(start.x, y, start.z);
        hold();
        if (y > groundY + 1.0e-3) {
            if (t % 3 == 0) {
                square(level, start, hw, Telegraph.WARN);
            }
            return;
        }
        stat("strike_dive");
        level.sendParticles(ParticleTypes.EXPLOSION, start.x, groundY + 0.3, start.z, 3, hw * 0.5, 0.1, hw * 0.5, 0);
        double band = n("dive_band", 4);
        for (Player p : victims(level)) {
            if (Math.abs(p.getX() - start.x) <= hw && Math.abs(p.getZ() - start.z) <= hw && inHeight(p, groundY - 0.5, groundY + band) && once(p, 1)) {
                hurt(level, p, n("dive_damage", 12), start, "dive_hit");
            }
        }
        afterStrike(level, target);
    }

    // ---------------------------------------------------------------- punish window

    private void tickExposed(ServerLevel level) {
        int total = (int) (act == Act.DIVE ? n("dive_exposed_ticks", 70) : n("exposed_ticks", 30));
        if (act == Act.DIVE) {
            steer(new Vec3(boss.getX(), groundY + 0.5, boss.getZ()), 0.3);
        } else {
            hold();
        }
        if (t == 1) {
            stat("exposed");
        }
        if (t % 6 == 0) {
            level.sendParticles(ParticleTypes.CRIT, boss.getX(), boss.getY() + 1.0, boss.getZ(), 6, boss.getBbWidth() * 0.3, 0.2,
                    boss.getBbWidth() * 0.3, 0.05);
        }
        if (t >= total) {
            finish();
        }
    }

    // ---------------------------------------------------------------- tantrum

    /** Rises, then rains tears on every sector but one marked safe sector, wave after wave, then sinks down weary. */
    private void tickTantrum(ServerLevel level, LivingEntity target) {
        int rise = (int) n("tantrum_rise_ticks", 40);
        double arena = n("arena_radius", 20);
        int sectors = Math.max(3, (int) n("tantrum_sectors", 6));
        double width = Math.PI * 2 / sectors;
        if (weary) {
            tickWeary(level, (int) n("weary_ticks", 80), groundY + 1.0);
            return;
        }
        if (t <= rise) {
            steer(new Vec3(centre.x, groundY + n("sky_height", 10) + 2, centre.z), 0.6);
            if (t % 4 == 0) {
                Vec3 m = mouth();
                level.sendParticles(ParticleTypes.FALLING_WATER, m.x, m.y, m.z, 10, boss.getBbWidth() * 0.3, 1.0, boss.getBbWidth() * 0.3, 0.0);
            }
            return;
        }
        hold();
        int period = warn + (int) n("tantrum_gap", 15);
        int local = t - rise - 1;
        int w = local / period;
        int within = local % period;
        if (w >= waves) {
            boss.removeTag(UrGhastRework.TAG_UNTOUCHABLE);
            weary = true;
            t = 0;
            stat("weary");
            return;
        }
        if (w != wave) {
            wave = w;
            rot = boss.getRandom().nextDouble() * Math.PI * 2;
            int s = boss.getRandom().nextInt(sectors);
            if (s == safeSector) {
                s = (s + 1 + boss.getRandom().nextInt(sectors - 1)) % sectors;
            }
            safeSector = s;
            double mid = rot + width * (s + 0.5);
            double rr = arena * 0.55;
            double sx = centre.x + Math.cos(mid) * rr;
            double sz = centre.z + Math.sin(mid) * rr;
            lastSafe = new Vec3(sx, floorAt(level, sx, sz, groundY + 2, 8), sz);
            stat("tantrum_wave");
        }
        if (within < warn) {
            if (within % 3 == 0) {
                for (int k = 0; k < sectors; k++) {
                    Telegraph.sector(level, centre, rot + width * k, rot + width * (k + 1), 0, arena, k == safeSector ? Telegraph.SAFE : Telegraph.WARN);
                }
                // fill the safe sector more so the way out is easy to spot
                Telegraph.sector(level, centre, rot + width * safeSector, rot + width * (safeSector + 1), 0, arena * 0.55, Telegraph.SAFE);
            }
            if (within % 2 == 0) {
                Vec3 m = mouth();
                level.sendParticles(ParticleTypes.FALLING_WATER, m.x, m.y, m.z, 12, boss.getBbWidth() * 0.4, 1.0, boss.getBbWidth() * 0.4, 0.0);
            }
            if (within == 0) {
                boss.playSound(TFSounds.UR_GHAST_TANTRUM.get(), 4.0f, boss.getVoicePitch());
            }
            return;
        }
        if (within != warn) {
            return;
        }
        for (int i = 0; i < 60; i++) {
            double a = boss.getRandom().nextDouble() * Math.PI * 2;
            int k = Math.floorMod((int) Math.floor((a - rot) / width), sectors);
            if (k == safeSector) {
                continue;
            }
            double r = arena * Math.sqrt(boss.getRandom().nextDouble());
            level.sendParticles(ParticleTypes.SPLASH, centre.x + Math.cos(a) * r, groundY + 0.2, centre.z + Math.sin(a) * r, 4, 0.3, 0.05, 0.3, 0.0);
        }
        double band = n("tantrum_band", 4);
        for (Player p : victims(level)) {
            double dx = p.getX() - centre.x;
            double dz = p.getZ() - centre.z;
            if (Math.sqrt(dx * dx + dz * dz) > arena || !inHeight(p, groundY - 0.5, groundY + band)) {
                continue;
            }
            int k = Math.floorMod((int) Math.floor((Math.atan2(dz, dx) - rot) / width), sectors);
            if (k == safeSector) {
                stat("tantrum_safe");
            } else if (once(p, 100 + w)) {
                hurt(level, p, n("tantrum_damage", 6), null, "tantrum_hit");
            }
        }
    }

    /** Sinks low over the arena centre and can be hurt; the punish window after a tantrum or grief. */
    private void tickWeary(ServerLevel level, int total, double bottomY) {
        steer(new Vec3(centre.x, bottomY, centre.z), 0.5);
        if (t % 6 == 0) {
            level.sendParticles(ParticleTypes.CRIT, boss.getX(), boss.getY() + 1.0, boss.getZ(), 6, boss.getBbWidth() * 0.3, 0.2,
                    boss.getBbWidth() * 0.3, 0.05);
            level.sendParticles(ParticleTypes.FALLING_WATER, boss.getX(), boss.getY() + boss.getBbHeight() * 0.4, boss.getZ(), 4,
                    boss.getBbWidth() * 0.3, 0.5, boss.getBbWidth() * 0.3, 0.0);
        }
        if (t >= total) {
            stat(act.name().toLowerCase() + "_done");
            finish();
        }
    }

    // ---------------------------------------------------------------- Expert last grief

    /** Inner disc and outer ring, then the middle ring, erupt in turn; the other band is marked safe each time. */
    private void tickGrief(ServerLevel level, LivingEntity target) {
        int rise = (int) n("tantrum_rise_ticks", 40);
        double arena = n("arena_radius", 20);
        double r1 = n("grief_inner", 6);
        double r2 = n("grief_middle", 12);
        if (weary) {
            tickWeary(level, (int) n("grief_exposed_ticks", 100), groundY + 0.5);
            return;
        }
        if (t <= rise) {
            steer(new Vec3(centre.x, groundY + n("sky_height", 10) + 2, centre.z), 0.6);
            return;
        }
        hold();
        int period = warn + (int) n("grief_gap", 15);
        int local = t - rise - 1;
        int w = local / period;
        int within = local % period;
        if (w >= waves) {
            boss.removeTag(UrGhastRework.TAG_UNTOUCHABLE);
            weary = true;
            t = 0;
            stat("grief_collapse");
            return;
        }
        boolean middleBurns = w % 2 == 1;
        if (w != wave) {
            wave = w;
            double ang = boss.getRandom().nextDouble() * Math.PI * 2;
            double rr = middleBurns ? r1 * 0.5 : (r1 + r2) / 2;
            double sx = centre.x + Math.cos(ang) * rr;
            double sz = centre.z + Math.sin(ang) * rr;
            lastSafe = new Vec3(sx, floorAt(level, sx, sz, groundY + 2, 8), sz);
            stat("grief_turn");
        }
        if (within < warn) {
            if (within % 3 == 0) {
                int warnC = Telegraph.WARN;
                int safeC = Telegraph.SAFE;
                band(level, centre, 0, r1, middleBurns ? safeC : warnC);
                band(level, centre, r1, r2, middleBurns ? warnC : safeC);
                band(level, centre, r2, arena, middleBurns ? safeC : warnC);
            }
            return;
        }
        if (within != warn) {
            return;
        }
        for (int i = 0; i < 70; i++) {
            double a = boss.getRandom().nextDouble() * Math.PI * 2;
            double r = arena * Math.sqrt(boss.getRandom().nextDouble());
            boolean mid = r > r1 && r <= r2;
            if (mid == middleBurns) {
                level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, centre.x + Math.cos(a) * r, groundY + 0.3, centre.z + Math.sin(a) * r, 3, 0.2, 0.4, 0.2, 0.01);
            }
        }
        double band = n("grief_band", 4);
        for (Player p : victims(level)) {
            double dist = flatDist(centre, p.getX(), p.getZ());
            if (dist > arena || !inHeight(p, groundY - 0.5, groundY + band)) {
                continue;
            }
            boolean mid = dist > r1 && dist <= r2;
            if (mid != middleBurns) {
                stat("grief_safe");
            } else if (once(p, 200 + w)) {
                hurt(level, p, n("grief_damage", 8), centre, "grief_hit");
            }
        }
    }
}
