package dev.twilightreckoning.boss.knightphantom;

import dev.twilightreckoning.boss.BossTuning;
import dev.twilightreckoning.boss.Telegraph;
import java.util.ArrayList;
import java.util.Comparator;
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
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import twilightforest.entity.boss.KnightPhantom;
import twilightforest.init.TFItems;

/**
 * The reworked Knight Phantoms. Each knight runs this goal; the knight with the lowest number leads and hands out
 * attacks, so the knights fight as one squad. Idle knights circle the arena, faded and armoured. An attacking knight
 * gathers, shows itself, marks its attack on the floor at the size of its real hitbox, strikes, then stays exposed
 * for a punish window. Sword knights charge a lane, axe knights throw a fan of axes, pick knights drop a ground quake
 * that can be jumped. Squad health sets the phase: phase 1 one attacker, phase 2 two at once plus a phalanx sweep
 * with one open slot, phase 3 three at once with shorter wind-ups. Expert (tuning "expert_mode"): the last knight
 * swears an oath, cannot be hurt while it calls marked echo charges of the fallen, then fights on with echoes.
 */
public final class KnightPhantomFightGoal extends Goal {
    /** Counters for the headless check. */
    public static final Map<String, Integer> STATS = new ConcurrentHashMap<>();
    /** True while this goal is dealing damage, so the headless check can tell marked hits from any other damage. */
    public static volatile boolean dealing;
    /** Centre of the open slot of the latest phalanx, at the arena centre. For the headless check. */
    public static volatile Vec3 lastGap;

    private enum Act { NONE, LANCE, VOLLEY, QUAKE, PHALANX, OATH, ECHO }

    private enum Step { GATHER, WARN, STRIKE, EXPOSED }

    private final KnightPhantom boss;
    private boolean ready;
    private int squadSize;
    // ---- this knight's attack
    private Act act = Act.NONE;
    private Step step = Step.GATHER;
    private int t;
    private double scale = 1.0;
    private double approach = Double.NaN;
    private LivingEntity aimAt;
    private Vec3 gatherPos = Vec3.ZERO;
    private Vec3 start = Vec3.ZERO;
    private Vec3 dir = new Vec3(1, 0, 0);
    private double len;
    private double hw;
    private double groundY;
    private double front;
    private final List<Vec3> lanes = new ArrayList<>();
    private final List<Vec3> laneStarts = new ArrayList<>();
    private double[] fronts = new double[0];
    private final Set<UUID> hit = new HashSet<>();
    // ---- leader state
    private int squadCd = 80;
    private Act lastPick = Act.NONE;
    private final Set<UUID> lastAttackers = new HashSet<>();
    private int lastPhase = 1;
    private Vec3 gapStart;
    private Vec3 gapDir;
    private double gapLen;
    private double gapHw;
    private int gapUntil;

    public KnightPhantomFightGoal(KnightPhantom boss) {
        this.boss = boss;
        // Active attacks are not saved. Clear a saved oath shield.
        boss.removeTag(KnightPhantomRework.TAG_UNTOUCHABLE);
        for (String tag : boss.entityTags()) {
            if (tag.startsWith(KnightPhantomRework.TAG_SQUAD)) {
                try {
                    squadSize = Math.max(squadSize, Integer.parseInt(tag.substring(KnightPhantomRework.TAG_SQUAD.length())));
                } catch (NumberFormatException ignored) {
                    // not ours
                }
            }
        }
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    private static double n(String key, double fallback) {
        return BossTuning.num(KnightPhantomRework.NAME, key, fallback);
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
        boss.removeTag(KnightPhantomRework.TAG_UNTOUCHABLE);
        boss.stopUsingItem();
        if (boss.isAlive() && boss.isChargingAtPlayer()) {
            boss.switchToFormation(KnightPhantom.Formation.HOVER);
        }
        act = Act.NONE;
    }

    private static boolean expert(ServerLevel level) {
        String mode = BossTuning.text(KnightPhantomRework.NAME, "expert_mode", "hard");
        return mode.equals("always") || (mode.equals("hard") && level.getDifficulty() == Difficulty.HARD);
    }

    static KnightPhantomFightGoal of(KnightPhantom k) {
        return k.goalSelector.getAvailableGoals().stream().map(w -> w.getGoal())
                .filter(g -> g instanceof KnightPhantomFightGoal).map(g -> (KnightPhantomFightGoal) g).findFirst().orElse(null);
    }

    private BlockPos home() {
        if (boss.getRestrictionPoint() == null) {
            boss.setRestrictionPoint(GlobalPos.of(boss.level().dimension(), boss.blockPosition()));
        }
        return boss.getRestrictionPoint().pos();
    }

    /** Top of the first solid block at or below fromY, so markers sit on the real floor. */
    private static double floorAt(ServerLevel level, double x, double z, double fromY) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(Mth.floor(x), Mth.floor(fromY + 0.5), Mth.floor(z));
        for (int i = 0; i < 12; i++) {
            BlockState s = level.getBlockState(m);
            VoxelShape shape = s.getCollisionShape(level, m);
            if (!shape.isEmpty()) {
                return m.getY() + shape.max(Direction.Axis.Y);
            }
            m.move(0, -1, 0);
        }
        return fromY;
    }

