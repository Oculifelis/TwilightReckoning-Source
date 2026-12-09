package dev.twilightreckoning.boss.keeper;

import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.boss.Telegraph;
import dev.twilightreckoning.boss.lich.LichRework;
import dev.twilightreckoning.boss.newboss.NewBossFightGoal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Keeper fight, "maze stalker".
 * <ul>
 * <li>While anyone looks at it, it stands still and throws slow soul bolts down a marked aim line.</li>
 * <li>While nobody looks, it stalks through the maze and lunges along a marked lane once it has a straight run.</li>
 * <li>Every so often the hedges near its prey rustle, then a gap grows shut and a thin wall opens.</li>
 * <li>At half health it screams once: a marked ring, then damage and a short blindness inside it.</li>
 * <li>Expert, low health: the maze lanterns go out and it turns unseen; only its eyes show.</li>
 * </ul>
 */
public final class KeeperFightGoal extends NewBossFightGoal<KeeperEntity> {
    public static final Stats STATS = new Stats();
    /** Extra watchers for the headless check (a pig can't be a player). */
    public static final List<LivingEntity> TEST_WATCHERS = new CopyOnWriteArrayList<>();
    public static final TagKey<Block> HEDGES = TagKey.create(Registries.BLOCK,
            Identifier.fromNamespaceAndPath(TwilightReckoning.MOD_ID, "keeper_hedges"));
    public static final TagKey<Block> LANTERNS = TagKey.create(Registries.BLOCK,
            Identifier.fromNamespaceAndPath(TwilightReckoning.MOD_ID, "keeper_lanterns"));

    /** Order is synced to the client as the move number; the model reads it, so add new moves at the end. */
    private enum Act { STALK, LUNGE_MARK, LUNGE, SCREAM }

    private static final class Bolt {
        Vec3 pos;
        final Vec3 vel;
        final Vec3 end;
        int life;

        Bolt(Vec3 pos, Vec3 vel, Vec3 end, int life) {
            this.pos = pos;
            this.vel = vel;
            this.end = end;
            this.life = life;
        }
    }

    /** One hedge change waiting for its rustle to finish. */
    private record Shift(BlockPos pos, BlockState to) {}

    private Act act = Act.STALK;
    private int actT;
    private Vec3 lungeFrom;
    private Vec3 lungeTo;
    private Vec3 lungeDir;
    private double lungeLen;
    private double lungeGone;
    private int lungeCd = 40;
    private int boltCd = 30;
    private int aimT = -1;
    private Vec3 aimFrom;
    private Vec3 aimTo;
    private Vec3 aimAt;
    private final List<Bolt> bolts = new ArrayList<>();
    private int shiftCd = 120;
    private int rustleT = -1;
    private final List<Shift> shifts = new ArrayList<>();
    private Vec3 screamAt;

    public KeeperFightGoal(KeeperEntity boss) {
        super(boss, STATS);
    }

    @Override
    public boolean canUse() {
        LivingEntity t = boss.getTarget();
        return t != null && t.isAlive();
    }

    @Override
    public boolean canContinueToUse() {
        return canUse() || act == Act.SCREAM || !bolts.isEmpty();
    }

    @Override
    public void start() {
        act = Act.STALK;
        actT = 0;
    }

    @Override
    public void stop() {
        boss.setStill(false);
        hold();
        if (act != Act.SCREAM) {
            act = Act.STALK;
        }
        aimT = -1;
    }

    /** The scream is the only act that makes the Keeper untouchable. */
    public boolean isScreaming() {
        return act == Act.SCREAM;
    }

    private boolean phase2() {
        return boss.flag(KeeperEntity.F_SCREAMED);
    }

    private double pace() {
        return phase2() ? n("phase2_pace", 0.75) : 1.0;
    }

    /** Someone has it in view: a player (or test watcher) facing it within the look cone, with a clear line of sight. */
    boolean watched(ServerLevel level) {
        double range = n("watch_range", 48);
        for (Player p : level.players()) {
            if (!p.isSpectator() && p.isAlive() && p.distanceToSqr(boss) < range * range && looksAt(p)) {
                return true;
            }
        }
        for (LivingEntity e : TEST_WATCHERS) {
            if (e.isAlive() && e.level() == level && e.distanceToSqr(boss) < range * range && looksAt(e)) {
                return true;
            }
        }
        return false;
    }

