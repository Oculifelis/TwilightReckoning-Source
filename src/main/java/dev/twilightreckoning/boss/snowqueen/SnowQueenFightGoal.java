package dev.twilightreckoning.boss.snowqueen;

import dev.twilightreckoning.boss.BossTuning;
import dev.twilightreckoning.boss.Telegraph;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import twilightforest.entity.boss.SnowQueen;
import twilightforest.init.TFEntities;

/**
 * The reworked Snow Queen. Every damaging move is marked on the floor first, and the mark is the hit area: a player
 * whose body touches the mark (centre within the marked width plus "hit_margin", half a player's width) is hit.
 * TF's summon phase (ice crystals) still opens each cycle; this goal fights the drop and beam phases.
 * Form 1: ice beams that sweep along a marked floor line (step off the line). Form 2 (two thirds health): she raises
 * ice mirrors and splits into decoys that copy her beams; only the real Queen leaves frost on the floor, decoys
 * cannot be hurt, and breaking a mirror shatters its decoy. Form 3 (one third): a blizzard fills the hall except a few
 * calm lanes marked by drifting snow, and her beams come in pairs. Expert (tuning "expert_mode"): at low health mirrors
 * close round the player in a ring and her reflections strike in turn, each glinting first along a marked line; the
 * real Queen is the one with the cracked crown, and hitting her (or breaking her mirror) shatters the prison and
 * leaves her stunned on the floor.
 */
public final class SnowQueenFightGoal extends Goal {
    /** Counters for the headless check. */
    public static final Map<String, Integer> STATS = new ConcurrentHashMap<>();
    /** Health players lost from this goal's own hits, summed (headless check compares it to the real loss). */
    public static volatile double markedLoss;
    /** True only while the goal itself deals damage; any other damage from the Queen is blocked. */
    static volatile boolean dealing;
    /** Newest marked line: floor start, unit direction, length, half width (headless check). */
    public static volatile Vec3 lineStart;
    public static volatile Vec3 lineDir;
    public static volatile double lineLength;
    public static volatile double lineHalf;
    public static volatile String lineKey = "";
    public static volatile int lineSerial;
    /** Calm lanes of the newest blizzard: points on each centre line, and the shared direction (headless check). */
    public static volatile List<Vec3> laneBases = List.of();
    public static volatile Vec3 laneDir;
    public static volatile int blizzardSerial;
    /** Decoys standing now, and the prison mirrors standing now (headless check). */
    public static volatile List<SnowQueen> decoysNow = List.of();
    public static volatile List<BlockPos> mirrorsNow = List.of();
    public static volatile Vec3 prisonCentre;
    /** The act running now (headless check). */
    public static volatile String actNow = "NONE";

    private static final String MIRROR_SAVE = "tr_snow_queen_mirrors";
    private static final int FROST = 0xE8F6FF;
    /** Glint on the real Queen's cracked crown: gold, so red stays the colour of a coming hit. */
    private static final int CROWN = 0xFFD54A;

    private enum Act { NONE, BEAM, MIRRORS, BLIZZARD_WARN, BLIZZARD, PRISON_CLOSE, PRISON, EXPOSED, RECOVER }

    /** A marked floor line that an ice beam sweeps along once its warning runs out. */
    private static final class Beam {
        final Entity owner;
        final Vec3 start;
        final Vec3 dir;
        final double length;
        final double half;
        final int warn;
        final int sweep;
        final double damage;
        final String key;
        final Set<UUID> hit = new HashSet<>();
        int t;

        Beam(Entity owner, Vec3 start, Vec3 dir, double length, double half, int warn, int sweep, double damage, String key) {
            this.owner = owner;
            this.start = start;
            this.dir = dir;
            this.length = length;
            this.half = half;
            this.warn = warn;
            this.sweep = sweep;
            this.damage = damage;
            this.key = key;
        }
    }

    /** A stack of glass blocks this goal placed. Broken once any of them is gone. */
    private static final class Mirror {
        final BlockPos base;
        final List<BlockPos> placed = new ArrayList<>();

        Mirror(BlockPos base) {
            this.base = base;
        }
    }

    /** A decoy (form 2) or reflection (prison) and the mirror that holds it up. */
    private static final class Image {
        final SnowQueen body;
        Mirror mirror;
        Vec3 spot;
        boolean struck;

        Image(SnowQueen body, Mirror mirror, Vec3 spot) {
            this.body = body;
            this.mirror = mirror;
            this.spot = spot;
        }
    }

    private final SnowQueen boss;
    private Act act = Act.NONE;
    private Act lastAttack = Act.NONE;
    private int t;
    private int cd = 40;
    private int moveTimer;
    private boolean phase2;
    private boolean phase3;
    private boolean prisonMode;
    private boolean forceMirrors;
    private boolean forceBlizzard;
    private int beamsLeft;
    private Vec3 hover;
    private final List<Beam> beams = new ArrayList<>();
    private final List<Image> decoys = new ArrayList<>();
    private int decoyTimer;
    private int swapTimer;
    private Vec3 realSpot;
    // blizzard
    private Vec3 stormCentre = Vec3.ZERO;
    private Vec3 stormDir = Vec3.ZERO;
    private final List<Double> laneOffsets = new ArrayList<>();
    private int pulse;
    private final Set<UUID> hitThisPulse = new HashSet<>();
    // prison
    private final List<Image> reflections = new ArrayList<>();
    private final List<Mirror> prisonMirrors = new ArrayList<>();
    private Mirror realMirror;
    private final Set<Integer> slotOpen = new HashSet<>();
    private final List<Double> prisonAngles = new ArrayList<>();
    private int realSlot;
    private Vec3 centre = Vec3.ZERO;
    private double floorY;
    private final List<Integer> strikeOrder = new ArrayList<>();
    private int strikeIndex;

    public SnowQueenFightGoal(SnowQueen boss) {
        this.boss = boss;
        prisonMode = boss.entityTags().contains(SnowQueenRework.TAG_PRISON);
        // Active goals are not restored across saves. Clear the protection and any mirrors left by a saved fight.
        boss.removeTag(SnowQueenRework.TAG_UNTOUCHABLE);
        if (boss.level() instanceof ServerLevel level) {
            boss.getPersistentData().getLongArray(MIRROR_SAVE).ifPresent(arr -> {
                for (long l : arr) {
                    BlockPos p = BlockPos.of(l);
                    if (level.isLoaded(p) && level.getBlockState(p).is(mirrorBlock())) {
                        level.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
                    }
                }
            });
            boss.getPersistentData().remove(MIRROR_SAVE);
        }
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
    }