    private static Vec3 flat(Vec3 v) {
        Vec3 f = new Vec3(v.x, 0, v.z);
        return f.lengthSqr() < 1.0e-6 ? new Vec3(1, 0, 0) : f.normalize();
    }

    private void face(Vec3 d) {
        boss.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
        boss.setYBodyRot(boss.getYRot());
        boss.setYHeadRot(boss.getYRot());
    }

    /** Fly toward a point at most maxSpeed blocks a tick. TF's no-clip move control is held still. */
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

    private List<Player> victims(ServerLevel level) {
        List<Player> out = new ArrayList<>();
        for (Player p : level.players()) {
            if (!p.isSpectator() && !p.isCreative() && p.isAlive() && p.distanceToSqr(boss) < 64 * 64) {
                out.add(p);
            }
        }
        if (boss.getTarget() instanceof Player p && !out.contains(p) && p.level() == level && p.isAlive()) {
            out.add(p);
        }
        return out;
    }

    private void hurt(ServerLevel level, Player p, double damage, Vec3 push, String key) {
        dealing = true;
        try {
            p.hurtServer(level, boss.damageSources().mobAttack(boss), (float) damage);
        } finally {
            dealing = false;
        }
        if (push != null) {
            p.knockback(0.8, -push.x, -push.z);
        }
        stat(key);
        stat("hit_total");
    }

    /** A player's feet overlap the height band [lowY, highY). */
    private static boolean inHeight(Player p, double lowY, double highY) {
        return p.getY() < highY && p.getY() + p.getBbHeight() > lowY;
    }

    /** Lane mark grown by pad at both ends, so it covers the same span the hit check uses. */
    private static void hitLaneMark(ServerLevel level, Vec3 a, Vec3 d, double length, double half, double pad) {
        hitLane(level, a.subtract(d.scale(pad)), d, length + 2 * pad, half);
    }

    /** A damage lane: outline plus centre stripe, red. */
    private static void hitLane(ServerLevel level, Vec3 a, Vec3 d, double length, double half) {
        Telegraph.lane(level, a, a.add(d.scale(length)), half, Telegraph.WARN);
    }

    private static void laneMark(ServerLevel level, Vec3 a, Vec3 d, double length, double half, int color) {
        Vec3 side = new Vec3(-d.z, 0, d.x).scale(half);
        Vec3 b = a.add(d.scale(length));
        Telegraph.line(level, a.add(side), b.add(side), color);
        Telegraph.line(level, a.subtract(side), b.subtract(side), color);
        Telegraph.line(level, a.add(side), a.subtract(side), color);
        Telegraph.line(level, b.add(side), b.subtract(side), color);
    }

    // ================================================================ tick

    @Override
    public void tick() {
        if (!(boss.level() instanceof ServerLevel level) || !boss.isAlive()) {
            return;
        }
        if (!ready) {
            ready = true;
            if (boss.isChargingAtPlayer()) {
                boss.switchToFormation(KnightPhantom.Formation.HOVER);
            }
        }
        boss.noPhysics = true;
        List<KnightPhantom> squad = boss.getNearbyKnights();
        if (squad.size() > squadSize) {
            boss.removeTag(KnightPhantomRework.TAG_SQUAD + squadSize);
            squadSize = squad.size();
            boss.addTag(KnightPhantomRework.TAG_SQUAD + squadSize);
        }
        if (isLeader(squad)) {
            direct(level, squad);
        }
        if (act == Act.NONE) {
            orbit();
        } else {
            t++;
            tickAct(level);
        }
        // TF's move control keeps steering at its last wanted point; ask it for nothing.
        boss.getMoveControl().setWantedPosition(boss.getX() + 1, boss.getY(), boss.getZ(), 0.0);
    }

