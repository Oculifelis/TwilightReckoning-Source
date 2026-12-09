package dev.twilightreckoning.boss.dread;

import dev.twilightreckoning.boss.BossTuning;
import dev.twilightreckoning.boss.Telegraph;
import dev.twilightreckoning.boss.lich.LichRework;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import twilightforest.init.TFBlocks;

/**
 * The Dread's fight. Every damaging move is telegraphed on the floor and the mark is the hit area (for the darkness
 * pulse the marks are the safe areas): a body that touches a marked hit area (centre within the mark plus
 * "hit_margin", half a player's width) is hit.
 * <p>
 * Phase 1, anchors: four rune anchors stand round the hall, each a pillar of castle rune brick in its own colour with a
 * crystal on top chained to the Dread. While any stands the Dread cannot be hurt and stays chained in the middle.
 * Chains lash from the standing anchors along marked lines toward the target, and an anchor that is struck lashes at
 * whoever struck it. Each anchor breaks after "anchor_hits" hits; breaking all four ends phase 1.
 * <p>
 * Phase 2, free: the Dread walks the hall with marked ground slams, a chain sweep round itself at ankle height (jump
 * it, or stand in the marked gap in the chain), and floor squares that are marked and then drop away; the floor comes
 * back after "drop_restore" ticks.
 * <p>
 * Phase 3, darkness ("dark_health"): the light goes, darkness falls on anyone outside the light pillars, and the
 * Dread sends dark pulses through the hall. A pulse hits everyone except those inside a light pillar's circle or on
 * the marked safe ring. Slams, lashes and drops keep coming between pulses.
 * <p>
 * Expert (tuning "expert_mode"): at "relight_health" the broken anchors light up again and must be broken a second
 * time while phase 3 goes on; the Dread cannot be hurt until they are.
 */
public final class DreadFightGoal extends Goal {
    /** Counters for the headless check. */
    public static final Map<String, Integer> STATS = new ConcurrentHashMap<>();
    /** Health victims lost from this goal's own hits, summed (headless check compares it to the real loss). */
    public static volatile double markedLoss;
    /** True only while the goal itself deals damage; any other damage from the Dread is blocked. */
    static volatile boolean dealing;
    /** Newest marked lash: floor start, unit direction, length, half width (headless check). */
    public static volatile Vec3 lineStart = Vec3.ZERO;
    public static volatile Vec3 lineDir = new Vec3(1, 0, 0);
    public static volatile double lineLength;
    public static volatile double lineHalf;
    public static volatile int lineSerial;
    /** Newest marked floor squares: the block positions of each square's centre column, and the half size. */
    public static volatile List<BlockPos> squaresNow = List.of();
    public static volatile int squareHalf;
    public static volatile int dropSerial;
    /** Newest chain sweep: centre, radius and the marked gap (headless check). */
    public static volatile Vec3 sweepCentre = Vec3.ZERO;
    public static volatile double sweepRadius;
    public static volatile double sweepGapIn;
    public static volatile double sweepGapOut;
    public static volatile int sweepSerial;
    /** Light pillars standing now and their radius; newest pulse's safe ring (headless check). */
    public static volatile List<Vec3> pillarsNow = List.of();
    public static volatile double pillarRadius;
    public static volatile Vec3 pulseCentre = Vec3.ZERO;
    public static volatile double ringRadius;
    public static volatile double ringHalf;
    public static volatile int pulseSerial;
    /** Anchors standing now, the phase and the act running now (headless check). */
    public static volatile List<EndCrystal> anchorsNow = List.of();
    public static volatile int phaseNow;
    public static volatile String actNow = "NONE";
    /** Blocks the fight has changed and not yet put back (headless check). */
    public static volatile int ledgerSize;

    static final String TAG_ANCHOR = "tr_dread_anchor";
    static final String ANCHOR_OWNER = "tr_dread_owner";
    static final String ANCHOR_SLOT = "tr_dread_slot";
    private static final String SAVE = "tr_dread_fight";
    private static final String SAVE_BLOCKS = "tr_dread_blocks";
    private static final String SAVE_STATES = "tr_dread_states";

    private static final int DARK = 0x2A1638;
    /** Rune colours of the four anchors: pink, blue, yellow, violet, like the castle's rune bricks. */
    private static final int[] RUNE_COLORS = {0xE36FB4, 0x4F86E0, 0xE8C84A, 0x9A5FD6};

    /** Order is synced to the client as the move number; the model's poses read it, so add new moves at the end. */
    private enum Act { NONE, SLAM_WARN, SWEEP_WARN, SWEEP, DROP_WARN, PULSE_WARN, ROAR, RECOVER }

    /** A marked strip of floor a chain lashes along once its warning runs out. */
    private static final class Lash {
        final Vec3 start;
        final Vec3 dir;
        final double length;
        final double half;
        final int warn;
        final double damage;
        /** Anchor colour drawn along the middle of the red strip, so players can tell which anchor lashes; WARN for none. */
        final int color;
        int t;

        Lash(Vec3 start, Vec3 dir, double length, double half, int warn, double damage, int color) {
            this.start = start;
            this.dir = dir;
            this.length = length;
            this.half = half;
            this.warn = warn;
            this.damage = damage;
            this.color = color;
        }
    }

    /** One rune anchor: where it stands, its crystal, its pillar blocks, hits taken. */
    private static final class Anchor {
        final int slot;
        final Vec3 base;
        EndCrystal crystal;
        boolean broken;
        int hits;
        int lastHitTick = -100;
        int lashCd;
        final List<BlockPos> pillar = new ArrayList<>();

        Anchor(int slot, Vec3 base) {
            this.slot = slot;
            this.base = base;
        }
    }

    /** A floor square that dropped away, and when it comes back. */
    private static final class Hole {
        final List<BlockPos> blocks = new ArrayList<>();
        int timer;
    }

    private final DreadEntity boss;
    private boolean loaded;
    private boolean started;
    private int phase = 1;
    private boolean relit;
    private Act act = Act.NONE;
    private Act lastAttack = Act.NONE;
    private int t;
    private int cd = 40;
    private int volleyCd = 30;
    private Vec3 centre;
    private double floorY;
    private final List<Anchor> anchors = new ArrayList<>();
    private final List<Lash> lashes = new ArrayList<>();
    private final List<int[]> pendingLashes = new ArrayList<>();
    private final List<Hole> holes = new ArrayList<>();
    /** Every block this fight changed, with what was there before. Restored at the end and saved across reloads. */
    private final Map<BlockPos, BlockState> ledger = new LinkedHashMap<>();
    private final Set<UUID> hitThisAct = new HashSet<>();
    // slam
    private final List<Vec3> slamSpots = new ArrayList<>();
    // sweep
    private Vec3 sweepAt = Vec3.ZERO;
    private double sweepAngle;
    private double sweepR;
    private double gapIn;
    private double gapOut;
    private double sweepGround;
    // drop
    private final List<BlockPos> squares = new ArrayList<>();
    private int half;
    // darkness
    private final List<Vec3> pillars = new ArrayList<>();
    private Vec3 pulseAt = Vec3.ZERO;
    private double ring;
    private int sinceDark;
    private int attacksSincePulse;