    private boolean looksAt(LivingEntity e) {
        Vec3 view = Vec3.directionFromRotation(e.getXRot(), e.getYHeadRot());
        Vec3 to = new Vec3(boss.getX() - e.getX(), boss.getY(0.6) - e.getEyeY(), boss.getZ() - e.getZ());
        double len = to.length();
        if (len < 1.0e-3) {
            return true;
        }
        return view.dot(to.scale(1 / len)) > n("watch_dot", 0.6) && e.hasLineOfSight(boss);
    }

    @Override
    public void tick() {
        if (!(boss.level() instanceof ServerLevel level)) {
            return;
        }
        boss.setAnim(act.ordinal());
        t++;
        actT++;
        LivingEntity target = boss.getTarget();
        tickBolts(level);
        tickShift(level, target);
        tickDark(level);

        if (act != Act.SCREAM && !phase2() && healthFrac() <= n("scream_at", 0.5)) {
            beginScream(level);
        }
        if (act == Act.SCREAM) {
            tickScream(level);
            return;
        }
        if (target == null) {
            hold();
            return;
        }
        boolean seen = watched(level);
        boss.setStill(seen);
        if (seen) {
            stat("watched_ticks");
            if (act != Act.STALK) {
                // Caught mid-move: it freezes where it is and the lunge is dropped.
                stat("lunge_cancel");
                act = Act.STALK;
                hitThisAct.clear();
                lungeCd = (int) (n("lunge_cooldown", 70) * pace());
            }
            hold();
            boss.getLookControl().setLookAt(target, 10, 10);
            tickAim(level, target);
            return;
        }
        aimT = -1;
        switch (act) {
            case STALK -> tickStalk(level, target);
            case LUNGE_MARK -> tickLungeMark(level);
            case LUNGE -> tickLunge(level);
            default -> {}
        }
    }

    // ---- Stalk and lunge -------------------------------------------------------------------------------------------

    private void tickStalk(ServerLevel level, LivingEntity target) {
        stat("stalk_ticks");
        if (lungeCd > 0) {
            lungeCd--;
        }
        double d = boss.distanceTo(target);
        if (lungeCd <= 0 && d > 2.5 && d <= n("lunge_range", 10) && clearRun(level, target)) {
            Vec3 dir = flatTo(boss.position(), target.position());
            lungeFrom = boss.position();
            lungeLen = Math.min(n("lunge_range", 10) + 2, d + n("lunge_overshoot", 2));
            lungeTo = lungeFrom.add(dir.scale(lungeLen));
            lungeDir = dir;
            lungeGone = 0;
            act = Act.LUNGE_MARK;
            actT = 0;
            hitThisAct.clear();
            face(dir);
            hold();
            stat("lunge_mark");
            return;
        }
        if (t % 10 == 0 || boss.getNavigation().isDone()) {
            boss.getNavigation().moveTo(target, n("stalk_speed", 1.0) * (phase2() ? n("phase2_speed", 1.3) : 1.0));
        }
    }