    private boolean isLeader(List<KnightPhantom> squad) {
        for (KnightPhantom k : squad) {
            if (k != boss && (k.getNumber() < boss.getNumber() || (k.getNumber() == boss.getNumber() && k.getId() < boss.getId()))) {
                return false;
            }
        }
        return true;
    }

    private void orbit() {
        BlockPos h = home();
        double a = Math.toRadians(boss.tickCount * n("orbit_degrees_per_tick", 1.2) + 60.0 * boss.getNumber());
        double r = n("orbit_radius", 8.5);
        Vec3 dest = new Vec3(h.getX() + 0.5 + Math.cos(a) * r, h.getY() + n("orbit_height", 2.5) + Math.sin(boss.tickCount / 9.0 + boss.getNumber()) * 0.4,
                h.getZ() + 0.5 + Math.sin(a) * r);
        steer(dest, n("orbit_speed", 0.35));
        if (boss.getTarget() != null) {
            boss.getLookControl().setLookAt(boss.getTarget(), 30, 30);
        }
    }

    // ================================================================ leader: squad orders

    private void direct(ServerLevel level, List<KnightPhantom> squad) {
        LivingEntity target = boss.getTarget();
        if (target == null) {
            for (KnightPhantom k : squad) {
                if (k.getTarget() != null) {
                    target = k.getTarget();
                    break;
                }
            }
        }
        if (gapStart != null && boss.tickCount < gapUntil && boss.tickCount % 3 == 0) {
            laneMark(level, gapStart, gapDir, gapLen, gapHw, Telegraph.SAFE);
        }
        if (target == null || !target.isAlive()) {
            return;
        }
        float health = 0;
        for (KnightPhantom k : squad) {
            health += k.getHealth();
        }
        double frac = health / (Math.max(squadSize, squad.size()) * boss.getMaxHealth());
        int phase = frac <= n("phase3_health", 0.33) ? 3 : frac <= n("phase2_health", 0.66) ? 2 : 1;
        if (phase > lastPhase) {
            for (int p = lastPhase + 1; p <= phase; p++) {
                STATS.putIfAbsent("phase" + p, 1);
            }
            lastPhase = phase;
            Telegraph.phase(level, boss);
        }
        if (expert(level) && squad.size() == 1 && squadSize > 1 && !boss.entityTags().contains(KnightPhantomRework.TAG_OATH) && act == Act.NONE) {
            boss.addTag(KnightPhantomRework.TAG_OATH);
            Telegraph.phase(level, boss);
            order(Act.OATH, target, 1.0, Double.NaN);
            stat("oath");
            return;
        }
        for (KnightPhantom k : squad) {
            KnightPhantomFightGoal g = of(k);
            if (g != null && g.act != Act.NONE) {
                return;
            }
        }
        if (squadCd > 0) {
            squadCd--;
            return;
        }
        double windScale = phase >= 3 ? n("phase3_windup_scale", 0.8) : 1.0;
        boolean lastKnight = squad.size() == 1 && squadSize > 1 && expert(level);
        if (lastKnight) {
            windScale *= n("expert_windup_scale", 0.85);
        }
        if (phase >= 2 && squad.size() >= 2 && lastPick != Act.PHALANX && level.getRandom().nextDouble() < n("phalanx_chance", 0.35)) {
            phalanx(level, squad, target, windScale);
            lastPick = Act.PHALANX;
        } else if (lastKnight && lastPick != Act.ECHO && level.getRandom().nextDouble() < n("echo_chance", 0.4)) {
            order(Act.ECHO, target, windScale, Double.NaN);
            lastPick = Act.ECHO;
            stat("start_echo");
        } else {
            int count = Math.min(phase, squad.size());
            List<KnightPhantom> picks = pickAttackers(level, squad, count);
            double base = Math.atan2(boss.getZ() - target.getZ(), boss.getX() - target.getX());
            lastAttackers.clear();
            for (int i = 0; i < picks.size(); i++) {
                KnightPhantom k = picks.get(i);
                KnightPhantomFightGoal g = of(k);
                if (g == null) {
                    continue;
                }
                Act a = roleAct(k);
                double angle = picks.size() == 1 ? Double.NaN : base + i * Math.PI * 2 / picks.size();
                g.order(a, target, windScale, angle);
                lastAttackers.add(k.getUUID());
                stat("start_" + a.name().toLowerCase());
            }
            stat("attack_group_" + picks.size());
            lastPick = Act.NONE;
        }
        squadCd = (int) n(phase == 1 ? "cooldown" : phase == 2 ? "phase2_cooldown" : "phase3_cooldown", phase == 1 ? 50 : phase == 2 ? 40 : 30);
    }