    private static double n(String key, double fallback) {
        return BossTuning.num(SnowQueenRework.NAME, key, fallback);
    }

    private static void stat(String key) {
        STATS.merge(key, 1, Integer::sum);
    }

    private static Block mirrorBlock() {
        return Blocks.LIGHT_BLUE_STAINED_GLASS;
    }

    private boolean busy() {
        return act != Act.NONE || !beams.isEmpty() || !decoys.isEmpty() || !reflections.isEmpty();
    }

    @Override
    public boolean canUse() {
        if (busy()) {
            return true;
        }
        if (boss.getTarget() == null || !boss.getTarget().isAlive()) {
            return false;
        }
        // TF's summon goal runs while ice crystals are still to come; this goal fights the rest of the cycle.
        return boss.getCurrentPhase() != SnowQueen.Phase.SUMMON || boss.getSummonsRemaining() <= 0;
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
    public void start() {
        hover = null;
    }

    @Override
    public void stop() {
        cleanup();
    }

    /** Ends every act and removes decoys, reflections, mirrors and marks. Safe to call more than once. */
    public void cleanup() {
        boss.removeTag(SnowQueenRework.TAG_UNTOUCHABLE);
        boss.setBreathing(false);
        act = Act.NONE;
        actNow = "NONE";
        beams.clear();
        if (boss.level() instanceof ServerLevel level) {
            for (Image i : decoys) {
                shatter(level, i, false);
            }
            for (Image i : reflections) {
                if (i != null) {
                    shatter(level, i, false);
                }
            }
            for (Mirror m : prisonMirrors) {
                clearMirror(level, m);
            }
        }
        decoys.clear();
        reflections.clear();
        prisonMirrors.clear();
        realMirror = null;
        decoysNow = List.of();
        mirrorsNow = List.of();
        saveMirrors();
    }

    private boolean expert(ServerLevel level) {
        String mode = BossTuning.text(SnowQueenRework.NAME, "expert_mode", "hard");
        return mode.equals("always") || (mode.equals("hard") && level.getDifficulty() == Difficulty.HARD);
    }

    private float healthFrac() {
        return boss.getHealth() / boss.getMaxHealth();
    }

    /** Wind-up in ticks, never below the shared minimum (longer still for big hits). */
    private static int windup(double ticks, double damage) {
        return Telegraph.windup(SnowQueenRework.NAME, ticks, damage);
    }

    private static int beamWarn() {
        return windup(n("beam_windup", 38), n("beam_damage", 6));
    }

    private double margin() {
        return n("hit_margin", 0.3);
    }

    private void begin(Act a) {
        act = a;
        actNow = a.name();
        t = 0;
    }

    private void end() {
        act = Act.NONE;
        actNow = "NONE";
        cd = (int) (n("cooldown", 50) * (prisonMode ? n("expert_cooldown", 0.8) : 1.0));
        // TF's drop phase ends after a few "drops"; each finished attack counts as one.
        if (boss.getCurrentPhase() == SnowQueen.Phase.DROP) {
            boss.incrementSuccessfulDrops();
        }
    }

    private void face(Entity e, Vec3 at) {
        double dx = at.x - e.getX();
        double dz = at.z - e.getZ();
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        e.setYRot(yaw);
        if (e instanceof LivingEntity le) {
            le.setYBodyRot(yaw);
            le.setYHeadRot(yaw);
        }
    }

    private void hold() {
        boss.getNavigation().stop();
        boss.setDeltaMovement(Vec3.ZERO);
    }

    private void flyTo(Vec3 spot, double speed) {
        Vec3 to = spot.subtract(boss.position());
        double d = to.length();
        boss.setDeltaMovement(d < 0.15 ? Vec3.ZERO : to.scale(Math.min(speed, d * 0.3) / d));
    }

    private static Vec3 flat(Vec3 v) {
        Vec3 f = new Vec3(v.x, 0, v.z);
        return f.lengthSqr() < 1.0e-6 ? new Vec3(1, 0, 0) : f.normalize();
    }

    /** Top of the first solid block at or below y (searching 16 down); the given y when none is found. */
    private static double floorAt(ServerLevel level, double x, double y, double z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(Math.floor(x), Math.floor(y), Math.floor(z));
        for (int i = 0; i < 16; i++) {
            BlockState s = level.getBlockState(p);
            if (!s.getCollisionShape(level, p).isEmpty()) {
                return p.getY() + s.getCollisionShape(level, p).max(net.minecraft.core.Direction.Axis.Y);
            }
            p.move(0, -1, 0);
        }
        return y;
    }

    private double floorUnder(ServerLevel level, LivingEntity e) {
        return floorAt(level, e.getX(), e.getY() + 0.2, e.getZ());
    }

    /** What can be hit: every player in the level plus the current target, which may be a pet or other mob. */
    private List<LivingEntity> victims(ServerLevel level) {
        List<LivingEntity> out = new ArrayList<>();
        for (Player p : level.players()) {
            if (!p.isSpectator() && !p.isCreative() && p.isAlive()) {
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

    private static void dust(ServerLevel level, double x, double y, double z, int color, float size) {
        level.sendParticles(new DustParticleOptions(color, size), x, y, z, 1, 0, 0, 0, 0);
    }

    /** Outline of a strip of floor with a centre stripe. The outline is the hit area. */
    private static void strip(ServerLevel level, Vec3 a, Vec3 dir, double length, double half, int color) {
        Telegraph.lane(level, a, a.add(dir.scale(length)), half, color);
    }

    // ---------------------------------------------------------------- tick

    @Override
    public void tick() {
        if (!(boss.level() instanceof ServerLevel level)) {
            return;
        }
        LivingEntity target = boss.getTarget();
        if (!phase2 && healthFrac() <= n("phase2_health", 0.66)) {
            phase2 = true;
            forceMirrors = true;
            stat("phase2");
            Telegraph.phase(level, boss);
        }
        if (!phase3 && healthFrac() <= n("phase3_health", 0.33)) {
            phase3 = true;
            forceBlizzard = true;
            stat("phase3");
            Telegraph.phase(level, boss);
        }
        tickBeams(level);
        tickDecoys(level, target);
        if (act == Act.NONE) {
            if (target != null && target.isAlive()) {
                tickApproach(level, target);
            } else {
                hold();
            }
            return;
        }
        t++;
        switch (act) {
            case BEAM -> tickBeamCast(level, target);
            case MIRRORS -> tickMirrors(level, target);
            case BLIZZARD_WARN -> tickBlizzardWarn(level);
            case BLIZZARD -> tickBlizzard(level);
            case PRISON_CLOSE -> tickPrisonClose(level);
            case PRISON -> tickPrison(level, target);
            case EXPOSED -> tickExposed(level);
            case RECOVER -> {
                hold();
                if (t >= 10) {
                    end();
                }
            }
            default -> end();
        }
    }

    // ---------------------------------------------------------------- hovering and choosing

    private Vec3 hoverSpot(ServerLevel level, LivingEntity target, double angle, double radius) {
        double floor = floorUnder(level, target);
        double h = n("hover_height", 5.5);
        Vec3 spot = null;
        for (double hh = h; hh >= 3.5; hh -= 0.5) {
            Vec3 s = new Vec3(target.getX() + Math.cos(angle) * radius, floor + hh, target.getZ() + Math.sin(angle) * radius);
            AABB box = boss.getDimensions(boss.getPose()).makeBoundingBox(s);
            if (level.noCollision(boss, box)) {
                spot = s;
                break;
            }
        }
        return spot != null ? spot : new Vec3(boss.getX(), Math.max(boss.getY(), floor + 3.5), boss.getZ());
    }

    private void tickApproach(ServerLevel level, LivingEntity target) {
        face(boss, target.position());
        boss.getLookControl().setLookAt(target, 30, 30);
        if (!prisonMode && expert(level) && healthFrac() <= n("expert_health", 0.25) && decoys.isEmpty()) {
            prisonMode = true;
            boss.addTag(SnowQueenRework.TAG_PRISON);
            stat("expert_start");
            Telegraph.phase(level, boss);
            startPrison(level, target);
            return;
        }
        if (!decoys.isEmpty()) {
            // Form 2 positions are kept by the decoy ring; just glide to her slot.
            if (realSpot != null) {
                flyTo(realSpot, n("fly_speed", 0.35));
            }
        } else {
            if (hover == null || --moveTimer <= 0 || boss.position().distanceTo(hover) < 0.4 && moveTimer < 20) {
                double a = level.getRandom().nextDouble() * Math.PI * 2;
                hover = hoverSpot(level, target, a, n("hover_radius", 5.0));
                moveTimer = (int) n("reposition_ticks", 70);
            }
            flyTo(hover, n("fly_speed", 0.35));
        }
        if (cd > 0) {
            cd--;
            return;
        }
        choose(level, target);
    }

    private void choose(ServerLevel level, LivingEntity target) {
        Act pick;
        if (forceMirrors && decoys.isEmpty()) {
            forceMirrors = false;
            pick = Act.MIRRORS;
        } else if (forceBlizzard) {
            forceBlizzard = false;
            pick = Act.BLIZZARD_WARN;
        } else {
            List<Act> pool = new ArrayList<>();
            pool.add(Act.BEAM);
            if (boss.getCurrentPhase() == SnowQueen.Phase.BEAM) {
                // TF's beam phase: the beam is her main move until she has been hurt enough.
                pool.add(Act.BEAM);
            }
            if (phase2 && decoys.isEmpty()) {
                pool.add(Act.MIRRORS);
            }
            if (phase3) {
                pool.add(Act.BLIZZARD_WARN);
                pool.add(Act.BLIZZARD_WARN);
            }
            if (prisonMode && decoys.isEmpty()) {
                pool.add(Act.PRISON_CLOSE);
                pool.add(Act.PRISON_CLOSE);
            }
            if (pool.stream().anyMatch(a -> a != lastAttack) && lastAttack != Act.BEAM) {
                // No big move twice in a row; beams may repeat.
                pool.removeIf(a -> a == lastAttack);
            }
            pick = pool.get(level.getRandom().nextInt(pool.size()));
        }
        lastAttack = pick;
        stat("start_" + pick.name().toLowerCase());
        if (pick == Act.PRISON_CLOSE) {
            startPrison(level, target);
            return;
        }
        hold();
        begin(pick);
        if (pick == Act.BEAM) {
            beamsLeft = phase3 ? (int) n("form3_beams", 2) : 1;
        }
    }

    // ---------------------------------------------------------------- ice beams

    private Beam addBeam(ServerLevel level, Entity owner, LivingEntity target, double warn, double damage, String key) {
        double floor = floorUnder(level, target);
        Vec3 start = new Vec3(owner.getX(), floor, owner.getZ());
        Vec3 dir = flat(target.position().subtract(owner.position()));
        double length = Math.max(n("beam_length", 16), start.distanceTo(new Vec3(target.getX(), floor, target.getZ())) + 4);
        Beam b = new Beam(owner, start, dir, length, n("beam_half_width", 0.75), windup(warn, damage), (int) n("beam_sweep", 16), damage, key);
        beams.add(b);
        lineStart = start;
        lineDir = dir;
        lineLength = length;
        lineHalf = b.half;
        lineKey = key;
        lineSerial++;
        stat(key.replace("_hit", "_marked"));
        return b;
    }

    private void tickBeamCast(ServerLevel level, LivingEntity target) {
        hold();
        if (target == null) {
            begin(Act.RECOVER);
            return;
        }
        face(boss, target.position());
        if (t == 1) {
            level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 1.2f, 0.6f);
            addBeam(level, boss, target, beamWarn(), n("beam_damage", 6), "beam_hit");
            // Decoys copy her pose: each marks and fires its own beam a moment later.
            int k = 0;
            for (Image i : decoys) {
                k++;
                addBeam(level, i.body, target, beamWarn() + k * n("decoy_beam_stagger", 6), n("decoy_beam_damage", 5), "decoy_beam_hit");
            }
            beamsLeft--;
        }
        int warn = beamWarn();
        int sweep = (int) n("beam_sweep", 16);
        if (t >= warn + sweep + 4) {
            if (beamsLeft > 0) {
                t = 0;
                return;
            }
            begin(Act.RECOVER);
        }
    }

    private void tickBeams(ServerLevel level) {
        Iterator<Beam> it = beams.iterator();
        while (it.hasNext()) {
            Beam b = it.next();
            b.t++;
            if (b.owner.isRemoved()) {
                it.remove();
                continue;
            }
            if (b.t <= b.warn) {
                if (b.t % 2 == 0) {
                    strip(level, b.start, b.dir, b.length, b.half, Telegraph.WARN);
                }
                if (b.t % 5 == 0) {
                    // Frost gathering at the caster's hands.
                    level.sendParticles(ParticleTypes.SNOWFLAKE, b.owner.getX(), b.owner.getY() + 1.4, b.owner.getZ(), 3, 0.3, 0.3, 0.3, 0.01);
                }
                face(b.owner, b.start.add(b.dir.scale(b.length)));
                continue;
            }
            int s = b.t - b.warn;
            if (s == 1 && b.owner instanceof SnowQueen q) {
                q.setBreathing(true);
                level.playSound(null, q.getX(), q.getY(), q.getZ(), SoundEvents.POWDER_SNOW_BREAK, SoundSource.HOSTILE, 1.2f, 1.4f);
            }
            face(b.owner, b.start.add(b.dir.scale(b.length)));
            double prog = Math.min(1.0, (double) s / b.sweep);
            Vec3 tip = b.start.add(b.dir.scale(b.length * prog));
            if (s % 2 == 0 && prog < 1.0) {
                // the part the beam has not reached yet stays marked
                strip(level, tip, b.dir, b.length * (1.0 - prog), b.half, Telegraph.WARN);
            }
            Vec3 eye = b.owner.position().add(0, 1.6, 0);
            Vec3 d = tip.subtract(eye);
            for (int i = 1; i <= 6; i++) {
                Vec3 p = eye.add(d.scale(i / 6.0));
                level.sendParticles(ParticleTypes.SNOWFLAKE, p.x, p.y, p.z, 1, 0.05, 0.05, 0.05, 0.0);
            }
            level.sendParticles(ParticleTypes.ITEM_SNOWBALL, tip.x, tip.y + 0.2, tip.z, 4, 0.3, 0.1, 0.3, 0.05);
            for (LivingEntity p : victims(level)) {
                if (b.hit.contains(p.getUUID())) {
                    continue;
                }
                double lift = p.getY() - b.start.y;
                if (lift > -1.5 && lift < 3.0 && segDist(p, b.start, tip) <= b.half + margin()) {
                    b.hit.add(p.getUUID());
                    hurt(level, p, b.damage, b.key);
                    p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, (int) n("beam_slow_ticks", 40), 1), boss);
                }
            }
            if (s >= b.sweep) {
                if (b.owner instanceof SnowQueen q) {
                    q.setBreathing(false);
                }
                it.remove();
            }
        }
    }

    // ---------------------------------------------------------------- mirrors (shared by decoys and the prison)

    private Mirror placeMirror(ServerLevel level, BlockPos base) {
        Mirror m = new Mirror(base);
        int height = (int) n("mirror_height", 2);
        for (int dy = 0; dy < height; dy++) {
            BlockPos p = base.above(dy);
            if (level.isLoaded(p) && level.getBlockState(p).isAir()) {
                level.setBlockAndUpdate(p, mirrorBlock().defaultBlockState());
                m.placed.add(p.immutable());
            }
        }
        level.playSound(null, base.getX() + 0.5, base.getY() + 1, base.getZ() + 0.5, SoundEvents.GLASS_PLACE, SoundSource.HOSTILE, 1.0f, 0.8f);
        return m;
    }

    private static boolean broken(ServerLevel level, Mirror m) {
        for (BlockPos p : m.placed) {
            if (level.isLoaded(p) && !level.getBlockState(p).is(mirrorBlock())) {
                return true;
            }
        }
        return false;
    }

    private static void clearMirror(ServerLevel level, Mirror m) {
        if (m == null) {
            return;
        }
        for (BlockPos p : m.placed) {
            if (level.isLoaded(p) && level.getBlockState(p).is(mirrorBlock())) {
                level.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
            }
        }
        m.placed.clear();
    }

    /** Where every mirror block stands, kept on the Queen so a reload can clear them. */
    private void saveMirrors() {
        List<Long> all = new ArrayList<>();
        List<BlockPos> now = new ArrayList<>();
        for (Image i : decoys) {
            if (i.mirror != null) {
                i.mirror.placed.forEach(p -> {
                    all.add(p.asLong());
                    now.add(p);
                });
            }
        }
        for (Mirror m : prisonMirrors) {
            m.placed.forEach(p -> {
                all.add(p.asLong());
                now.add(p);
            });
        }
        if (all.isEmpty()) {
            boss.getPersistentData().remove(MIRROR_SAVE);
        } else {
            boss.getPersistentData().putLongArray(MIRROR_SAVE, all.stream().mapToLong(Long::longValue).toArray());
        }
        mirrorsNow = List.copyOf(now);
    }

    /** A free floor spot near (x, z): solid below, air for the mirror's height. Null when none is close. */
    private BlockPos mirrorBase(ServerLevel level, double x, double y, double z) {
        int height = (int) n("mirror_height", 2);
        for (int r = 0; r <= 1; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    double fy = floorAt(level, x + dx, y + 1.5, z + dz);
                    BlockPos base = BlockPos.containing(x + dx, fy + 0.01, z + dz);
                    boolean ok = !level.getBlockState(base.below()).getCollisionShape(level, base.below()).isEmpty();
                    for (int dy = 0; dy < height && ok; dy++) {
                        ok = level.getBlockState(base.above(dy)).isAir();
                    }
                    if (ok) {
                        return base;
                    }
                }
            }
        }
        return null;
    }

    private SnowQueen makeImage(ServerLevel level, Vec3 at) {
        SnowQueen d = TFEntities.SNOW_QUEEN.get().create(level, EntitySpawnReason.MOB_SUMMONED);
        if (d == null) {
            return null;
        }
        d.addTag(SnowQueenRework.TAG_DECOY);
        d.addTag(SnowQueenRework.TAG_UNTOUCHABLE);
        d.setNoAi(true);
        d.setSilent(true);
        d.setPersistenceRequired();
        d.snapTo(at.x, at.y, at.z, boss.getYRot(), 0);
        d.setHealth(boss.getHealth());
        d.setCurrentPhase(boss.getCurrentPhase());
        d.getBossBar().setVisible(false);
        SnowQueenRework.LIVE_DECOYS.add(d.getUUID());
        level.addFreshEntity(d);
        d.getBossBar().removeAllPlayers();
        level.sendParticles(ParticleTypes.POOF, at.x, at.y + 1, at.z, 10, 0.3, 0.6, 0.3, 0.02);
        return d;
    }

    private void shatter(ServerLevel level, Image i, boolean sound) {
        if (!i.body.isRemoved()) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState()),
                    i.body.getX(), i.body.getY() + 1, i.body.getZ(), 30, 0.4, 0.7, 0.4, 0.15);
            if (sound) {
                level.playSound(null, i.body.getX(), i.body.getY(), i.body.getZ(), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 1.0f, 1.2f);
            }
            i.body.setBreathing(false);
            i.body.discard();
        }
        SnowQueenRework.LIVE_DECOYS.remove(i.body.getUUID());
        if (i.mirror != null) {
            clearMirror(level, i.mirror);
        }
        beams.removeIf(b -> b.owner == i.body);
    }

    /** Moves an image toward its spot, copies the Queen's look and keeps its boss bar hidden. */
    private void steer(Image i, LivingEntity target, double speed) {
        Vec3 to = i.spot.subtract(i.body.position());
        double d = to.length();
        Vec3 step = d < 0.05 ? Vec3.ZERO : to.scale(Math.min(speed, d) / d);
        i.body.setDeltaMovement(Vec3.ZERO);
        i.body.snapTo(i.body.getX() + step.x, i.body.getY() + step.y, i.body.getZ() + step.z, i.body.getYRot(), 0);
        if (target != null && beams.stream().noneMatch(b -> b.owner == i.body)) {
            face(i.body, target.position());
        }
        if (i.body.getCurrentPhase() != boss.getCurrentPhase()) {
            i.body.setCurrentPhase(boss.getCurrentPhase());
        }
        i.body.setHealth(boss.getHealth());
        i.body.getBossBar().setVisible(false);
    }

    // ---------------------------------------------------------------- form 2: mirrors and decoys

    private List<Vec3> ringSpots(ServerLevel level, LivingEntity target, int count, double phase) {
        List<Vec3> out = new ArrayList<>();
        for (int k = 0; k < count; k++) {
            out.add(hoverSpot(level, target, phase + Math.PI * 2 * k / count, n("decoy_radius", 6.0)));
        }
        return out;
    }

    private final List<BlockPos> pendingMirrors = new ArrayList<>();

    private void tickMirrors(ServerLevel level, LivingEntity target) {
        hold();
        int warn = (int) n("mirror_windup", 30);
        if (target == null) {
            begin(Act.RECOVER);
            return;
        }
        if (t == 1) {
            pendingMirrors.clear();
            int count = (int) n("mirror_count", 3);
            double a0 = level.getRandom().nextDouble() * Math.PI * 2;
            double r = n("mirror_radius", 8.0);
            for (int k = 0; k < count; k++) {
                double a = a0 + Math.PI * 2 * k / count;
                BlockPos base = mirrorBase(level, target.getX() + Math.cos(a) * r, floorUnder(level, target), target.getZ() + Math.sin(a) * r);
                if (base != null) {
                    pendingMirrors.add(base);
                }
            }
            level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.HOSTILE, 1.2f, 1.2f);
        }
        if (t % 3 == 0) {
            for (BlockPos p : pendingMirrors) {
                Vec3 at = new Vec3(p.getX() + 0.5, p.getY(), p.getZ() + 0.5);
                Telegraph.circle(level, at, 0.7, (double) t / warn, Telegraph.RUNE);
                Telegraph.line(level, at.add(0, 0.2, 0), at.add(0, n("mirror_height", 2), 0), Telegraph.RUNE);
            }
        }
        if (t < warn) {
            return;
        }
        double a0 = level.getRandom().nextDouble() * Math.PI * 2;
        List<Vec3> spots = ringSpots(level, target, pendingMirrors.size() + 1, a0);
        for (int k = 0; k < pendingMirrors.size(); k++) {
            Mirror m = placeMirror(level, pendingMirrors.get(k));
            SnowQueen body = makeImage(level, boss.position());
            if (body == null) {
                clearMirror(level, m);
                continue;
            }
            decoys.add(new Image(body, m, spots.get(k)));
        }
        realSpot = spots.get(spots.size() - 1);
        level.sendParticles(ParticleTypes.POOF, boss.getX(), boss.getY() + 1, boss.getZ(), 16, 0.4, 0.8, 0.4, 0.03);
        decoyTimer = (int) n("decoy_ticks", 500);
        swapTimer = (int) n("decoy_swap_ticks", 80);
        pendingMirrors.clear();
        saveMirrors();
        decoysNow = decoys.stream().map(i -> i.body).toList();
        stat("decoys_made");
        STATS.merge("decoy_count", decoys.size(), Integer::sum);
        begin(Act.RECOVER);
    }

    private void tickDecoys(ServerLevel level, LivingEntity target) {
        if (!reflections.isEmpty()) {
            for (Image i : reflections) {
                if (i != null && !i.body.isRemoved()) {
                    steer(i, target, 0.4);
                }
            }
        }
        if (decoys.isEmpty()) {
            return;
        }
        boolean changed = false;
        Iterator<Image> it = decoys.iterator();
        while (it.hasNext()) {
            Image i = it.next();
            if (i.body.isRemoved() || i.mirror == null || broken(level, i.mirror)) {
                shatter(level, i, true);
                it.remove();
                changed = true;
                stat("decoy_shattered");
                continue;
            }
            steer(i, target, n("fly_speed", 0.35));
            if (boss.tickCount % 10 == 0 && !i.mirror.placed.isEmpty()) {
                // A faint thread of light ties each decoy to the mirror that holds it up.
                BlockPos top = i.mirror.placed.get(i.mirror.placed.size() - 1);
                Telegraph.line(level, new Vec3(top.getX() + 0.5, top.getY() + 0.8, top.getZ() + 0.5), i.body.position().add(0, 1.2, 0), Telegraph.RUNE);
            }
        }
        // Only the real Queen leaves frost on the floor beneath her.
        if (boss.tickCount % 3 == 0) {
            double fy = floorAt(level, boss.getX(), boss.getY(), boss.getZ());
            for (int k = 0; k < 6; k++) {
                double a = level.getRandom().nextDouble() * Math.PI * 2;
                double r = 0.3 + level.getRandom().nextDouble() * 0.7;
                dust(level, boss.getX() + Math.cos(a) * r, fy + 0.06, boss.getZ() + Math.sin(a) * r, FROST, 0.9f);
            }
            level.sendParticles(ParticleTypes.SNOWFLAKE, boss.getX(), fy + 0.3, boss.getZ(), 1, 0.4, 0.05, 0.4, 0.0);
        }
        decoyTimer--;
        if (target != null && act == Act.NONE && --swapTimer <= 0 && !decoys.isEmpty()) {
            // Everyone swaps places in a puff of snow; follow the frost.
            swapTimer = (int) n("decoy_swap_ticks", 80);
            List<Vec3> spots = ringSpots(level, target, decoys.size() + 1, level.getRandom().nextDouble() * Math.PI * 2);
            Collections.shuffle(spots, new java.util.Random(level.getRandom().nextLong()));
            for (int k = 0; k < decoys.size(); k++) {
                Image i = decoys.get(k);
                level.sendParticles(ParticleTypes.POOF, i.body.getX(), i.body.getY() + 1, i.body.getZ(), 8, 0.3, 0.6, 0.3, 0.02);
                i.spot = spots.get(k);
                i.body.snapTo(i.spot.x, i.spot.y, i.spot.z, i.body.getYRot(), 0);
            }
            level.sendParticles(ParticleTypes.POOF, boss.getX(), boss.getY() + 1, boss.getZ(), 8, 0.3, 0.6, 0.3, 0.02);
            realSpot = spots.get(spots.size() - 1);
            boss.snapTo(realSpot.x, realSpot.y, realSpot.z, boss.getYRot(), 0);
            level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.HOSTILE, 1.0f, 1.0f);
            stat("decoy_swap");
        }
        if (decoyTimer <= 0) {
            for (Image i : decoys) {
                shatter(level, i, true);
            }
            decoys.clear();
            changed = true;
            stat("decoys_expired");
        }
        if (changed) {
            saveMirrors();
            decoysNow = decoys.stream().map(i -> i.body).toList();
        }
    }

    // ---------------------------------------------------------------- form 3: blizzard with calm lanes

    private boolean inLane(LivingEntity p) {
        Vec3 side = new Vec3(-stormDir.z, 0, stormDir.x);
        double off = (p.getX() - stormCentre.x) * side.x + (p.getZ() - stormCentre.z) * side.z;
        double half = n("lane_width", 3.0) / 2.0;
        for (double o : laneOffsets) {
            // The whole body must be inside the calm air.
            if (Math.abs(off - o) <= half - margin()) {
                return true;
            }
        }
        return false;
    }

    private void tickBlizzardWarn(ServerLevel level) {
        hold();
        int warn = windup(n("blizzard_windup", 62), n("blizzard_damage", 4));
        double radius = n("blizzard_radius", 16);
        double half = n("lane_width", 3.0) / 2.0;
        if (t == 1) {
            LivingEntity target = boss.getTarget();
            Vec3 c = target != null ? target.position() : boss.position();
            if (boss.isRestrictionPointValid(level.dimension()) && boss.getRestrictionPoint() != null) {
                BlockPos home = boss.getRestrictionPoint().pos();
                c = new Vec3(home.getX() + 0.5, home.getY(), home.getZ() + 0.5);
            }
            double fy = target != null ? floorUnder(level, target) : floorAt(level, c.x, c.y, c.z);
            stormCentre = new Vec3(c.x, fy, c.z);
            double a = level.getRandom().nextDouble() * Math.PI * 2;
            stormDir = new Vec3(Math.cos(a), 0, Math.sin(a));
            laneOffsets.clear();
            int lanes = (int) n("lane_count", 2);
            double spread = n("lane_spread", 6.0);
            for (int k = 0; k < lanes; k++) {
                double o;
                int tries = 0;
                do {
                    o = (level.getRandom().nextDouble() * 2 - 1) * spread;
                    tries++;
                } while (tries < 20 && tooClose(o, half * 2 + 1));
                laneOffsets.add(o);
            }
            Vec3 side = new Vec3(-stormDir.z, 0, stormDir.x);
            List<Vec3> bases = new ArrayList<>();
            for (double o : laneOffsets) {
                bases.add(stormCentre.add(side.scale(o)));
            }
            laneBases = List.copyOf(bases);
            laneDir = stormDir;
            blizzardSerial++;
            level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.POWDER_SNOW_BREAK, SoundSource.HOSTILE, 2.0f, 0.5f);
            stat("blizzard_marked");
        }
        Vec3 side = new Vec3(-stormDir.z, 0, stormDir.x);
        if (t % 3 == 0) {
            Telegraph.circle(level, stormCentre, radius, (double) t / warn, Telegraph.WARN);
            markLanes(level, side, radius, half);
            // Storm area: scattered red frost wherever the blizzard will hit.
            for (int k = 0; k < 24; k++) {
                double a = level.getRandom().nextDouble() * Math.PI * 2;
                double r = Math.sqrt(level.getRandom().nextDouble()) * radius;
                double x = stormCentre.x + Math.cos(a) * r;
                double z = stormCentre.z + Math.sin(a) * r;
                double off = (x - stormCentre.x) * side.x + (z - stormCentre.z) * side.z;
                if (laneOffsets.stream().noneMatch(o -> Math.abs(off - o) <= half)) {
                    Vec3 f = new Vec3(x, stormCentre.y, z);
                    Telegraph.line(level, f, f.add(stormDir.scale(0.5)), Telegraph.WARN);
                }
            }
        }
        tickLaneSnow(level, side, radius);
        if (t >= warn) {
            pulse = 0;
            begin(Act.BLIZZARD);
        }
    }

    /** Both edges of every calm lane in green, plus a green centre stripe. */
    private void markLanes(ServerLevel level, Vec3 side, double radius, double half) {
        for (double o : laneOffsets) {
            double chord = Math.sqrt(Math.max(0, radius * radius - o * o));
            Vec3 a = stormCentre.add(side.scale(o)).add(stormDir.scale(-chord));
            Vec3 b = stormCentre.add(side.scale(o)).add(stormDir.scale(chord));
            Telegraph.lane(level, a, b, half, Telegraph.SAFE);
        }
    }

    private boolean tooClose(double o, double gap) {
        for (double x : laneOffsets) {
            if (Math.abs(x - o) < gap) {
                return true;
            }
        }
        return false;
    }

    /** Drifting snow along each calm lane: slow flakes moving down the lane. */
    private void tickLaneSnow(ServerLevel level, Vec3 side, double radius) {
        if (t % 2 != 0) {
            return;
        }
        for (double o : laneOffsets) {
            double chord = Math.sqrt(Math.max(0, radius * radius - o * o));
            for (int k = 0; k < 3; k++) {
                double along = (level.getRandom().nextDouble() * 2 - 1) * chord;
                Vec3 p = stormCentre.add(side.scale(o)).add(stormDir.scale(along));
                level.sendParticles(ParticleTypes.SNOWFLAKE, p.x, p.y + 0.4 + level.getRandom().nextDouble() * 1.4, p.z, 0,
                        stormDir.x * 0.6, -0.02, stormDir.z * 0.6, 0.08);
            }
        }
    }

    private void tickBlizzard(ServerLevel level) {
        hold();
        double radius = n("blizzard_radius", 16);
        int pulses = (int) n("blizzard_pulses", 3);
        int gap = Math.max(1, (int) n("blizzard_pulse_ticks", 14));
        Vec3 side = new Vec3(-stormDir.z, 0, stormDir.x);
        double half = n("lane_width", 3.0) / 2.0;
        tickLaneSnow(level, side, radius);
        if (t % 3 == 0) {
            Telegraph.circle(level, stormCentre, radius, 1.0, Telegraph.WARN);
            markLanes(level, side, radius, half);
        }
        if (t % 2 == 0) {
            for (int k = 0; k < 30; k++) {
                double a = level.getRandom().nextDouble() * Math.PI * 2;
                double r = Math.sqrt(level.getRandom().nextDouble()) * radius;
                double x = stormCentre.x + Math.cos(a) * r;
                double z = stormCentre.z + Math.sin(a) * r;
                double off = (x - stormCentre.x) * side.x + (z - stormCentre.z) * side.z;
                if (laneOffsets.stream().noneMatch(o -> Math.abs(off - o) <= half)) {
                    level.sendParticles(ParticleTypes.SNOWFLAKE, x, stormCentre.y + 0.5 + level.getRandom().nextDouble() * 2.5, z, 0,
                            side.x * 1.5, -0.1, side.z * 1.5, 0.25);
                }
            }
        }
        if (t % gap == 1 && pulse < pulses) {
            pulse++;
            hitThisPulse.clear();
            level.playSound(null, stormCentre.x, stormCentre.y + 2, stormCentre.z, SoundEvents.POWDER_SNOW_BREAK, SoundSource.HOSTILE, 1.5f, 0.6f);
            for (LivingEntity p : victims(level)) {
                double dx = p.getX() - stormCentre.x;
                double dz = p.getZ() - stormCentre.z;
                double lift = p.getY() - stormCentre.y;
                if (Math.sqrt(dx * dx + dz * dz) <= radius + margin() && lift > -2 && lift < 6 && !inLane(p) && hitThisPulse.add(p.getUUID())) {
                    hurt(level, p, n("blizzard_damage", 4), "blizzard_hit");
                    p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, (int) n("blizzard_slow_ticks", 30), 0), boss);
                }
            }
            stat("blizzard_pulse");
        }
        if (pulse >= pulses && t >= pulses * gap + 6) {
            begin(Act.RECOVER);
        }
    }

    // ---------------------------------------------------------------- Expert: mirror prison

    private void startPrison(ServerLevel level, LivingEntity target) {
        hold();
        for (Image i : decoys) {
            shatter(level, i, true);
        }
        decoys.clear();
        decoysNow = List.of();
        centre = new Vec3(target.getX(), floorUnder(level, target), target.getZ());
        floorY = centre.y;
        prisonCentre = centre;
        prisonAngles.clear();
        int count = (int) n("prison_mirrors", 6);
        double a0 = level.getRandom().nextDouble() * Math.PI * 2;
        for (int k = 0; k < count; k++) {
            prisonAngles.add(a0 + Math.PI * 2 * k / count);
        }
        realSlot = level.getRandom().nextInt(count);
        prisonMirrors.clear();
        slotOpen.clear();
        for (int k = 0; k < count; k++) {
            prisonMirrors.add(null);
        }
        boss.addTag(SnowQueenRework.TAG_UNTOUCHABLE);
        level.playSound(null, centre.x, centre.y, centre.z, SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.HOSTILE, 1.5f, 0.8f);
        begin(Act.PRISON_CLOSE);
        stat("prison");
    }

    private double prisonRadiusAt(int step, int steps) {
        double r0 = n("prison_start_radius", 9.0);
        double r1 = n("prison_radius", 5.0);
        return r0 + (r1 - r0) * Math.min(1.0, (double) step / steps);
    }

    private Vec3 slotSpot(int k, double r) {
        double a = prisonAngles.get(k);
        double rr = r + n("reflection_gap", 1.5);
        return new Vec3(centre.x + Math.cos(a) * rr, floorY + n("reflection_lift", 0.6), centre.z + Math.sin(a) * rr);
    }

    /** Moves the ring of mirrors to radius r (removing the old blocks first). */
    private void setRing(ServerLevel level, double r) {
        for (int k = 0; k < prisonMirrors.size(); k++) {
            if (slotOpen.contains(k)) {
                // Broken by the player: that slot stays open.
                continue;
            }
            Mirror old = prisonMirrors.get(k);
            clearMirror(level, old);
            double a = prisonAngles.get(k);
            BlockPos base = mirrorBase(level, centre.x + Math.cos(a) * r, floorY, centre.z + Math.sin(a) * r);
            prisonMirrors.set(k, base != null ? placeMirror(level, base) : new Mirror(null));
        }
        saveMirrors();
    }

    /**
     * A broken mirror shatters its reflection and leaves its slot open; the real Queen's mirror breaks the whole
     * prison. True when the prison broke.
     */
    private boolean checkMirrors(ServerLevel level) {
        for (int k = 0; k < prisonMirrors.size(); k++) {
            Mirror m = prisonMirrors.get(k);
            if (m == null || slotOpen.contains(k) || !broken(level, m)) {
                continue;
            }
            if (k == realSlot) {
                stat("prison_broken_mirror");
                breakPrison(level, true);
                return true;
            }
            slotOpen.add(k);
            clearMirror(level, m);
            Image i = k < reflections.size() ? reflections.get(k) : null;
            if (i != null) {
                shatter(level, i, true);
                reflections.set(k, null);
            }
            stat("reflection_shattered");
        }
        return false;
    }

    private void tickPrisonClose(ServerLevel level) {
        hold();
        if (t > 1 && checkMirrors(level)) {
            return;
        }
        int steps = (int) n("prison_close_steps", 3);
        int every = Math.max(1, (int) n("prison_close_ticks", 40) / steps);
        if (t == 1) {
            setRing(level, prisonRadiusAt(0, steps));
            // She steps into the glass: her reflections appear in every other mirror.
            reflections.clear();
            for (int k = 0; k < prisonAngles.size(); k++) {
                if (k == realSlot) {
                    reflections.add(null);
                    continue;
                }
                Vec3 at = slotSpot(k, prisonRadiusAt(0, steps));
                SnowQueen body = makeImage(level, boss.position());
                if (body != null) {
                    Image i = new Image(body, prisonMirrors.get(k), at);
                    reflections.add(i);
                } else {
                    reflections.add(null);
                }
            }
            realMirror = prisonMirrors.get(realSlot);
            level.sendParticles(ParticleTypes.POOF, boss.getX(), boss.getY() + 1, boss.getZ(), 20, 0.5, 0.8, 0.5, 0.03);
        }
        int step = t / every;
        if (t % every == 0 && step <= steps) {
            double r = prisonRadiusAt(step, steps);
            setRing(level, r);
            for (int k = 0; k < reflections.size(); k++) {
                Image i = reflections.get(k);
                if (i != null) {
                    i.spot = slotSpot(k, r);
                    i.mirror = prisonMirrors.get(k);
                }
            }
            realMirror = prisonMirrors.get(realSlot);
            level.playSound(null, centre.x, centre.y, centre.z, SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.HOSTILE, 1.2f, 0.9f);
        }
        Vec3 mine = slotSpot(realSlot, prisonRadiusAt(Math.min(step, steps), steps));
        flyTo(mine, 0.6);
        face(boss, centre);
        if (t % 3 == 0) {
            Telegraph.circle(level, centre, prisonRadiusAt(Math.min(step, steps), steps), (double) t / (every * steps), Telegraph.RUNE);
        }
        crackedCrown(level);
        mirrorsNow = prisonMirrors.stream().filter(m -> m != null).flatMap(m -> m.placed.stream()).toList();
        decoysNow = reflections.stream().filter(i -> i != null).map(i -> i.body).toList();
        if (t >= every * steps) {
            boss.removeTag(SnowQueenRework.TAG_UNTOUCHABLE);
            strikeOrder.clear();
            for (int k = 0; k < prisonAngles.size(); k++) {
                strikeOrder.add(k);
            }
            Collections.shuffle(strikeOrder, new java.util.Random(level.getRandom().nextLong()));
            strikeIndex = 0;
            begin(Act.PRISON);
        }
    }

    /** Only the real Queen's crown is cracked: ice chips and a pale glint at her brow. */
    private void crackedCrown(ServerLevel level) {
        if (boss.tickCount % 3 != 0) {
            return;
        }
        double y = boss.getY() + boss.getBbHeight() + 0.1;
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState()), boss.getX(), y, boss.getZ(), 2, 0.12, 0.05, 0.12, 0.0);
        dust(level, boss.getX() + 0.15, y, boss.getZ(), CROWN, 0.6f);
        dust(level, boss.getX() - 0.1, y + 0.1, boss.getZ() + 0.1, CROWN, 0.6f);
    }

    private Entity slotBody(int k) {
        if (k == realSlot) {
            return boss;
        }
        Image i = reflections.get(k);
        return i == null || i.body.isRemoved() ? null : i.body;
    }

    private void tickPrison(ServerLevel level, LivingEntity target) {
        double r = n("prison_radius", 5.0);
        flyTo(slotSpot(realSlot, r), 0.4);
        if (target != null) {
            face(boss, target.position());
        }
        crackedCrown(level);
        if (checkMirrors(level)) {
            return;
        }
        int gap = Math.max(1, (int) n("prison_strike_gap", 18));
        if (target != null && t % gap == 1 && strikeIndex < strikeOrder.size()) {
            int k = strikeOrder.get(strikeIndex++);
            Entity body = slotBody(k);
            if (body != null) {
                // The glint: a bright flash on the reflection first, then its line is marked.
                level.sendParticles(ParticleTypes.END_ROD, body.getX(), body.getY() + 1.6, body.getZ(), 12, 0.2, 0.3, 0.2, 0.05);
                level.playSound(null, body.getX(), body.getY(), body.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 1.4f, 1.6f);
                Beam b = addBeam(level, body, target, n("prison_strike_windup", 33), n("prison_strike_damage", 7), "prison_strike_hit");
                stat("prison_glint");
                if (b != null && k == realSlot) {
                    stat("prison_real_strike");
                }
            }
        }
        boolean pending = beams.stream().anyMatch(b -> b.key.equals("prison_strike_hit"));
        if (strikeIndex >= strikeOrder.size() && !pending) {
            stat("prison_done");
            breakPrison(level, false);
        }
    }

    /** Ends the prison. When broken by the player, she drops to the floor stunned. */
    private void breakPrison(ServerLevel level, boolean byPlayer) {
        for (Image i : reflections) {
            if (i != null) {
                shatter(level, i, true);
            }
        }
        reflections.clear();
        for (Mirror m : prisonMirrors) {
            clearMirror(level, m);
        }
        prisonMirrors.clear();
        realMirror = null;
        beams.removeIf(b -> b.key.equals("prison_strike_hit"));
        boss.setBreathing(false);
        boss.removeTag(SnowQueenRework.TAG_UNTOUCHABLE);
        saveMirrors();
        decoysNow = List.of();
        level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 1.5f, 0.7f);
        if (byPlayer) {
            stat("prison_broken");
            begin(Act.EXPOSED);
        } else {
            begin(Act.RECOVER);
        }
    }

    private void tickExposed(ServerLevel level) {
        Vec3 low = new Vec3(boss.getX(), floorAt(level, boss.getX(), boss.getY(), boss.getZ()) + n("exposed_height", 0.5), boss.getZ());
        flyTo(low, 0.3);
        if (t % 4 == 0) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState()), boss.getX(), boss.getY() + boss.getBbHeight(), boss.getZ(), 4, 0.3, 0.1, 0.3, 0.05);
        }
        if (t >= (int) n("exposed_ticks", 80)) {
            begin(Act.RECOVER);
        }
    }

    /** Called for every hit on the real Queen. A hit during the prison shatters it. */
    void onHurt(LivingIncomingDamageEvent event) {
        if (act == Act.PRISON && event.getSource().getEntity() != null && boss.level() instanceof ServerLevel level) {
            stat("prison_broken_hit");
            breakPrison(level, true);
        }
    }
}