    public DreadFightGoal(DreadEntity boss) {
        this.boss = boss;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
    }

    private static double n(String key, double fallback) {
        return BossTuning.num(DreadRework.NAME, key, fallback);
    }

    private static void stat(String key) {
        STATS.merge(key, 1, Integer::sum);
    }

    @Override
    public boolean canUse() {
        // Always on: the anchors, held floor squares and darkness need ticking even while nobody is in reach.
        return boss.isAlive();
    }

    @Override
    public boolean canContinueToUse() {
        return boss.isAlive();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void stop() {
        lashes.clear();
        pendingLashes.clear();
        act = Act.NONE;
        actNow = "NONE";
        boss.setAnim(0);
    }

    private boolean expert(ServerLevel level) {
        String mode = BossTuning.text(DreadRework.NAME, "expert_mode", "hard");
        return mode.equals("always") || (mode.equals("hard") && level.getDifficulty() == Difficulty.HARD);
    }

    private float healthFrac() {
        return boss.getHealth() / boss.getMaxHealth();
    }

    private double margin() {
        return n("hit_margin", 0.3);
    }

    /** A damaging wind-up raised to the shared minimum for its damage. */
    private static int warn(double ticks, double damage) {
        return Telegraph.windup(DreadRework.NAME, ticks, damage);
    }

    private void begin(Act a) {
        act = a;
        actNow = a.name();
        boss.setAnim(a.ordinal());
        t = 0;
        hitThisAct.clear();
    }

    private void endAct(int cooldown) {
        act = Act.NONE;
        actNow = "NONE";
        boss.setAnim(0);
        cd = cooldown;
    }

    private void hold() {
        boss.getNavigation().stop();
        boss.setDeltaMovement(new Vec3(0, boss.getDeltaMovement().y, 0));
    }

    private static Vec3 flat(Vec3 v) {
        Vec3 f = new Vec3(v.x, 0, v.z);
        return f.lengthSqr() < 1.0e-6 ? new Vec3(1, 0, 0) : f.normalize();
    }

    private static double flatDist(Entity e, Vec3 c) {
        double dx = e.getX() - c.x;
        double dz = e.getZ() - c.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    private static void dust(ServerLevel level, double x, double y, double z, int color, float size) {
        level.sendParticles(new DustParticleOptions(color, size), x, y, z, 1, 0, 0, 0, 0);
    }

    /** Top of the first solid block at or below y (searching 16 down); the given y when none is found. */
    static double floorAt(ServerLevel level, double x, double y, double z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(Math.floor(x), Math.floor(y), Math.floor(z));
        for (int i = 0; i < 16; i++) {
            BlockState s = level.getBlockState(p);
            if (!s.getCollisionShape(level, p).isEmpty()) {
                return p.getY() + s.getCollisionShape(level, p).max(Direction.Axis.Y);
            }
            p.move(0, -1, 0);
        }
        return y;
    }

    /** Standing spot near the given height: solid below, two clear blocks above. Null if none. */
    private static Vec3 stand(ServerLevel level, double x, double y, double z) {
        int bx = Mth.floor(x);
        int bz = Mth.floor(z);
        int top = Mth.floor(y) + 3;
        for (int by = top; by > top - 10; by--) {
            BlockPos feet = new BlockPos(bx, by, bz);
            if (!level.getBlockState(feet.below()).getCollisionShape(level, feet.below()).isEmpty()
                    && level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                    && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()) {
                return new Vec3(bx + 0.5, by, bz + 0.5);
            }
        }
        return null;
    }

    /** What can be hit: every player in the level plus the current target, which may be a pet or other mob. */
    private List<LivingEntity> victims(ServerLevel level) {
        List<LivingEntity> out = new ArrayList<>();
        for (Player p : level.players()) {
            if (!p.isSpectator() && !p.isCreative() && p.isAlive() && p.distanceToSqr(boss) < 64 * 64) {
                out.add(p);
            }
        }
        LivingEntity target = boss.getTarget();
        if (target != null && target != boss && !out.contains(target) && target.level() == level && target.isAlive()
                && !(target instanceof Player p && (p.isSpectator() || p.isCreative()))) {
            out.add(target);
        }
        return out;
    }

    private void hurt(ServerLevel level, LivingEntity p, double damage, String key) {
        float before = p.getHealth() + p.getAbsorptionAmount();
        dealing = true;
        try {
            p.hurtServer(level, boss.damageSources().mobAttack(boss), (float) damage);
        } finally {
            dealing = false;
        }
        float lost = before - (p.getHealth() + p.getAbsorptionAmount());
        stat(key);
        if (lost > 0) {
            markedLoss += lost;
            stat(key + "_dmg");
        }
    }

    /** Flat distance from e to the segment a..b. */
    private static double segDist(LivingEntity e, Vec3 a, Vec3 b) {
        double abx = b.x - a.x;
        double abz = b.z - a.z;
        double len2 = abx * abx + abz * abz;
        double s = len2 < 1.0e-9 ? 0 : ((e.getX() - a.x) * abx + (e.getZ() - a.z) * abz) / len2;
        s = Math.max(0, Math.min(1, s));
        double dx = e.getX() - (a.x + abx * s);
        double dz = e.getZ() - (a.z + abz * s);
        return Math.sqrt(dx * dx + dz * dz);
    }

    /** Outline of a strip of floor. The outline is the hit area. */
    private static void strip(ServerLevel level, Vec3 a, Vec3 dir, double length, double half, int color) {
        Vec3 side = new Vec3(-dir.z, 0, dir.x).scale(half);
        Vec3 b = a.add(dir.scale(length));
        Vec3 lift = new Vec3(0, 0.08, 0);
        Telegraph.line(level, a.add(side).add(lift), b.add(side).add(lift), color);
        Telegraph.line(level, a.subtract(side).add(lift), b.subtract(side).add(lift), color);
        Telegraph.line(level, b.add(side).add(lift), b.subtract(side).add(lift), color);
        Telegraph.line(level, a.add(side).add(lift), a.subtract(side).add(lift), color);
    }

    /** Outline of a floor square of blocks centred on c (half blocks each way), filling inward as progress goes 0 to 1. */
    private static void square(ServerLevel level, BlockPos c, int half, double y, double progress, int color) {
        double x0 = c.getX() - half;
        double x1 = c.getX() + half + 1;
        double z0 = c.getZ() - half;
        double z1 = c.getZ() + half + 1;
        Telegraph.line(level, new Vec3(x0, y, z0), new Vec3(x1, y, z0), color);
        Telegraph.line(level, new Vec3(x1, y, z0), new Vec3(x1, y, z1), color);
        Telegraph.line(level, new Vec3(x1, y, z1), new Vec3(x0, y, z1), color);
        Telegraph.line(level, new Vec3(x0, y, z1), new Vec3(x0, y, z0), color);
        double in = (half + 0.5) * (1 - Math.max(0, Math.min(1, progress)));
        double cx = c.getX() + 0.5;
        double cz = c.getZ() + 0.5;
        if (in > 0.2) {
            Telegraph.line(level, new Vec3(cx - in, y, cz - in), new Vec3(cx + in, y, cz - in), color);
            Telegraph.line(level, new Vec3(cx + in, y, cz + in), new Vec3(cx - in, y, cz + in), color);
        }
    }

    // ---------------------------------------------------------------- saved state

    private void save() {
        int mask = 0;
        for (Anchor a : anchors) {
            if (a.broken) {
                mask |= 1 << a.slot;
            }
        }
        var tag = boss.getPersistentData();
        tag.putIntArray(SAVE, new int[] {started ? 1 : 0, phase, relit ? 1 : 0, mask,
                centre == null ? 0 : Mth.floor(centre.x), centre == null ? 0 : Mth.floor(floorY), centre == null ? 0 : Mth.floor(centre.z)});
        saveLedger();
    }

    private void saveLedger() {
        long[] pos = new long[ledger.size()];
        int[] states = new int[ledger.size()];
        int i = 0;
        for (Map.Entry<BlockPos, BlockState> e : ledger.entrySet()) {
            pos[i] = e.getKey().asLong();
            states[i] = Block.getId(e.getValue());
            i++;
        }
        boss.getPersistentData().putLongArray(SAVE_BLOCKS, pos);
        boss.getPersistentData().putIntArray(SAVE_STATES, states);
        ledgerSize = ledger.size();
    }

    /** First tick: put back blocks a saved fight changed, drop leftover anchors, and pick the fight up where it was. */
    private void load(ServerLevel level) {
        loaded = true;
        var tag = boss.getPersistentData();
        long[] pos = tag.getLongArray(SAVE_BLOCKS).orElse(new long[0]);
        int[] states = tag.getIntArray(SAVE_STATES).orElse(new int[0]);
        for (int i = 0; i < pos.length && i < states.length; i++) {
            ledger.put(BlockPos.of(pos[i]), Block.stateById(states[i]));
        }
        restoreAll(level);
        for (EndCrystal c : level.getEntitiesOfClass(EndCrystal.class, boss.getBoundingBox().inflate(48),
                e -> e.entityTags().contains(TAG_ANCHOR) && boss.getUUID().toString().equals(e.getPersistentData().getStringOr(ANCHOR_OWNER, "")))) {
            c.discard();
        }
        int[] s = tag.getIntArray(SAVE).orElse(null);
        boss.removeTag(LichRework.TAG_UNTOUCHABLE);
        if (s == null || s.length < 7 || s[0] == 0) {
            return;
        }
        started = true;
        phase = s[1];
        relit = s[2] != 0;
        centre = new Vec3(s[4] + 0.5, s[5], s[6] + 0.5);
        floorY = s[5];
        boolean anchorsUp = phase == 1 || relit;
        placeAnchorSpots(level);
        for (Anchor a : anchors) {
            a.broken = !anchorsUp || (s[3] & (1 << a.slot)) != 0;
            if (!a.broken) {
                raise(level, a);
            }
        }
        if (phase == 3) {
            placePillars(level);
        }
        refreshAnchors();
    }

    // ---------------------------------------------------------------- tick

    @Override
    public void tick() {
        if (!(boss.level() instanceof ServerLevel level)) {
            return;
        }
        if (!loaded) {
            load(level);
        }
        LivingEntity target = boss.getTarget();
        tickHoles(level);
        tickLashes(level);
        if (!started) {
            if (target == null || !target.isAlive()) {
                return;
            }
            startFight(level);
        }
        tickAnchors(level, target);
        if (phase == 3) {
            tickDarkness(level);
        }
        if (phase >= 2 && phase < 3 && healthFrac() <= n("dark_health", 0.4)) {
            enterDark(level);
        }
        if (phase == 3 && !relit && expert(level) && healthFrac() <= n("relight_health", 0.3)) {
            relight(level);
        }
        if (act == Act.NONE) {
            if (target == null || !target.isAlive()) {
                hold();
                return;
            }
            boss.getLookControl().setLookAt(target, 30, 30);
            if (anyAnchorStanding()) {
                // Chained to the anchors: it holds the middle and the anchors fight for it.
                walkTo(centre, 1.5);
                if (phase == 1) {
                    return;
                }
            } else {
                approach(target);
            }
            if (cd > 0) {
                cd--;
            } else {
                choose(level, target);
            }
        } else {
            runAct(level, target);
        }
    }

    private void walkTo(Vec3 spot, double near) {
        if (boss.position().distanceToSqr(spot) > near * near) {
            boss.getNavigation().moveTo(spot.x, spot.y, spot.z, 1.0);
        } else {
            hold();
        }
    }

    private void approach(LivingEntity target) {
        if (boss.distanceToSqr(target) > n("keep_distance", 4.0) * n("keep_distance", 4.0)) {
            boss.getNavigation().moveTo(target, 1.0);
        } else {
            hold();
        }
    }

    private void startFight(ServerLevel level) {
        started = true;
        phase = 1;
        Vec3 home = boss.getRestrictionPoint() != null && boss.isRestrictionPointValid(level.dimension())
                ? Vec3.atBottomCenterOf(boss.getRestrictionPoint().pos()) : boss.position();
        Vec3 spot = stand(level, home.x, home.y + 1, home.z);
        centre = spot != null ? spot : new Vec3(home.x, floorAt(level, home.x, home.y + 0.5, home.z), home.z);
        floorY = centre.y;
        placeAnchorSpots(level);
        for (Anchor a : anchors) {
            raise(level, a);
        }
        refreshAnchors();
        stat("fight_start");
        level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.CHAIN_PLACE, SoundSource.HOSTILE, 2.0f, 0.5f);
        save();
    }

    private void choose(ServerLevel level, LivingEntity target) {
        if (phase == 3 && !anyAnchorStanding() && attacksSincePulse >= (int) n("attacks_between_pulses", 1)) {
            startPulse(level);
            return;
        }
        if (phase == 3 && anyAnchorStanding() && attacksSincePulse >= 2) {
            startPulse(level);
            return;
        }
        List<Act> options = new ArrayList<>(List.of(Act.SLAM_WARN, Act.SWEEP_WARN, Act.DROP_WARN));
        if (options.size() > 1) {
            options.remove(lastAttack);
        }
        Act pick = options.get(boss.getRandom().nextInt(options.size()));
        // Phase 3 trades the sweep for lashes from the Dread's own chains.
        if (phase == 3 && pick == Act.SWEEP_WARN && !anyAnchorStanding()) {
            lashFromBoss(level, target);
            lastAttack = Act.SWEEP_WARN;
            attacksSincePulse++;
            cd = (int) n("cooldown", 40);
            return;
        }
        lastAttack = pick;
        attacksSincePulse++;
        switch (pick) {
            case SLAM_WARN -> startSlam(level, target);
            case SWEEP_WARN -> startSweep(level, target);
            default -> startDrop(level, target);
        }
    }

    private void runAct(ServerLevel level, LivingEntity target) {
        t++;
        switch (act) {
            case SLAM_WARN -> tickSlam(level);
            case SWEEP_WARN -> tickSweepWarn(level);
            case SWEEP -> tickSweep(level);
            case DROP_WARN -> tickDropWarn(level);
            case PULSE_WARN -> tickPulseWarn(level);
            case ROAR -> tickRoar(level);
            case RECOVER -> {
                hold();
                if (t >= (int) n("recover_ticks", 16)) {
                    endAct((int) n("cooldown", 40));
                }
            }
            default -> endAct(20);
        }
    }

    // ---------------------------------------------------------------- anchors and lashes

    private boolean anyAnchorStanding() {
        for (Anchor a : anchors) {
            if (!a.broken) {
                return true;
            }
        }
        return false;
    }

    private void placeAnchorSpots(ServerLevel level) {
        anchors.clear();
        double r = n("anchor_radius", 9.0);
        for (int i = 0; i < 4; i++) {
            double a = Math.PI / 4 + i * Math.PI / 2;
            double x = centre.x + Math.cos(a) * r;
            double z = centre.z + Math.sin(a) * r;
            Vec3 spot = stand(level, x, floorY + 1, z);
            anchors.add(new Anchor(i, spot != null ? spot : new Vec3(Mth.floor(x) + 0.5, floorY, Mth.floor(z) + 0.5)));
        }
    }

    private static BlockState runeBrick(int slot) {
        return switch (slot) {
            case 0 -> TFBlocks.PINK_CASTLE_RUNE_BRICK.get().defaultBlockState();
            case 1 -> TFBlocks.BLUE_CASTLE_RUNE_BRICK.get().defaultBlockState();
            case 2 -> TFBlocks.YELLOW_CASTLE_RUNE_BRICK.get().defaultBlockState();
            default -> TFBlocks.VIOLET_CASTLE_RUNE_BRICK.get().defaultBlockState();
        };
    }

    /** Builds the anchor's rune pillar (only into empty space) and sets its crystal on top, chained to the Dread. */
    private void raise(ServerLevel level, Anchor a) {
        int height = (int) n("anchor_height", 3);
        BlockPos foot = BlockPos.containing(a.base.x, a.base.y + 0.01, a.base.z);
        int top = 0;
        for (int i = 0; i < height; i++) {
            BlockPos p = foot.above(i);
            BlockState was = level.getBlockState(p);
            if (!was.isAir() && !was.canBeReplaced()) {
                break;
            }
            ledger.putIfAbsent(p.immutable(), was);
            level.setBlock(p, runeBrick(a.slot), Block.UPDATE_ALL);
            a.pillar.add(p.immutable());
            top = i + 1;
        }
        EndCrystal crystal = new EndCrystal(level, a.base.x, a.base.y + top, a.base.z);
        crystal.setShowBottom(false);
        crystal.setBeamTarget(BlockPos.containing(boss.getX(), boss.getY() + boss.getBbHeight() * 0.5, boss.getZ()));
        crystal.addTag(TAG_ANCHOR);
        crystal.getPersistentData().putString(ANCHOR_OWNER, boss.getUUID().toString());
        crystal.getPersistentData().putInt(ANCHOR_SLOT, a.slot);
        level.addFreshEntity(crystal);
        a.crystal = crystal;
        a.broken = false;
        a.hits = 0;
        a.lashCd = 20 + a.slot * 6;
        level.sendParticles(ParticleTypes.END_ROD, a.base.x, a.base.y + top + 0.5, a.base.z, 20, 0.3, 0.6, 0.3, 0.05);
        boss.addTag(LichRework.TAG_UNTOUCHABLE);
    }

    private void refreshAnchors() {
        List<EndCrystal> up = new ArrayList<>();
        for (Anchor a : anchors) {
            if (!a.broken && a.crystal != null) {
                up.add(a.crystal);
            }
        }
        anchorsNow = List.copyOf(up);
        phaseNow = phase;
        if (up.isEmpty()) {
            boss.removeTag(LichRework.TAG_UNTOUCHABLE);
        } else {
            boss.addTag(LichRework.TAG_UNTOUCHABLE);
        }
    }

    private void clearPillar(ServerLevel level, Anchor a) {
        for (BlockPos p : a.pillar) {
            BlockState was = ledger.remove(p);
            if (was != null && level.isLoaded(p) && level.getBlockState(p).is(runeBrick(a.slot).getBlock())) {
                level.setBlock(p, was, Block.UPDATE_ALL);
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, runeBrick(a.slot)), p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 12, 0.3, 0.3, 0.3, 0.1);
            }
        }
        a.pillar.clear();
    }

    private void tickAnchors(ServerLevel level, LivingEntity target) {
        if (!anyAnchorStanding()) {
            return;
        }
        for (Anchor a : anchors) {
            if (a.broken) {
                continue;
            }
            // A crystal removed by anything but a hit (a command, another mod) counts as broken.
            if (a.crystal == null || a.crystal.isRemoved()) {
                breakAnchor(level, a);
                continue;
            }
            if (boss.tickCount % 10 == 0) {
                a.crystal.setBeamTarget(BlockPos.containing(boss.getX(), boss.getY() + boss.getBbHeight() * 0.5, boss.getZ()));
                Telegraph.circle(level, a.base, 1.0, (double) (anchorHits() - a.hits) / anchorHits(), RUNE_COLORS[a.slot]);
            }
            if (a.lashCd > 0) {
                a.lashCd--;
            }
        }
        if (target == null || !target.isAlive()) {
            return;
        }
        // Volley: every standing anchor lashes at the target in turn.
        if (--volleyCd <= 0) {
            int stagger = (int) n("lash_stagger", 8);
            int k = 0;
            for (Anchor a : anchors) {
                if (!a.broken) {
                    pendingLashes.add(new int[] {a.slot, k * stagger, target.getId()});
                    k++;
                }
            }
            volleyCd = (int) n(phase == 1 ? "lash_volley_ticks" : "relit_volley_ticks", phase == 1 ? 70 : 110);
            stat("lash_volley");
        }
        Iterator<int[]> it = pendingLashes.iterator();
        while (it.hasNext()) {
            int[] p = it.next();
            if (p[1]-- > 0) {
                continue;
            }
            it.remove();
            Anchor a = anchors.get(p[0]);
            Entity aim = level.getEntity(p[2]);
            if (!a.broken && aim instanceof LivingEntity le && le.isAlive()) {
                lashFrom(level, a, le);
            }
        }
    }

    private int anchorHits() {
        return Math.max(1, (int) n("anchor_hits", 3));
    }

    /** A lash from an anchor's foot along a marked line toward the aim. */
    private void lashFrom(ServerLevel level, Anchor a, LivingEntity aim) {
        Vec3 from = new Vec3(a.base.x, floorAt(level, a.base.x, a.base.y + 0.2, a.base.z), a.base.z);
        Vec3 dir = flat(aim.position().subtract(from));
        double len = Math.min(n("lash_length", 20), flatDist(aim, from) + n("lash_overshoot", 3.0));
        addLash(from, dir, len, warn(n("lash_windup", 30), n("lash_damage", 6)), n("lash_damage", 6), RUNE_COLORS[a.slot]);
    }

    /** Phase 3 without anchors: the Dread swings its own chains, a fan of marked lines. */
    private void lashFromBoss(ServerLevel level, LivingEntity aim) {
        Vec3 from = new Vec3(boss.getX(), floorAt(level, boss.getX(), boss.getY() + 0.2, boss.getZ()), boss.getZ());
        Vec3 dir = flat(aim.position().subtract(from));
        int count = (int) n("dark_lash_count", 3);
        double spread = Math.toRadians(n("dark_lash_spread", 30));
        for (int i = 0; i < count; i++) {
            double off = (i - (count - 1) / 2.0) * spread;
            Vec3 d = new Vec3(dir.x * Math.cos(off) - dir.z * Math.sin(off), 0, dir.x * Math.sin(off) + dir.z * Math.cos(off));
            addLash(from, d, n("lash_length", 20), warn(n("lash_windup", 30), n("lash_damage", 6)) + i * 4, n("lash_damage", 6), Telegraph.WARN);
        }
        stat("boss_lash");
    }

    private void addLash(Vec3 from, Vec3 dir, double len, int warn, double damage, int color) {
        double h = n("lash_half_width", 0.8);
        lashes.add(new Lash(from, dir, len, h, warn, damage, color));
        lineStart = from;
        lineDir = dir;
        lineLength = len;
        lineHalf = h;
        lineSerial++;
        stat("lash");
    }

    private void tickLashes(ServerLevel level) {
        Iterator<Lash> it = lashes.iterator();
        while (it.hasNext()) {
            Lash l = it.next();
            l.t++;
            if (l.t < l.warn) {
                if (l.t % 3 == 1) {
                    strip(level, l.start, l.dir, l.length, l.half, Telegraph.WARN);
                    if (l.color != Telegraph.WARN) {
                        Vec3 lift = new Vec3(0, 0.08, 0);
                        Telegraph.line(level, l.start.add(lift), l.start.add(l.dir.scale(l.length)).add(lift), l.color);
                    }
                }
                continue;
            }
            Vec3 end = l.start.add(l.dir.scale(l.length));
            for (int i = 0; i <= (int) (l.length * 2); i++) {
                Vec3 p = l.start.add(l.dir.scale(i * 0.5));
                level.sendParticles(ParticleTypes.CRIT, p.x, p.y + 0.3, p.z, 1, 0.05, 0.05, 0.05, 0);
            }
            level.playSound(null, l.start.x, l.start.y, l.start.z, SoundEvents.CHAIN_BREAK, SoundSource.HOSTILE, 1.2f, 0.6f);
            for (LivingEntity p : victims(level)) {
                double lift = p.getY() - l.start.y;
                if (lift > -1.5 && lift < 2.5 && segDist(p, l.start, end) <= l.half + margin()) {
                    hurt(level, p, l.damage, "lash_hit");
                    p.push(l.dir.x * 0.4, 0.2, l.dir.z * 0.4);
                    p.hurtMarked = true;
                }
            }
            it.remove();
        }
    }

    /** A hit on an anchor crystal (the crystal itself cannot be hurt; the hit is counted here). */
    void onAnchorHit(ServerLevel level, EndCrystal crystal, Entity attacker) {
        for (Anchor a : anchors) {
            if (a.broken || a.crystal != crystal) {
                continue;
            }
            // One swing can ask the crystal more than once.
            if (boss.tickCount - a.lastHitTick < 5) {
                return;
            }
            a.lastHitTick = boss.tickCount;
            a.hits++;
            stat("anchor_hit");
            level.sendParticles(new DustParticleOptions(RUNE_COLORS[a.slot], 1.2f), crystal.getX(), crystal.getY() + 0.5, crystal.getZ(), 16, 0.4, 0.4, 0.4, 0.05);
            level.playSound(null, crystal.getX(), crystal.getY(), crystal.getZ(), SoundEvents.AMETHYST_BLOCK_HIT, SoundSource.HOSTILE, 1.5f, 0.6f);
            if (a.hits >= anchorHits()) {
                breakAnchor(level, a);
            } else if (attacker instanceof LivingEntity le && a.lashCd <= 0) {
                // The struck anchor answers the one who struck it.
                lashFrom(level, a, le);
                a.lashCd = (int) n("anchor_answer_cooldown", 30);
                stat("anchor_answer");
            }
            return;
        }
    }

    private void breakAnchor(ServerLevel level, Anchor a) {
        a.broken = true;
        if (a.crystal != null && !a.crystal.isRemoved()) {
            level.sendParticles(ParticleTypes.EXPLOSION, a.crystal.getX(), a.crystal.getY(), a.crystal.getZ(), 1, 0, 0, 0, 0);
            a.crystal.discard();
        }
        a.crystal = null;
        clearPillar(level, a);
        pendingLashes.removeIf(p -> p[0] == a.slot);
        level.playSound(null, a.base.x, a.base.y, a.base.z, SoundEvents.CHAIN_BREAK, SoundSource.HOSTILE, 2.0f, 0.5f);
        stat("anchor_broken");
        refreshAnchors();
        if (!anyAnchorStanding()) {
            if (phase == 1) {
                phase = 2;
                phaseNow = 2;
                stat("phase2");
                Telegraph.phase(level, boss);
                lashes.clear();
                begin(Act.ROAR);
            } else {
                stat("relight_broken");
                begin(Act.ROAR);
            }
        }
        save();
    }

    /** Expert: the broken anchors light up again and the Dread is out of reach until they break once more. */
    private void relight(ServerLevel level) {
        relit = true;
        for (Anchor a : anchors) {
            raise(level, a);
        }
        refreshAnchors();
        volleyCd = 40;
        stat("expert_relight");
        Telegraph.phase(level, boss);
        level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 2.0f, 0.5f);
        save();
    }

    private void tickRoar(ServerLevel level) {
        hold();
        if (t == 1) {
            level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.WARDEN_ROAR, SoundSource.HOSTILE, 1.5f, 0.6f);
        }
        if (t % 4 == 0) {
            level.sendParticles(ParticleTypes.LARGE_SMOKE, boss.getX(), boss.getY() + boss.getBbHeight() * 0.6, boss.getZ(), 6, 0.6, 0.8, 0.6, 0.02);
        }
        if (t >= (int) n("roar_ticks", 40)) {
            endAct(20);
        }
    }

    // ---------------------------------------------------------------- slams

    private void startSlam(ServerLevel level, LivingEntity target) {
        slamSpots.clear();
        int count = phase == 3 ? (int) n("dark_slam_count", 2) : 1;
        slamSpots.add(new Vec3(target.getX(), floorAt(level, target.getX(), target.getY() + 0.2, target.getZ()), target.getZ()));
        for (int i = 1; i < count; i++) {
            double a = boss.getRandom().nextDouble() * Math.PI * 2;
            double d = 3 + boss.getRandom().nextDouble() * 4;
            double x = target.getX() + Math.cos(a) * d;
            double z = target.getZ() + Math.sin(a) * d;
            slamSpots.add(new Vec3(x, floorAt(level, x, target.getY() + 0.5, z), z));
        }
        begin(Act.SLAM_WARN);
        stat("slam");
    }

    private void tickSlam(ServerLevel level) {
        int warn = warn(n("slam_windup", 34), n("slam_damage", 8));
        double r = n("slam_radius", 3.0);
        hold();
        if (t % 2 == 1) {
            for (Vec3 s : slamSpots) {
                Telegraph.circle(level, s, r, (double) t / warn, Telegraph.WARN);
            }
        }
        if (t < warn) {
            return;
        }
        for (Vec3 s : slamSpots) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DEEPSLATE_BRICKS.defaultBlockState()), s.x, s.y + 0.1, s.z, 40, r * 0.5, 0.1, r * 0.5, 0.2);
            level.playSound(null, s.x, s.y, s.z, SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 1.0f, 0.5f);
            for (LivingEntity p : victims(level)) {
                double lift = p.getY() - s.y;
                if (!hitThisAct.contains(p.getUUID()) && lift > -1.5 && lift < 2.0 && flatDist(p, s) <= r + margin()) {
                    hitThisAct.add(p.getUUID());
                    hurt(level, p, n("slam_damage", 8), "slam_hit");
                    p.push(0, 0.5, 0);
                    p.hurtMarked = true;
                }
            }
        }
        begin(Act.RECOVER);
    }

    // ---------------------------------------------------------------- chain sweep (jump it, or stand in the gap)

    private void startSweep(ServerLevel level, LivingEntity target) {
        sweepAt = boss.position();
        sweepGround = floorAt(level, boss.getX(), boss.getY() + 0.2, boss.getZ());
        sweepR = n("sweep_radius", 8.0);
        double gapMid = n("sweep_gap_min", 3.5) + boss.getRandom().nextDouble() * (n("sweep_gap_max", 5.5) - n("sweep_gap_min", 3.5));
        double gapHalf = n("sweep_gap_width", 1.6) / 2;
        gapIn = gapMid - gapHalf;
        gapOut = gapMid + gapHalf;
        // Starts on the far side of the target so the chain reaches it half way round.
        sweepAngle = Math.atan2(target.getZ() - sweepAt.z, target.getX() - sweepAt.x) + Math.PI;
        sweepCentre = new Vec3(sweepAt.x, sweepGround, sweepAt.z);
        sweepRadius = sweepR;
        sweepGapIn = gapIn;
        sweepGapOut = gapOut;
        sweepSerial++;
        begin(Act.SWEEP_WARN);
        stat("sweep");
    }

    private void tickSweepWarn(ServerLevel level) {
        int warn = warn(n("sweep_windup", 40), n("sweep_damage", 7));
        hold();
        Vec3 c = new Vec3(sweepAt.x, sweepGround, sweepAt.z);
        if (t % 3 == 1) {
            Telegraph.circle(level, c, sweepR, (double) t / warn, Telegraph.WARN);
            Telegraph.circle(level, c, gapIn, 0, Telegraph.SAFE);
            Telegraph.circle(level, c, gapOut, 0, Telegraph.SAFE);
            Vec3 tip = c.add(Math.cos(sweepAngle) * sweepR, 0.1, Math.sin(sweepAngle) * sweepR);
            Telegraph.line(level, c.add(0, 0.1, 0), tip, Telegraph.WARN);
        }
        if (t == 1) {
            level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.CHAIN_STEP, SoundSource.HOSTILE, 2.0f, 0.5f);
        }
        if (t >= warn) {
            begin(Act.SWEEP);
        }
    }

    private static double wrap(double a) {
        while (a < 0) {
            a += Math.PI * 2;
        }
        while (a >= Math.PI * 2) {
            a -= Math.PI * 2;
        }
        return a;
    }

    private void tickSweep(ServerLevel level) {
        int ticks = Math.max(4, (int) n("sweep_ticks", 30));
        double step = Math.PI * 2 / ticks;
        double from = sweepAngle;
        sweepAngle += step;
        hold();
        Vec3 c = new Vec3(sweepAt.x, sweepGround, sweepAt.z);
        if (t % 3 == 1) {
            // The sweep area stays marked, with its safe gap, while the chain goes round.
            Telegraph.circle(level, c, sweepR, 1.0, Telegraph.WARN);
            Telegraph.circle(level, c, gapIn, 0, Telegraph.SAFE);
            Telegraph.circle(level, c, gapOut, 0, Telegraph.SAFE);
        }
        for (double r = 0.8; r <= sweepR; r += 0.5) {
            if (r > gapIn && r < gapOut) {
                continue;
            }
            level.sendParticles(ParticleTypes.CRIT, c.x + Math.cos(sweepAngle) * r, sweepGround + 0.25, c.z + Math.sin(sweepAngle) * r, 1, 0, 0, 0, 0);
        }
        if (t % 6 == 1) {
            level.playSound(null, c.x, c.y, c.z, SoundEvents.CHAIN_HIT, SoundSource.HOSTILE, 1.2f, 0.5f);
        }
        double inner = boss.getBbWidth() / 2.0;
        for (LivingEntity p : victims(level)) {
            if (hitThisAct.contains(p.getUUID())) {
                continue;
            }
            double d = flatDist(p, c);
            if (d > sweepR + margin() || d < inner) {
                continue;
            }
            double ang = wrap(Math.atan2(p.getZ() - c.z, p.getX() - c.x) - from);
            // The chain is a line; a body is reached when the chain passes within half a width of its centre.
            double slack = Math.atan2(margin() + 0.3, Math.max(0.5, d));
            if (ang > step + slack && ang < Math.PI * 2 - slack) {
                continue;
            }
            hitThisAct.add(p.getUUID());
            double lift = p.getY() - sweepGround;
            if (d - margin() >= gapIn && d + margin() <= gapOut) {
                stat("sweep_gap_safe");
            } else if (lift >= n("sweep_clear_height", 0.6) && lift < 4) {
                stat("sweep_jumped");
            } else if (lift > -1.5 && lift < 4) {
                hurt(level, p, n("sweep_damage", 7), "sweep_hit");
                Vec3 push = flat(p.position().subtract(c));
                p.push(push.x * 0.6, 0.3, push.z * 0.6);
                p.hurtMarked = true;
            }
        }
        if (t >= ticks) {
            begin(Act.RECOVER);
        }
    }

    // ---------------------------------------------------------------- dropping floor squares

    private boolean overlaps(BlockPos a, BlockPos b, int h) {
        return Math.abs(a.getX() - b.getX()) <= 2 * h + 1 && Math.abs(a.getZ() - b.getZ()) <= 2 * h + 1;
    }

    private boolean inSquare(BlockPos c, int h, double x, double z) {
        return x >= c.getX() - h && x < c.getX() + h + 1 && z >= c.getZ() - h && z < c.getZ() + h + 1;
    }

    private void startDrop(ServerLevel level, LivingEntity target) {
        squares.clear();
        half = Math.max(0, (int) n("drop_half_size", 1));
        int count = (int) n(phase == 3 ? "dark_drop_count" : "drop_count", phase == 3 ? 2 : 4);
        double arena = n("arena_radius", 14);
        BlockPos under = BlockPos.containing(target.getX(), floorY, target.getZ());
        List<BlockPos> blocked = new ArrayList<>();
        blocked.add(BlockPos.containing(boss.getX(), floorY, boss.getZ()));
        for (Anchor a : anchors) {
            blocked.add(BlockPos.containing(a.base.x, floorY, a.base.z));
        }
        for (Vec3 p : pillars) {
            blocked.add(BlockPos.containing(p.x, floorY, p.z));
        }
        if (target.position().distanceTo(centre) <= arena + 2 && blocked.stream().noneMatch(b -> overlaps(b, under, half))) {
            squares.add(under);
        }
        for (int tries = 0; tries < 40 && squares.size() < count; tries++) {
            double a = boss.getRandom().nextDouble() * Math.PI * 2;
            double d = 3 + boss.getRandom().nextDouble() * (arena - 3);
            BlockPos c = BlockPos.containing(centre.x + Math.cos(a) * d, floorY, centre.z + Math.sin(a) * d);
            if (blocked.stream().anyMatch(b -> overlaps(b, c, half)) || squares.stream().anyMatch(s -> overlaps(s, c, half))) {
                continue;
            }
            squares.add(c);
        }
        if (squares.isEmpty()) {
            begin(Act.RECOVER);
            return;
        }
        squaresNow = List.copyOf(squares);
        squareHalf = half;
        dropSerial++;
        begin(Act.DROP_WARN);
        stat("drop");
    }

    private void tickDropWarn(ServerLevel level) {
        int warn = warn(n("drop_windup", 50), n("drop_damage", 4));
        hold();
        if (t % 3 == 1) {
            for (BlockPos c : squares) {
                square(level, c, half, floorY + 0.08, (double) t / warn, Telegraph.WARN);
            }
        }
        if (t % 10 == 0) {
            for (BlockPos c : squares) {
                level.sendParticles(ParticleTypes.ASH,
                        c.getX() + 0.5, floorY + 0.2, c.getZ() + 0.5, 6, half + 0.3, 0.05, half + 0.3, 0);
            }
        }
        if (t < warn) {
            return;
        }
        int depth = Math.max(1, (int) n("drop_depth", 3));
        int restore = (int) n("drop_restore", 100);
        for (BlockPos c : squares) {
            for (LivingEntity p : victims(level)) {
                double lift = p.getY() - floorY;
                if (lift > -0.5 && lift < 1.5 && inSquare(c, half, p.getX(), p.getZ()) && !hitThisAct.contains(p.getUUID())) {
                    hitThisAct.add(p.getUUID());
                    hurt(level, p, n("drop_damage", 4), "drop_hit");
                }
            }
            Hole hole = new Hole();
            hole.timer = restore;
            for (int dx = -half; dx <= half; dx++) {
                for (int dz = -half; dz <= half; dz++) {
                    BlockPos top = BlockPos.containing(c.getX() + dx, floorY - 0.5, c.getZ() + dz);
                    for (int dy = 0; dy < depth; dy++) {
                        BlockPos p = top.below(dy);
                        BlockState s = level.getBlockState(p);
                        if (s.isAir() || s.hasBlockEntity() || s.getDestroySpeed(level, p) < 0 || ledger.containsKey(p)) {
                            continue;
                        }
                        ledger.put(p.immutable(), s);
                        hole.blocks.add(p.immutable());
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                        if (dy == 0) {
                            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, s), p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 4, 0.3, 0.3, 0.3, 0.05);
                        }
                    }
                }
            }
            if (!hole.blocks.isEmpty()) {
                holes.add(hole);
                stat("square_dropped");
            }
            level.playSound(null, c.getX() + 0.5, floorY, c.getZ() + 0.5, SoundEvents.DEEPSLATE_BRICKS_BREAK, SoundSource.HOSTILE, 1.5f, 0.6f);
        }
        saveLedger();
        begin(Act.RECOVER);
    }

    /** Puts dropped squares back when their time is up, never inside a body: a blocked block waits. */
    private void tickHoles(ServerLevel level) {
        if (holes.isEmpty()) {
            return;
        }
        boolean changed = false;
        Iterator<Hole> it = holes.iterator();
        while (it.hasNext()) {
            Hole h = it.next();
            if (--h.timer > 0) {
                if (h.timer < 30 && h.timer % 5 == 0 && !h.blocks.isEmpty()) {
                    BlockPos p = h.blocks.get(0);
                    level.sendParticles(ParticleTypes.REVERSE_PORTAL, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 8, 1.2, 0.2, 1.2, 0.01);
                }
                continue;
            }
            if (h.blocks.stream().anyMatch(p -> !level.isLoaded(p))) {
                h.timer = 20;
                continue;
            }
            // The floor rises back and carries up whatever fell in, so nobody is shut in under it.
            AABB space = null;
            for (BlockPos p : h.blocks) {
                space = space == null ? new AABB(p) : space.minmax(new AABB(p));
            }
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, space)) {
                if (e.getY() < floorY) {
                    e.teleportTo(e.getX(), floorY + 0.05, e.getZ());
                    e.resetFallDistance();
                    stat("lifted_out");
                }
            }
            for (BlockPos p : h.blocks) {
                BlockState was = ledger.remove(p);
                if (was != null && level.getBlockState(p).isAir()) {
                    level.setBlock(p, was, Block.UPDATE_ALL);
                }
            }
            it.remove();
            changed = true;
            stat("floor_restored");
        }
        if (changed) {
            saveLedger();
        }
    }

    /** Puts back every block the fight changed: dropped floor and anchor pillars. */
    private void restoreAll(ServerLevel level) {
        for (Map.Entry<BlockPos, BlockState> e : new ArrayList<>(ledger.entrySet())) {
            BlockPos p = e.getKey();
            if (!level.isLoaded(p)) {
                continue;
            }
            BlockState now = level.getBlockState(p);
            boolean ours = now.isAir() || now.is(TFBlocks.PINK_CASTLE_RUNE_BRICK.get()) || now.is(TFBlocks.BLUE_CASTLE_RUNE_BRICK.get())
                    || now.is(TFBlocks.YELLOW_CASTLE_RUNE_BRICK.get()) || now.is(TFBlocks.VIOLET_CASTLE_RUNE_BRICK.get());
            if (ours) {
                level.setBlock(p, e.getValue(), Block.UPDATE_ALL);
            }
            ledger.remove(p);
        }
        holes.clear();
        for (Anchor a : anchors) {
            a.pillar.clear();
        }
        saveLedger();
    }

    // ---------------------------------------------------------------- darkness and light pillars

    private void enterDark(ServerLevel level) {
        phase = 3;
        phaseNow = 3;
        stat("phase3");
        Telegraph.phase(level, boss);
        placePillars(level);
        attacksSincePulse = 1;
        lashes.clear();
        if (act == Act.NONE || act == Act.RECOVER) {
            begin(Act.ROAR);
        }
        save();
    }

    private void placePillars(ServerLevel level) {
        pillars.clear();
        int count = (int) n("pillar_count", 3);
        double d = n("pillar_distance", 7.0);
        double off = Math.PI / 4 + (boss.getUUID().getLeastSignificantBits() & 7) * Math.PI / 16;
        for (int i = 0; i < count; i++) {
            double a = off + i * Math.PI * 2 / count;
            double x = centre.x + Math.cos(a) * d;
            double z = centre.z + Math.sin(a) * d;
            pillars.add(new Vec3(x, floorAt(level, x, floorY + 1, z), z));
        }
        pillarsNow = List.copyOf(pillars);
        pillarRadius = n("pillar_radius", 2.0);
    }

    private boolean inLight(LivingEntity p) {
        double r = n("pillar_radius", 2.0);
        for (Vec3 c : pillars) {
            if (flatDist(p, c) <= r) {
                return true;
            }
        }
        return false;
    }

    private void tickDarkness(ServerLevel level) {
        double r = n("pillar_radius", 2.0);
        if (boss.tickCount % 6 == 0) {
            for (Vec3 c : pillars) {
                for (int i = 0; i < 4; i++) {
                    level.sendParticles(ParticleTypes.END_ROD, c.x, c.y + 0.3 + i * 1.2, c.z, 1, 0.08, 0.3, 0.08, 0);
                }
                Telegraph.circle(level, c, r, 0, Telegraph.SAFE);
            }
        }
        if (++sinceDark >= 20) {
            sinceDark = 0;
            int ticks = (int) n("darkness_ticks", 60);
            for (Player p : level.players()) {
                if (p.isSpectator() || p.isCreative() || p.distanceToSqr(centre) > Math.pow(n("arena_radius", 14) + 10, 2)) {
                    continue;
                }
                if (inLight(p)) {
                    p.removeEffect(MobEffects.DARKNESS);
                } else {
                    p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, ticks, 0, false, false), boss);
                    stat("darkness_applied");
                }
            }
        }
    }

    private void startPulse(ServerLevel level) {
        attacksSincePulse = 0;
        pulseAt = new Vec3(boss.getX(), floorAt(level, boss.getX(), boss.getY() + 0.2, boss.getZ()), boss.getZ());
        ring = n("ring_min", 4.0) + boss.getRandom().nextDouble() * (n("ring_max", 9.0) - n("ring_min", 4.0));
        pulseCentre = pulseAt;
        ringRadius = ring;
        ringHalf = n("ring_width", 2.0) / 2;
        pulseSerial++;
        begin(Act.PULSE_WARN);
        stat("pulse");
    }

    private void tickPulseWarn(ServerLevel level) {
        int warn = warn(n("pulse_windup", 55), n("pulse_damage", 9));
        double rh = n("ring_width", 2.0) / 2;
        hold();
        if (t % 3 == 1) {
            // Everything within reach is hit except the green ring and the light pillars.
            Telegraph.circle(level, pulseAt, n("pulse_radius", 20), (double) t / warn, Telegraph.WARN);
            Telegraph.circle(level, pulseAt, ring - rh, 0, Telegraph.SAFE);
            Telegraph.circle(level, pulseAt, ring + rh, 0, Telegraph.SAFE);
            for (Vec3 c : pillars) {
                Telegraph.circle(level, c, n("pillar_radius", 2.0), 0, Telegraph.SAFE);
            }
            double grow = 1.5 * t / (double) warn;
            level.sendParticles(new DustParticleOptions(DARK, 2.0f), boss.getX(), boss.getY() + boss.getBbHeight() * 0.5, boss.getZ(), 10, grow, grow, grow, 0);
        }
        if (t == 1) {
            level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.HOSTILE, 1.5f, 0.6f);
        }
        if (t < warn) {
            return;
        }
        double reach = n("pulse_radius", 20);
        for (int i = 0; i < 60; i++) {
            double a = Math.PI * 2 * i / 60;
            for (double r = 2; r <= reach; r += 3) {
                if (Math.abs(r - ring) <= rh) {
                    continue;
                }
                dust(level, pulseAt.x + Math.cos(a) * r, pulseAt.y + 0.6, pulseAt.z + Math.sin(a) * r, DARK, 1.6f);
            }
        }
        level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 1.2f, 0.5f);
        for (LivingEntity p : victims(level)) {
            double d = flatDist(p, pulseAt);
            double lift = p.getY() - pulseAt.y;
            if (d > reach || lift < -3 || lift > 6) {
                continue;
            }
            if (inLight(p)) {
                stat("pulse_safe_light");
            } else if (Math.abs(d - ring) <= rh) {
                stat("pulse_safe_ring");
            } else {
                hurt(level, p, n("pulse_damage", 9), "pulse_hit");
            }
        }
        begin(Act.RECOVER);
    }

    // ---------------------------------------------------------------- end of fight

    /** Ends every act, removes anchors and lashes, and puts back every changed block. Safe to call more than once. */
    public void cleanup() {
        lashes.clear();
        pendingLashes.clear();
        act = Act.NONE;
        actNow = "NONE";
        boss.removeTag(LichRework.TAG_UNTOUCHABLE);
        if (boss.level() instanceof ServerLevel level) {
            for (Anchor a : anchors) {
                if (a.crystal != null && !a.crystal.isRemoved()) {
                    a.crystal.discard();
                }
                a.crystal = null;
            }
            restoreAll(level);
        }
        anchorsNow = List.of();
        pillarsNow = List.of();
    }

    /** Leaving the level without dying (unload): anchors go, blocks go back, and the saved state picks the fight up later. */
    public void unload() {
        if (boss.level() instanceof ServerLevel) {
            save();
        }
        lashes.clear();
        pendingLashes.clear();
        if (boss.level() instanceof ServerLevel level) {
            for (Anchor a : anchors) {
                if (a.crystal != null && !a.crystal.isRemoved()) {
                    a.crystal.discard();
                }
            }
            restoreAll(level);
        }
        loaded = false;
    }
}