    private static Act roleAct(KnightPhantom k) {
        if (k.isAxeKnight()) {
            return Act.VOLLEY;
        }
        if (k.isPickKnight()) {
            return Act.QUAKE;
        }
        return Act.LANCE;
    }

    /** Different roles first, knights that did not just attack first. */
    private List<KnightPhantom> pickAttackers(ServerLevel level, List<KnightPhantom> squad, int count) {
        List<KnightPhantom> pool = new ArrayList<>(squad);
        java.util.Collections.shuffle(pool, new java.util.Random(level.getRandom().nextLong()));
        pool.sort(Comparator.comparingInt(k -> lastAttackers.contains(k.getUUID()) ? 1 : 0));
        List<KnightPhantom> out = new ArrayList<>();
        Set<Act> roles = new HashSet<>();
        for (KnightPhantom k : pool) {
            if (out.size() < count && roles.add(roleAct(k))) {
                out.add(k);
            }
        }
        for (KnightPhantom k : pool) {
            if (out.size() < count && !out.contains(k)) {
                out.add(k);
            }
        }
        return out;
    }

    /** Every knight lines up on one side and sweeps the arena in touching lanes; one slot stays open. */
    private void phalanx(ServerLevel level, List<KnightPhantom> squad, LivingEntity target, double windScale) {
        BlockPos h = home();
        Vec3 centre = new Vec3(h.getX() + 0.5, 0, h.getZ() + 0.5);
        double floor = floorAt(level, target.getX(), target.getZ(), target.getY());
        Direction[] dirs = {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};
        Direction pick = dirs[level.getRandom().nextInt(4)];
        Vec3 d = new Vec3(pick.getStepX(), 0, pick.getStepZ());
        Vec3 side = new Vec3(-d.z, 0, d.x);
        // Show every knight first so the lanes use the real, visible hitbox.
        for (KnightPhantom k : squad) {
            k.switchToFormation(KnightPhantom.Formation.ATTACK_PLAYER_START);
        }
        double half = boss.getBbWidth() / 2.0 + 0.3;
        double spacing = half * 2;
        double reach = n("phalanx_half_length", 12);
        int slots = squad.size() + 1;
        int gap = level.getRandom().nextInt(slots);
        List<KnightPhantom> ordered = new ArrayList<>(squad);
        ordered.sort(Comparator.comparingInt(KnightPhantom::getNumber));
        int ki = 0;
        for (int s = 0; s < slots; s++) {
            double off = (s - (slots - 1) / 2.0) * spacing;
            Vec3 laneStart = centre.add(d.scale(-reach)).add(side.scale(off));
            laneStart = new Vec3(laneStart.x, floor, laneStart.z);
            if (s == gap) {
                gapStart = laneStart;
                gapDir = d;
                gapLen = reach * 2;
                gapHw = Math.max(0.2, half - 0.3);
                lastGap = new Vec3(centre.x + side.x * off, floor, centre.z + side.z * off);
                continue;
            }
            KnightPhantom k = ordered.get(ki++);
            KnightPhantomFightGoal g = of(k);
            if (g != null) {
                g.orderLane(Act.PHALANX, target, windScale, laneStart, d, reach * 2, floor);
            }
        }
        gapUntil = boss.tickCount + (int) n("gather_ticks", 30) + Telegraph.windup(KnightPhantomRework.NAME, n("phalanx_windup", 50) * windScale, n("phalanx_damage", 9))
                + (int) (reach * 2 / n("phalanx_speed", 0.6)) + 5;
        stat("start_phalanx");
    }

    // ================================================================ orders

    void order(Act a, LivingEntity target, double windScale, double angle) {
        act = a;
        step = Step.GATHER;
        t = 0;
        scale = windScale;
        aimAt = target;
        approach = Double.isNaN(angle) ? Math.atan2(boss.getZ() - target.getZ(), boss.getX() - target.getX()) : angle;
        hit.clear();
        lanes.clear();
        laneStarts.clear();
        if (a == Act.OATH) {
            boss.addTag(KnightPhantomRework.TAG_UNTOUCHABLE);
        }
    }