    /** A straight, walkable run to the target: no block between them at knee and chest height, and floor all the way. */
    private boolean clearRun(ServerLevel level, LivingEntity target) {
        if (Math.abs(target.getY() - boss.getY()) > 1.5) {
            return false;
        }
        for (double h : new double[] {0.5, 1.5}) {
            Vec3 a = boss.position().add(0, h, 0);
            Vec3 b = target.position().add(0, h, 0);
            if (level.clip(new ClipContext(a, b, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, boss)).getType() != HitResult.Type.MISS) {
                return false;
            }
        }
        Vec3 dir = flatTo(boss.position(), target.position());
        double len = boss.distanceTo(target);
        for (double s = 1; s < len; s += 1) {
            BlockPos below = BlockPos.containing(boss.position().add(dir.scale(s))).below();
            if (level.getBlockState(below).getCollisionShape(level, below).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private double laneHalf() {
        return n("lunge_half", 0.8);
    }

    private void tickLungeMark(ServerLevel level) {
        hold();
        face(lungeDir);
        int warn = warn(n("lunge_warn", 26) * pace(), n("lunge_damage", 8));
        if (actT % 3 == 1) {
            lane(level, lungeFrom, lungeTo, laneHalf(), Telegraph.WARN);
        }
        if (actT % 5 == 0) {
            level.sendParticles(ParticleTypes.SOUL, boss.getX(), boss.getY() + 2.2, boss.getZ(), 3, 0.3, 0.2, 0.3, 0.01);
        }
        if (actT >= warn) {
            act = Act.LUNGE;
            actT = 0;
            stat("lunge");
        }
    }

    private void tickLunge(ServerLevel level) {
        double speed = n("lunge_speed", 1.1);
        double step = Math.min(speed, lungeLen - lungeGone);
        Vec3 before = boss.position();
        boss.move(MoverType.SELF, lungeDir.scale(step));
        face(lungeDir);
        double moved = Math.sqrt(Math.pow(boss.getX() - before.x, 2) + Math.pow(boss.getZ() - before.z, 2));
        lungeGone += moved;
        // Hit what the body has swept so far; it never leaves the marked lane, so this stays inside the mark.
        Vec3 now = lungeFrom.add(lungeDir.scale(lungeGone));
        double reach = laneHalf() + margin();
        for (LivingEntity p : victims(level)) {
            if (!hitThisAct.contains(p.getUUID()) && onFloor(p, lungeFrom.y, 2.5) && segDist(p, lungeFrom, now) <= reach) {
                hitThisAct.add(p.getUUID());
                hurt(level, p, n("lunge_damage", 8), boss.position(), n("lunge_push", 1.0), "lunge_hit");
            }
        }
        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, boss.getX(), boss.getY() + 1.0, boss.getZ(), 2, 0.3, 0.5, 0.3, 0.01);
        if (lungeGone >= lungeLen - 0.05 || moved < step * 0.5 || actT > 40) {
            act = Act.STALK;
            actT = 0;
            hitThisAct.clear();
            lungeCd = (int) (n("lunge_cooldown", 70) * pace());
            hold();
        }
    }

    // ---- Soul bolts while watched ------------------------------------------------------------------------------------

    private void tickAim(ServerLevel level, LivingEntity target) {
        if (aimT < 0) {
            if (boltCd > 0) {
                boltCd--;
                return;
            }
            if (bolts.size() >= (int) n("bolt_max", 6) || !boss.hasLineOfSight(target)) {
                return;
            }
            aimFrom = new Vec3(boss.getX(), boss.getY() + 1.6, boss.getZ());
            Vec3 aim = target.position().add(0, target.getBbHeight() * 0.5, 0).subtract(aimFrom);
            if (aim.lengthSqr() < 1.0e-4) {
                return;
            }
            aimAt = aimFrom.add(aim);
            aimTo = aimFrom.add(aim.normalize().scale(n("bolt_range", 24)));
            var clip = level.clip(new ClipContext(aimFrom, aimTo, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, boss));
            if (clip.getType() != HitResult.Type.MISS) {
                aimTo = clip.getLocation();
            }
            aimT = 0;
            stat("bolt_aim");
        }
        aimT++;
        if (aimT % 3 == 1) {
            // Red aim line that stops short of the target's head, a ring under the aimed spot, then the rest of the path.
            Vec3 along = aimTo.subtract(aimFrom);
            double toAt = aimAt.subtract(aimFrom).length();
            if (toAt < along.length()) {
                Telegraph.aim(level, aimFrom, aimAt, Telegraph.WARN);
                if (along.length() > toAt + 1.5) {
                    Telegraph.line(level, aimFrom.add(along.normalize().scale(toAt + 1.5)), aimTo, Telegraph.WARN);
                }
            } else {
                Telegraph.aim(level, aimFrom, aimTo, Telegraph.WARN);
            }
        }
        if (aimT >= warn(n("bolt_warn", 26), n("bolt_damage", 4))) {
            Vec3 d = aimTo.subtract(aimFrom);
            double len = d.length();
            double speed = n("bolt_speed", 0.35);
            bolts.add(new Bolt(aimFrom, d.normalize().scale(speed), aimTo, (int) Math.ceil(len / speed) + 1));
            stat("bolt");
            aimT = -1;
            boltCd = (int) (n("bolt_interval", 50) * pace());
        }
    }

    private void tickBolts(ServerLevel level) {
        double r = n("bolt_radius", 0.5);
        for (int i = bolts.size() - 1; i >= 0; i--) {
            Bolt b = bolts.get(i);
            b.pos = b.pos.add(b.vel);
            b.life--;
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, b.pos.x, b.pos.y, b.pos.z, 2, 0.08, 0.08, 0.08, 0.0);
            if (t % 4 == 0) {
                // Keep the rest of the path marked while the bolt flies.
                Telegraph.line(level, b.pos, b.end, Telegraph.WARN);
            }
            boolean gone = b.life <= 0;
            AABB box = new AABB(b.pos, b.pos).inflate(r);
            for (LivingEntity p : victims(level)) {
                if (!gone && p.getBoundingBox().intersects(box)) {
                    hurt(level, p, n("bolt_damage", 4), b.pos, n("bolt_push", 0.4), "bolt_hit");
                    gone = true;
                }
            }
            BlockPos at = BlockPos.containing(b.pos);
            if (!level.getBlockState(at).getCollisionShape(level, at).isEmpty()) {
                gone = true;
            }
            if (gone) {
                level.sendParticles(ParticleTypes.SOUL, b.pos.x, b.pos.y, b.pos.z, 6, 0.2, 0.2, 0.2, 0.02);
                bolts.remove(i);
            }
        }
    }

    // ---- Hedge shifts -----------------------------------------------------------------------------------------------

    private void tickShift(ServerLevel level, LivingEntity target) {
        if (rustleT >= 0) {
            rustleT++;
            if (rustleT % 4 == 1) {
                for (Shift s : shifts) {
                    rustle(level, s);
                }
            }
            if (rustleT >= (int) n("shift_warn", 40)) {
                int done = 0;
                for (Shift s : shifts) {
                    if (s.to().isAir() ? level.getBlockState(s.pos()).is(HEDGES) : canGrowInto(level, s.pos())) {
                        boss.changeBlock(level, s.pos(), s.to());
                        done++;
                    }
                }
                stat(done > 0 ? "shift" : "shift_blocked");
                shifts.clear();
                rustleT = -1;
            }
            return;
        }
        if (target == null || act == Act.SCREAM) {
            return;
        }
        if (--shiftCd > 0) {
            return;
        }
        shiftCd = (int) (n("shift_interval", 240) * pace());
        planShift(level, target.blockPosition());
        if (!shifts.isEmpty()) {
            rustleT = 0;
            stat("rustle");
        }
    }

    private void rustle(ServerLevel level, Shift s) {
        BlockState shown = s.to().isAir() ? level.getBlockState(s.pos()) : s.to();
        Vec3 c = Vec3.atCenterOf(s.pos());
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, shown), c.x, c.y, c.z, 4, 0.4, 0.4, 0.4, 0.05);
        if (!s.to().isAir()) {
            // Where a hedge will grow, the floor is marked so nobody stands in the closing gap.
            level.sendParticles(new DustParticleOptions(Telegraph.RUNE, 0.9f), c.x, s.pos().getY() + 0.1, c.z, 2, 0.3, 0.0, 0.3, 0.0);
        }
    }

    private static boolean canGrowInto(ServerLevel level, BlockPos pos) {
        if (!level.getBlockState(pos).isAir()) {
            return false;
        }
        return level.getEntities((net.minecraft.world.entity.Entity) null, new AABB(pos).inflate(0.1),
                e -> e instanceof LivingEntity && e.isAlive()).isEmpty();
    }

    private boolean isHedge(ServerLevel level, BlockPos p) {
        return level.getBlockState(p).is(HEDGES);
    }

    /** Picks one gap to close and one thin wall to open near the prey, column by column. */
    private void planShift(ServerLevel level, BlockPos around) {
        int rad = (int) n("shift_radius", 10);
        int floor = BlockPos.containing(boss.position()).getY();
        List<List<Shift>> shuts = new ArrayList<>();
        List<List<Shift>> opens = new ArrayList<>();
        for (int dx = -rad; dx <= rad; dx++) {
            for (int dz = -rad; dz <= rad; dz++) {
                BlockPos base = new BlockPos(around.getX() + dx, floor, around.getZ() + dz);
                for (Direction.Axis axis : new Direction.Axis[] {Direction.Axis.X, Direction.Axis.Z}) {
                    Direction pos = Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE);
                    Direction side = pos.getClockWise();
                    // Open: a hedge one block thick (air on both sides across the wall), wall running along "axis".
                    if (isHedge(level, base) && isHedge(level, base.relative(pos)) && isHedge(level, base.relative(pos.getOpposite()))
                            && level.getBlockState(base.relative(side)).isAir() && level.getBlockState(base.relative(side.getOpposite())).isAir()) {
                        List<Shift> col = new ArrayList<>();
                        for (BlockPos q : new BlockPos[] {base, base.relative(pos)}) {
                            for (int h = 0; h < 6 && isHedge(level, q.above(h)); h++) {
                                col.add(new Shift(q.above(h).immutable(), Blocks.AIR.defaultBlockState()));
                            }
                        }
                        opens.add(col);
                    }
                    // Shut: hedge, then 1 to 3 air columns on floor, then hedge again along "axis"; start at the first air.
                    if (isHedge(level, base.relative(pos.getOpposite())) && level.getBlockState(base).isAir()) {
                        int gap = 0;
                        while (gap < 4 && level.getBlockState(base.relative(pos, gap)).isAir()) {
                            gap++;
                        }
                        int maxGap = (int) n("shut_max_gap", 3);
                        if (gap >= 1 && gap <= maxGap && isHedge(level, base.relative(pos, gap))) {
                            BlockPos wall = base.relative(pos.getOpposite());
                            int height = 0;
                            while (height < 6 && isHedge(level, wall.above(height))) {
                                height++;
                            }
                            List<Shift> col = new ArrayList<>();
                            for (int g = 0; g < gap; g++) {
                                BlockPos q = base.relative(pos, g);
                                BlockPos under = q.below();
                                if (level.getBlockState(under).getCollisionShape(level, under).isEmpty()) {
                                    col.clear();
                                    break;
                                }
                                for (int h = 0; h < height; h++) {
                                    if (level.getBlockState(q.above(h)).isAir()) {
                                        col.add(new Shift(q.above(h).immutable(), level.getBlockState(wall.above(h))));
                                    }
                                }
                            }
                            if (!col.isEmpty()) {
                                shuts.add(col);
                            }
                        }
                    }
                }
            }
        }
        if (!shuts.isEmpty()) {
            shifts.addAll(shuts.get(boss.getRandom().nextInt(shuts.size())));
        }
        if (!opens.isEmpty()) {
            List<Shift> pick = opens.get(boss.getRandom().nextInt(opens.size()));
            for (Shift s : pick) {
                boolean clash = false;
                for (Shift o : shifts) {
                    if (o.pos().equals(s.pos())) {
                        clash = true;
                    }
                }
                if (!clash) {
                    shifts.add(s);
                }
            }
        }
    }

    // ---- Scream -----------------------------------------------------------------------------------------------------

    private void beginScream(ServerLevel level) {
        boss.setFlag(KeeperEntity.F_SCREAMED, true);
        act = Act.SCREAM;
        actT = 0;
        aimT = -1;
        hitThisAct.clear();
        screamAt = boss.position();
        boss.addTag(LichRework.TAG_UNTOUCHABLE);
        boss.setStill(true);
        hold();
        stat("scream_mark");
        Telegraph.phase(level, boss);
    }

    private void tickScream(ServerLevel level) {
        hold();
        int warn = warn(n("scream_warn", 50), n("scream_damage", 6));
        double radius = n("scream_radius", 8);
        if (actT <= warn && actT % 3 == 1) {
            Telegraph.circle(level, screamAt, radius, (double) actT / warn, Telegraph.WARN);
        }
        if (actT % 4 == 0) {
            level.sendParticles(ParticleTypes.SCULK_SOUL, boss.getX(), boss.getY() + 2.3, boss.getZ(), 2, 0.2, 0.2, 0.2, 0.02);
        }
        if (actT == warn) {
            stat("scream");
            Telegraph.burst(level, screamAt, radius, Telegraph.WARN);
            for (LivingEntity p : victims(level)) {
                if (onFloor(p, screamAt.y, 3.0) && flatDist(p, screamAt) <= radius + margin()) {
                    hurt(level, p, n("scream_damage", 6), screamAt, n("scream_push", 0.6), "scream_hit");
                    p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, (int) n("scream_blind_ticks", 60), 0, false, true), boss);
                }
            }
        }
        if (actT >= warn + 10) {
            boss.removeTag(LichRework.TAG_UNTOUCHABLE);
            act = Act.STALK;
            actT = 0;
            lungeCd = 20;
            shiftCd = Math.min(shiftCd, 40);
        }
    }

    // ---- Expert: lanterns out ---------------------------------------------------------------------------------------

    private void tickDark(ServerLevel level) {
        if (!expert(level) || healthFrac() > n("dark_at", 0.35)) {
            return;
        }
        if (!boss.flag(KeeperEntity.F_DARK)) {
            boss.setFlag(KeeperEntity.F_DARK, true);
            int out = snuffLanterns(level);
            Telegraph.phase(level, boss);
            stat("dark");
            TwilightReckoning.LOG.debug("Keeper put out {} lanterns", out);
        }
        if (!boss.hasEffect(MobEffects.INVISIBILITY)) {
            boss.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, -1, 0, false, false));
        }
        if (t % 4 == 0) {
            Vec3 fwd = Vec3.directionFromRotation(0, boss.getYHeadRot());
            Vec3 side = new Vec3(-fwd.z, 0, fwd.x).scale(0.18);
            Vec3 eye = new Vec3(boss.getX(), boss.getEyeY(), boss.getZ()).add(fwd.scale(0.35));
            DustParticleOptions glint = new DustParticleOptions(0xFF8A2B, 0.5f);
            level.sendParticles(glint, eye.x + side.x, eye.y, eye.z + side.z, 1, 0, 0, 0, 0);
            level.sendParticles(glint, eye.x - side.x, eye.y, eye.z - side.z, 1, 0, 0, 0, 0);
        }
    }

    private int snuffLanterns(ServerLevel level) {
        int rad = (int) n("dark_radius", 28);
        BlockPos home = BlockPos.containing(boss.home());
        int out = 0;
        for (BlockPos p : BlockPos.betweenClosed(home.offset(-rad, -4, -rad), home.offset(rad, 10, rad))) {
            BlockState s = level.getBlockState(p);
            if (!s.is(LANTERNS)) {
                continue;
            }
            BlockState to = Blocks.AIR.defaultBlockState();
            if (s.is(Blocks.JACK_O_LANTERN) && s.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
                to = Blocks.CARVED_PUMPKIN.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, s.getValue(BlockStateProperties.HORIZONTAL_FACING));
            }
            boss.changeBlock(level, p.immutable(), to);
            level.sendParticles(ParticleTypes.SMOKE, p.getX() + 0.5, p.getY() + 0.6, p.getZ() + 0.5, 6, 0.2, 0.2, 0.2, 0.01);
            out++;
        }
        stats.counts.merge("lanterns_out", out, Integer::sum);
        return out;
    }

    /** Fight ends without a kill: drop bolts, pending shifts and the untouchable tag. */
    void cleanup(ServerLevel level) {
        bolts.clear();
        shifts.clear();
        rustleT = -1;
        aimT = -1;
        boss.removeTag(LichRework.TAG_UNTOUCHABLE);
        act = Act.STALK;
    }
}