    void orderLane(Act a, LivingEntity target, double windScale, Vec3 laneStart, Vec3 d, double length, double floor) {
        order(a, target, windScale, Double.NaN);
        gatherPos = laneStart;
        start = laneStart;
        dir = d;
        len = length;
        groundY = floor;
    }

    private int windup() {
        String key = switch (act) {
            case LANCE -> "lance_windup";
            case VOLLEY -> "volley_windup";
            case QUAKE -> "quake_windup";
            case PHALANX -> "phalanx_windup";
            case OATH -> "oath_windup";
            default -> "echo_windup";
        };
        double base = switch (act) {
            case LANCE -> 38;
            case VOLLEY -> 35;
            case QUAKE -> 38;
            case PHALANX -> 50;
            case OATH -> 62;
            default -> 44;
        };
        double damage = switch (act) {
            case LANCE -> n("lance_damage", 10);
            case VOLLEY -> n("axe_damage", 6);
            case QUAKE -> n("quake_damage", 8);
            case PHALANX -> n("phalanx_damage", 9);
            default -> n("echo_damage", 8);
        };
        // Phase 3 and the last oath speed it up, but never below the shared minimum.
        return Telegraph.windup(KnightPhantomRework.NAME, n(key, base) * scale, damage);
    }

    private void tickAct(ServerLevel level) {
        switch (step) {
            case GATHER -> tickGather(level);
            case WARN -> tickWarn(level);
            case STRIKE -> tickStrike(level);
            case EXPOSED -> tickExposed(level);
        }
    }

    private void next(Step s) {
        step = s;
        t = 0;
    }

    private void finish() {
        boss.removeTag(KnightPhantomRework.TAG_UNTOUCHABLE);
        boss.stopUsingItem();
        if (boss.isChargingAtPlayer()) {
            boss.switchToFormation(KnightPhantom.Formation.HOVER);
        }
        act = Act.NONE;
        stat("done");
    }

    // ---------------------------------------------------------------- gather

    private Vec3 wantedGather(ServerLevel level) {
        LivingEntity tg = aimAt != null && aimAt.isAlive() ? aimAt : boss.getTarget();
        if (tg == null) {
            return boss.position();
        }
        double floor = floorAt(level, tg.getX(), tg.getZ(), tg.getY());
        Vec3 out = new Vec3(Math.cos(approach), 0, Math.sin(approach));
        return switch (act) {
            case LANCE -> new Vec3(tg.getX() + out.x * n("lance_back", 7), floor, tg.getZ() + out.z * n("lance_back", 7));
            case VOLLEY -> new Vec3(tg.getX() + out.x * n("volley_range", 9), floor, tg.getZ() + out.z * n("volley_range", 9));
            case QUAKE -> new Vec3(tg.getX(), floor + n("quake_hover", 5), tg.getZ());
            case OATH, ECHO -> {
                BlockPos h = home();
                yield new Vec3(h.getX() + 0.5, h.getY() + n("oath_height", 4), h.getZ() + 0.5);
            }
            default -> gatherPos;
        };
    }

    private void tickGather(ServerLevel level) {
        Vec3 want = act == Act.PHALANX ? gatherPos : wantedGather(level);
        int ticks = (int) n("gather_ticks", 30);
        steer(want, n("gather_speed", 0.9));
        if (aimAt != null) {
            boss.getLookControl().setLookAt(aimAt, 30, 30);
        }
        if (t >= ticks) {
            boss.setPos(want);
            hold();
            beginWarn(level);
        }
    }

    private void beginWarn(ServerLevel level) {
        next(Step.WARN);
        if (!boss.isChargingAtPlayer()) {
            boss.switchToFormation(KnightPhantom.Formation.ATTACK_PLAYER_START);
        }
        hw = boss.getBbWidth() / 2.0 + 0.3;
        LivingEntity tg = aimAt != null && aimAt.isAlive() ? aimAt : boss.getTarget();
        Vec3 tp = tg != null ? tg.position() : boss.position().add(dir.scale(4));
        switch (act) {
            case LANCE -> {
                start = new Vec3(boss.getX(), boss.getY(), boss.getZ());
                groundY = boss.getY();
                dir = flat(tp.subtract(start));
                len = n("lance_length", 16);
            }
            case VOLLEY -> {
                start = boss.position();
                groundY = boss.getY();
                dir = flat(tp.subtract(start));
                len = n("volley_length", 18);
                int count = Math.max(1, (int) n("volley_axes", 3));
                double spread = Math.toRadians(n("volley_spread_degrees", 22));
                double a0 = Math.atan2(dir.z, dir.x);
                for (int i = 0; i < count; i++) {
                    double a = a0 + (i - (count - 1) / 2.0) * spread;
                    lanes.add(new Vec3(Math.cos(a), 0, Math.sin(a)));
                    laneStarts.add(start);
                }
                fronts = new double[count];
                hw = n("axe_size", 0.5) + 0.3;
            }
            case QUAKE -> {
                groundY = floorAt(level, boss.getX(), boss.getZ(), boss.getY() - 1);
                start = new Vec3(boss.getX(), groundY, boss.getZ());
            }
            case PHALANX -> {
                // lane was set by the leader
            }
            case OATH, ECHO -> {
                groundY = tg != null ? floorAt(level, tg.getX(), tg.getZ(), tg.getY()) : boss.getY();
                int count = Math.max(1, (int) n(act == Act.OATH ? "oath_echoes" : "echo_lanes", act == Act.OATH ? 4 : 2));
                double echoLen = n("echo_length", 20);
                double a0 = level.getRandom().nextDouble() * Math.PI;
                for (int i = 0; i < count; i++) {
                    double a = a0 + i * Math.PI / count;
                    Vec3 d = new Vec3(Math.cos(a), 0, Math.sin(a));
                    if (i % 2 == 1) {
                        d = d.scale(-1);
                    }
                    lanes.add(d);
                    laneStarts.add(new Vec3(tp.x, groundY, tp.z).subtract(d.scale(echoLen / 2)));
                }
                fronts = new double[count];
                len = echoLen;
                // Echo charges are the size of a shown knight.
                hw = boss.getBbWidth() / 2.0 + 0.3;
            }
            default -> { }
        }
        if (boss.getOffhandItem().getItem() instanceof ShieldItem) {
            boss.startUsingItem(InteractionHand.OFF_HAND);
        }
        level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.ARMOR_EQUIP_IRON.value(), SoundSource.HOSTILE, 1.0f, 0.6f);
        stat("warn_" + act.name().toLowerCase());
    }

    // ---------------------------------------------------------------- warn

    private void tickWarn(ServerLevel level) {
        int warn = windup();
        hold();
        if (act == Act.LANCE || act == Act.VOLLEY || act == Act.PHALANX) {
            face(dir);
        }
        if (t % 3 == 1) {
            switch (act) {
                case LANCE, PHALANX -> hitLaneMark(level, new Vec3(start.x, groundY + 0.02, start.z), dir, len, hw, boss.getBbWidth() / 2.0 + 0.3);
                case VOLLEY -> {
                    for (Vec3 d : lanes) {
                        hitLaneMark(level, new Vec3(start.x, groundY + 0.02, start.z), d, len, hw, 0.3);
                    }
                }
                case QUAKE -> Telegraph.circle(level, start, n("quake_radius", 4), (double) t / warn, Telegraph.WARN);
                case OATH, ECHO -> {
                    for (int i = 0; i < lanes.size(); i++) {
                        hitLaneMark(level, laneStarts.get(i).add(0, 0.02, 0), lanes.get(i), len, hw, hw);
                    }
                    Telegraph.circle(level, new Vec3(boss.getX(), groundY, boss.getZ()), 2.0, (double) t / warn, Telegraph.RUNE);
                }
                default -> { }
            }
        }
        if (t >= warn) {
            boss.stopUsingItem();
            boss.switchToFormation(KnightPhantom.Formation.ATTACK_PLAYER_ATTACK);
            front = 0;
            java.util.Arrays.fill(fronts, 0);
            hit.clear();
            level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1.0f, 0.5f);
            next(Step.STRIKE);
            stat("strike_" + act.name().toLowerCase());
        }
    }

    // ---------------------------------------------------------------- strike

    private void tickStrike(ServerLevel level) {
        switch (act) {
            case LANCE -> strikeLane(level, n("lance_speed", 1.1), n("lance_damage", 10), "lance_hit");
            case PHALANX -> strikeLane(level, n("phalanx_speed", 0.6), n("phalanx_damage", 9), "phalanx_hit");
            case VOLLEY -> strikeVolley(level);
            case QUAKE -> strikeQuake(level);
            case OATH, ECHO -> strikeEcho(level);
            default -> finish();
        }
    }

    /** The knight itself runs the marked lane; anyone its body passes is hit. */
    private void strikeLane(ServerLevel level, double speed, double damage, String key) {
        double prev = front;
        front = Math.min(len, front + speed);
        face(dir);
        Vec3 at = start.add(dir.scale(front));
        if (t % 3 == 0 && front < len) {
            // the part of the lane still ahead stays marked
            hitLaneMark(level, new Vec3(at.x, groundY + 0.02, at.z), dir, len - front, hw, boss.getBbWidth() / 2.0 + 0.3);
        }
        boss.setPos(at.x, groundY, at.z);
        hold();
        if (t % 2 == 0) {
            level.sendParticles(ParticleTypes.SMOKE, at.x, groundY + 1.5, at.z, 4, hw * 0.4, 0.6, hw * 0.4, 0.01);
        }
        double depth = boss.getBbWidth() / 2.0 + 0.3;
        for (Player p : victims(level)) {
            if (hit.contains(p.getUUID())) {
                continue;
            }
            Vec3 rel = new Vec3(p.getX() - start.x, 0, p.getZ() - start.z);
            double along = rel.dot(dir);
            double lateral = Math.abs(rel.x * -dir.z + rel.z * dir.x);
            if (along >= prev - depth && along <= front + depth && lateral <= hw && inHeight(p, groundY - 0.5, groundY + boss.getBbHeight())) {
                hit.add(p.getUUID());
                hurt(level, p, damage, dir.scale(-1.2), key);
            }
        }
        if (act == Act.PHALANX && gapStart != null && boss.tickCount < gapUntil) {
            // leader only: count players standing in the open slot as the line passes them
            for (Player p : victims(level)) {
                Vec3 rel = new Vec3(p.getX() - gapStart.x, 0, p.getZ() - gapStart.z);
                double along = rel.dot(gapDir);
                double lateral = Math.abs(rel.x * -gapDir.z + rel.z * gapDir.x);
                if (along >= prev && along < front && lateral <= gapHw) {
                    stat("phalanx_gap_pass");
                }
            }
        }
        if (front >= len) {
            stat(act.name().toLowerCase() + "_done");
            next(Step.EXPOSED);
        }
    }

    /** Thrown axes fly straight down their marked lanes at chest height. */
    private void strikeVolley(ServerLevel level) {
        double speed = n("axe_speed", 0.9);
        double axeY = groundY + n("axe_height", 1.2);
        boolean all = true;
        Item item = TFItems.KNIGHTMETAL_AXE.get();
        for (int i = 0; i < lanes.size(); i++) {
            double prev = fronts[i];
            fronts[i] = Math.min(len, fronts[i] + speed);
            if (fronts[i] < len) {
                all = false;
            }
            Vec3 d = lanes.get(i);
            Vec3 at = start.add(d.scale(fronts[i]));
            if (t % 3 == 0 && fronts[i] < len) {
                hitLaneMark(level, new Vec3(at.x, groundY + 0.02, at.z), d, len - fronts[i], hw, 0.3);
            }
            level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, item), at.x, axeY, at.z, 2, 0.1, 0.1, 0.1, 0.02);
            for (Player p : victims(level)) {
                if (hit.contains(p.getUUID())) {
                    continue;
                }
                Vec3 rel = new Vec3(p.getX() - start.x, 0, p.getZ() - start.z);
                double along = rel.dot(d);
                double lateral = Math.abs(rel.x * -d.z + rel.z * d.x);
                if (along >= prev - 0.3 && along <= fronts[i] + 0.3 && lateral <= hw && inHeight(p, axeY - 0.5, axeY + 0.5)) {
                    hit.add(p.getUUID());
                    hurt(level, p, n("axe_damage", 6), d.scale(-1), "volley_hit");
                }
            }
        }
        if (t == 1) {
            level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.TRIDENT_THROW.value(), SoundSource.HOSTILE, 1.0f, 0.6f);
        }
        if (all) {
            stat("volley_done");
            next(Step.EXPOSED);
        }
    }

    /** Drop onto the marked ring and shake the floor; a jump clears it. */
    private void strikeQuake(ServerLevel level) {
        double y = Math.max(groundY, boss.getY() - n("quake_drop_speed", 1.0));
        boss.setPos(start.x, y, start.z);
        hold();
        if (t == 1) {
            stat("quake_drop");
        }
        if (y > groundY + 1.0e-3) {
            return;
        }
        double r = n("quake_radius", 4);
        double clear = n("quake_clear_height", 0.8);
        level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 1.0f, 0.5f);
        Telegraph.burst(level, start, r, Telegraph.WARN);
        level.sendParticles(ParticleTypes.EXPLOSION, start.x, groundY + 0.2, start.z, 1, 0, 0, 0, 0);
        for (Player p : victims(level)) {
            double dx = p.getX() - start.x;
            double dz = p.getZ() - start.z;
            double lift = p.getY() - groundY;
            if (Math.sqrt(dx * dx + dz * dz) > r || lift < -1.5) {
                continue;
            }
            if (lift < clear) {
                hurt(level, p, n("quake_damage", 8), new Vec3(-dx, 0, -dz).normalize(), "quake_hit");
                p.push(0, 0.4, 0);
                p.hurtMarked = true;
            } else {
                stat("quake_jumped");
            }
        }
        stat("quake_done");
        next(Step.EXPOSED);
    }

    /** Echoes of fallen knights charge the marked lanes one after another. */
    private void strikeEcho(ServerLevel level) {
        double speed = n("echo_speed", 1.2);
        int stagger = (int) n("echo_stagger", 10);
        boolean all = true;
        double depth = hw;
        for (int i = 0; i < lanes.size(); i++) {
            if (t < i * stagger) {
                all = false;
                // later lanes stay marked until their echo runs
                if (t % 3 == 0) {
                    hitLaneMark(level, laneStarts.get(i).add(0, 0.02, 0), lanes.get(i), len, hw, hw);
                }
                continue;
            }
            double prev = fronts[i];
            fronts[i] = Math.min(len, fronts[i] + speed);
            if (fronts[i] < len) {
                all = false;
            }
            Vec3 d = lanes.get(i);
            Vec3 s = laneStarts.get(i);
            Vec3 at = s.add(d.scale(fronts[i]));
            if (t % 3 == 0 && fronts[i] < len) {
                hitLaneMark(level, new Vec3(at.x, groundY + 0.02, at.z), d, len - fronts[i], hw, hw);
            }
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, at.x, groundY + 1.0, at.z, 6, hw * 0.4, 0.8, hw * 0.4, 0.01);
            level.sendParticles(ParticleTypes.SMOKE, at.x, groundY + 2.0, at.z, 3, hw * 0.4, 0.6, hw * 0.4, 0.01);
            for (Player p : victims(level)) {
                UUID key = new UUID(p.getUUID().getMostSignificantBits(), p.getUUID().getLeastSignificantBits() + i + 1);
                if (hit.contains(key)) {
                    continue;
                }
                Vec3 rel = new Vec3(p.getX() - s.x, 0, p.getZ() - s.z);
                double along = rel.dot(d);
                double lateral = Math.abs(rel.x * -d.z + rel.z * d.x);
                if (along >= prev - depth && along <= fronts[i] + depth && lateral <= hw && inHeight(p, groundY - 0.5, groundY + boss.getBbHeight())) {
                    hit.add(key);
                    hurt(level, p, n("echo_damage", 8), d.scale(-1), "echo_hit");
                }
            }
        }
        if (all) {
            boss.removeTag(KnightPhantomRework.TAG_UNTOUCHABLE);
            stat(act.name().toLowerCase() + "_done");
            BlockPos h = home();
            groundY = floorAt(level, h.getX() + 0.5, h.getZ() + 0.5, h.getY() + 1);
            next(Step.EXPOSED);
        }
    }

    // ---------------------------------------------------------------- exposed

    private void tickExposed(ServerLevel level) {
        int total = (int) n("exposed_ticks", 50);
        if (act == Act.OATH || act == Act.ECHO) {
            // the caller sinks to the floor to be punished
            steer(new Vec3(boss.getX(), groundY, boss.getZ()), 0.4);
        } else {
            hold();
        }
        if (t == 1) {
            stat("exposed");
        }
        if (t % 6 == 0) {
            level.sendParticles(ParticleTypes.CRIT, boss.getX(), boss.getY() + boss.getBbHeight() * 0.8, boss.getZ(), 4, 0.4, 0.2, 0.4, 0.05);
        }
        if (t >= total) {
            finish();
        }
    }
}
