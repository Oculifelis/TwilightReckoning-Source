package dev.twilightreckoning.boss.thorn;

import dev.twilightreckoning.boss.Telegraph;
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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Thorn fight, "spirit duel".
 * <ul>
 * <li>Bramble patches sprout under and around its prey as marked circles, then spike.</li>
 * <li>Slash lanes are marked across the arena, then Thorn cuts down them.</li>
 * <li>From 60% health, marked thorn walls rise in a cross and split the arena into four rooms; Thorn phases between them.</li>
 * <li>At 25% it starts a slash dance: marked lanes one after another, each with a green gap to step into.</li>
 * <li>Expert: spent bramble patches stay on the floor as marked hazards.</li>
 * </ul>
 */
public final class ThornFightGoal extends NewBossFightGoal<ThornEntity> {
    public static final Stats STATS = new Stats();
    /** Last dance lane, for the headless check: its gap centre and the lane direction. */
    public static volatile Vec3 danceGap;
    public static volatile int danceLaneNo;

    /** Order is synced to the client as the move number; the model reads it, so add new moves at the end. */
    private enum Act { GLIDE, BRAMBLE, SLASH_MARK, SLASH, WALL_MARK, DANCE }

    private record Hazard(Vec3 c, double r) {}

    private Act act = Act.GLIDE;
    private int actT;
    private int attackCd = 40;
    private int roomCd = 180;
    private boolean nextSlash;
    private final List<Vec3> brambles = new ArrayList<>();
    private final List<Hazard> hazards = new ArrayList<>();
    private final Map<UUID, Integer> hazardHit = new HashMap<>();
    private Vec3 laneA;
    private Vec3 laneB;
    private Vec3 laneDir;
    private double laneLen;
    private double laneGone;
    private final List<BlockPos> wallPlan = new ArrayList<>();
    private int danceLane;
    private int danceCd;
    private double gap0;
    private double gap1;

    public ThornFightGoal(ThornEntity boss) {
        super(boss, STATS);
    }

    @Override
    public boolean canUse() {
        LivingEntity t = boss.getTarget();
        return t != null && t.isAlive();
    }

    @Override
    public boolean canContinueToUse() {
        return canUse() || act == Act.WALL_MARK;
    }

    @Override
    public void stop() {
        if (act != Act.WALL_MARK) {
            act = Act.GLIDE;
        }
        boss.setDeltaMovement(Vec3.ZERO);
    }

    private boolean expertOn(ServerLevel level) {
        return expert(level);
    }

    private double pace() {
        double p = 1.0;
        if (boss.flag(ThornEntity.F_WALLS)) {
            p *= n("phase2_pace", 0.85);
        }
        return p;
    }

    private double floorY() {
        return boss.home().y;
    }

    @Override
    public void tick() {
        if (!(boss.level() instanceof ServerLevel level)) {
            return;
        }
        boss.setAnim(act.ordinal());
        t++;
        actT++;
        tickHazards(level);
        LivingEntity target = boss.getTarget();
        if (act == Act.GLIDE || act == Act.BRAMBLE) {
            if (!boss.flag(ThornEntity.F_WALLS) && healthFrac() <= n("walls_at", 0.6)) {
                beginWalls(level);
            } else if (!boss.flag(ThornEntity.F_DANCE) && healthFrac() <= n("dance_at", 0.25) && target != null && act == Act.GLIDE) {
                boss.setFlag(ThornEntity.F_DANCE, true);
                Telegraph.phase(level, boss);
                beginDance();
            } else if (boss.flag(ThornEntity.F_DANCE) && act == Act.GLIDE && target != null && --danceCd <= 0) {
                beginDance();
            }
        }
        switch (act) {
            case GLIDE -> tickGlide(level, target);
            case BRAMBLE -> tickBramble(level);
            case SLASH_MARK -> tickSlashMark(level);
            case SLASH -> tickSlash(level);
            case WALL_MARK -> tickWallMark(level);
            case DANCE -> tickDance(level, target);
        }
        if (t % 3 == 0) {
            level.sendParticles(ParticleTypes.SPORE_BLOSSOM_AIR, boss.getX(), boss.getY() + 1.0, boss.getZ(), 1, 0.3, 0.6, 0.3, 0.0);
        }
    }

    // ---- Moving ---------------------------------------------------------------------------------------------------

    private void glideTo(Vec3 want, double speed) {
        Vec3 d = new Vec3(want.x - boss.getX(), floorY() + n("hover", 0.4) - boss.getY(), want.z - boss.getZ());
        double len = d.length();
        if (len > speed) {
            d = d.scale(speed / len);
        }
        boss.move(MoverType.SELF, d);
        boss.setDeltaMovement(Vec3.ZERO);
    }

    private void tickGlide(ServerLevel level, LivingEntity target) {
        if (target == null) {
            glideTo(boss.home(), n("glide_speed", 0.22));
            return;
        }
        Vec3 away = flatTo(target.position(), boss.position());
        Vec3 want = target.position().add(away.scale(n("keep_distance", 5)));
        glideTo(want, n("glide_speed", 0.22));
        face(flatTo(boss.position(), target.position()));
        if (boss.flag(ThornEntity.F_WALLS) && --roomCd <= 0) {
            phaseRoom(level);
            roomCd = (int) (n("room_interval", 180) * pace());
            return;
        }
        if (--attackCd > 0) {
            return;
        }
        if (nextSlash && clearRun(level, target)) {
            beginSlash(level, target);
        } else {
            beginBramble(level, target);
        }
        nextSlash = !nextSlash;
    }

    /** Thorn fades and reappears in another of the four rooms the walls made. */
    private void phaseRoom(ServerLevel level) {
        Vec3 h = boss.home();
        double off = n("walls_arm", 9) / 2.0;
        int qx = boss.getX() >= h.x ? 1 : -1;
        int qz = boss.getZ() >= h.z ? 1 : -1;
        int pick = boss.getRandom().nextInt(3);
        int nx = pick == 1 ? qx : -qx;
        int nz = pick == 0 ? qz : -qz;
        Vec3 to = new Vec3(h.x + nx * off, floorY() + n("hover", 0.4), h.z + nz * off);
        level.sendParticles(ParticleTypes.CHERRY_LEAVES, boss.getX(), boss.getY() + 1, boss.getZ(), 30, 0.4, 0.8, 0.4, 0.05);
        boss.snapTo(to.x, to.y, to.z, boss.getYRot(), boss.getXRot());
        level.sendParticles(ParticleTypes.CHERRY_LEAVES, to.x, to.y + 1, to.z, 30, 0.4, 0.8, 0.4, 0.05);
        stat("phase_room");
    }

    private boolean clearRun(ServerLevel level, LivingEntity target) {
        Vec3 a = boss.position().add(0, 1.0, 0);
        Vec3 b = target.position().add(0, 1.0, 0);
        return Math.abs(target.getY() - floorY()) < 2.0
                && level.clip(new ClipContext(a, b, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, boss)).getType() == HitResult.Type.MISS;
    }

    // ---- Brambles -------------------------------------------------------------------------------------------------

    private BlockState thornLook() {
        Block b = BuiltInRegistries.BLOCK.getValue(Identifier.parse("twilightforest:green_thorns"));
        return b == Blocks.AIR ? Blocks.SWEET_BERRY_BUSH.defaultBlockState() : b.defaultBlockState();
    }

    private void beginBramble(ServerLevel level, LivingEntity target) {
        brambles.clear();
        int count = (int) n("bramble_count", 3) + (boss.flag(ThornEntity.F_WALLS) ? 1 : 0);
        double spread = n("bramble_spread", 4);
        brambles.add(new Vec3(target.getX(), floorY(), target.getZ()));
        for (int i = 1; i < count; i++) {
            double a = boss.getRandom().nextDouble() * Math.PI * 2;
            double r = 2 + boss.getRandom().nextDouble() * (spread - 2);
            brambles.add(new Vec3(target.getX() + Math.cos(a) * r, floorY(), target.getZ() + Math.sin(a) * r));
        }
        act = Act.BRAMBLE;
        actT = 0;
        hitThisAct.clear();
        stat("bramble_mark");
    }

    private void tickBramble(ServerLevel level) {
        LivingEntity target = boss.getTarget();
        if (target != null) {
            face(flatTo(boss.position(), target.position()));
        }
        int warn = warn(n("bramble_warn", 38) * pace(), n("bramble_damage", 6));
        double r = n("bramble_radius", 1.6);
        if (actT < warn && actT % 3 == 1) {
            BlockParticleOption sprout = new BlockParticleOption(ParticleTypes.BLOCK, thornLook());
            for (Vec3 c : brambles) {
                Telegraph.circle(level, c, r, (double) actT / warn, Telegraph.WARN);
                level.sendParticles(sprout, c.x, c.y + 0.1, c.z, 3, r * 0.4, 0.05, r * 0.4, 0.02);
            }
        }
        if (actT == warn) {
            stat("bramble");
            for (Vec3 c : brambles) {
                level.sendParticles(ParticleTypes.CRIT, c.x, c.y + 0.6, c.z, 20, r * 0.5, 0.5, r * 0.5, 0.1);
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, thornLook()), c.x, c.y + 0.5, c.z, 16, r * 0.4, 0.5, r * 0.4, 0.1);
                for (LivingEntity p : victims(level)) {
                    if (!hitThisAct.contains(p.getUUID()) && onFloor(p, c.y, 2.0) && flatDist(p, c) <= r + margin()) {
                        hitThisAct.add(p.getUUID());
                        hurt(level, p, n("bramble_damage", 6), c, n("bramble_push", 0.3), "bramble_hit");
                    }
                }
                if (expertOn(level)) {
                    hazards.add(new Hazard(c, r));
                    while (hazards.size() > (int) n("hazard_max", 16)) {
                        hazards.remove(0);
                    }
                    stat("hazard");
                }
            }
        }
        if (actT >= warn + 6) {
            endAttack();
        }
    }

    private void tickHazards(ServerLevel level) {
        if (hazards.isEmpty()) {
            return;
        }
        // Every 6 ticks keeps the lingering patches one unbroken red warning, so they don't replay the tell sound.
        if (t % 6 == 0) {
            BlockParticleOption sprout = new BlockParticleOption(ParticleTypes.BLOCK, thornLook());
            for (Hazard h : hazards) {
                Telegraph.circle(level, h.c(), h.r(), 1.0, Telegraph.WARN);
                level.sendParticles(sprout, h.c().x, h.c().y + 0.1, h.c().z, 1, h.r() * 0.4, 0.05, h.r() * 0.4, 0.0);
            }
        }
        int every = (int) n("hazard_every", 20);
        for (LivingEntity p : victims(level)) {
            Integer last = hazardHit.get(p.getUUID());
            if (last != null && t - last < every) {
                continue;
            }
            for (Hazard h : hazards) {
                if (onFloor(p, h.c().y, 1.5) && flatDist(p, h.c()) <= h.r() + margin()) {
                    hazardHit.put(p.getUUID(), t);
                    hurt(level, p, n("hazard_damage", 2), null, 0, "hazard_hit");
                    p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, (int) n("hazard_slow_ticks", 40), 0), boss);
                    break;
                }
            }
        }
    }

    // ---- Slash lanes ----------------------------------------------------------------------------------------------

    private double laneHalf() {
        return n("slash_half", 0.9);
    }

    /** Lane from a through b's direction, cut short where a wall stands. */
    private void setLane(ServerLevel level, Vec3 a, Vec3 dir, double len) {
        Vec3 from = new Vec3(a.x, floorY(), a.z);
        Vec3 end = from.add(dir.scale(len));
        var clip = level.clip(new ClipContext(from.add(0, 1.0, 0), end.add(0, 1.0, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, boss));
        if (clip.getType() != HitResult.Type.MISS) {
            double cut = Math.max(1.0, clip.getLocation().subtract(from.add(0, 1.0, 0)).multiply(1, 0, 1).length() - 0.6);
            end = from.add(dir.scale(cut));
            len = cut;
        }
        laneA = from;
        laneB = end;
        laneDir = dir;
        laneLen = len;
        laneGone = 0;
    }

    private void beginSlash(ServerLevel level, LivingEntity target) {
        Vec3 dir = flatTo(boss.position(), target.position());
        setLane(level, boss.position(), dir, n("slash_length", 14));
        act = Act.SLASH_MARK;
        actT = 0;
        hitThisAct.clear();
        face(dir);
        stat("slash_mark");
    }

    private void tickSlashMark(ServerLevel level) {
        face(laneDir);
        int warn = warn(n("slash_warn", 26) * pace(), n("slash_damage", 8));
        if (actT % 3 == 1) {
            lane(level, laneA, laneB, laneHalf(), Telegraph.WARN);
        }
        if (actT >= warn) {
            act = Act.SLASH;
            actT = 0;
            stat("slash");
        }
    }

    private void tickSlash(ServerLevel level) {
        double step = Math.min(n("slash_speed", 1.6), laneLen - laneGone);
        laneGone += step;
        Vec3 now = laneA.add(laneDir.scale(laneGone));
        boss.snapTo(now.x, floorY() + n("hover", 0.4), now.z, boss.getYRot(), boss.getXRot());
        level.sendParticles(ParticleTypes.SWEEP_ATTACK, now.x, floorY() + 1.0, now.z, 1, 0, 0, 0, 0);
        double reach = laneHalf() + margin();
        for (LivingEntity p : victims(level)) {
            if (!hitThisAct.contains(p.getUUID()) && onFloor(p, floorY(), 2.5) && segDist(p, laneA, now) <= reach) {
                hitThisAct.add(p.getUUID());
                hurt(level, p, n("slash_damage", 8), now, n("slash_push", 0.8), "slash_hit");
            }
        }
        if (laneGone >= laneLen - 0.01 || actT > 30) {
            endAttack();
        }
    }

    private void endAttack() {
        act = Act.GLIDE;
        actT = 0;
        hitThisAct.clear();
        attackCd = (int) (n("attack_gap", 40) * pace());
    }

    // ---- Thorn walls ----------------------------------------------------------------------------------------------

    private BlockState wallBlock() {
        Block b = BuiltInRegistries.BLOCK.getValue(Identifier.parse(text("wall_block", "twilightforest:thorn_leaves")));
        BlockState s = (b == Blocks.AIR ? Blocks.OAK_LEAVES : b).defaultBlockState();
        if (s.hasProperty(BlockStateProperties.PERSISTENT)) {
            s = s.setValue(BlockStateProperties.PERSISTENT, true);
        }
        return s;
    }

    private void beginWalls(ServerLevel level) {
        boss.setFlag(ThornEntity.F_WALLS, true);
        wallPlan.clear();
        Vec3 h = boss.home();
        int arm = (int) n("walls_arm", 9);
        int door0 = (int) n("door_at", 4);
        int doorW = (int) n("door_width", 2);
        int height = (int) n("wall_height", 3);
        BlockPos c = BlockPos.containing(h.x, floorY(), h.z);
        for (int d = -arm; d <= arm; d++) {
            int ad = Math.abs(d);
            boolean door = ad >= door0 && ad < door0 + doorW;
            if (door) {
                continue;
            }
            for (BlockPos base : new BlockPos[] {c.offset(d, 0, 0), c.offset(0, 0, d)}) {
                if (base.equals(c) && d != 0) {
                    continue;
                }
                BlockPos under = base.below();
                if (level.getBlockState(under).getCollisionShape(level, under).isEmpty()) {
                    continue;
                }
                for (int y = 0; y < height; y++) {
                    BlockPos p = base.above(y);
                    if (level.getBlockState(p).isAir() && !wallPlan.contains(p)) {
                        wallPlan.add(p.immutable());
                    }
                }
            }
        }
        act = Act.WALL_MARK;
        actT = 0;
        stat("walls_mark");
        Telegraph.phase(level, boss);
    }

    private void tickWallMark(ServerLevel level) {
        int warn = (int) n("walls_warn", 50);
        boss.setDeltaMovement(Vec3.ZERO);
        Vec3 h = boss.home();
        double arm = n("walls_arm", 9) + 0.5;
        if (actT % 3 == 1) {
            // The wall lines on the floor, with the doorways left open.
            double d0 = n("door_at", 4);
            double d1 = d0 + n("door_width", 2);
            double y = floorY();
            for (int s = -1; s <= 1; s += 2) {
                Telegraph.line(level, new Vec3(h.x, y + 0.1, h.z), new Vec3(h.x + s * (d0 - 0.5), y + 0.1, h.z), Telegraph.WARN);
                Telegraph.line(level, new Vec3(h.x + s * (d1 - 0.5), y + 0.1, h.z), new Vec3(h.x + s * arm, y + 0.1, h.z), Telegraph.WARN);
                Telegraph.line(level, new Vec3(h.x, y + 0.1, h.z), new Vec3(h.x, y + 0.1, h.z + s * (d0 - 0.5)), Telegraph.WARN);
                Telegraph.line(level, new Vec3(h.x, y + 0.1, h.z + s * (d1 - 0.5)), new Vec3(h.x, y + 0.1, h.z + s * arm), Telegraph.WARN);
            }
            BlockParticleOption sprout = new BlockParticleOption(ParticleTypes.BLOCK, wallBlock());
            for (int i = 0; i < wallPlan.size(); i += 3) {
                BlockPos p = wallPlan.get(i);
                if (p.getY() == (int) Math.floor(floorY())) {
                    level.sendParticles(sprout, p.getX() + 0.5, p.getY() + 0.1, p.getZ() + 0.5, 1, 0.3, 0.05, 0.3, 0.0);
                }
            }
        }
        if (actT >= warn) {
            BlockState wall = wallBlock();
            int placed = 0;
            for (BlockPos p : wallPlan) {
                if (level.getBlockState(p).isAir() && level.getEntities((Entity) null, new AABB(p).deflate(0.05),
                        e -> e instanceof LivingEntity && e.isAlive()).isEmpty()) {
                    boss.changeBlock(level, p, wall);
                    placed++;
                }
            }
            stats.counts.merge("wall_blocks", placed, Integer::sum);
            stat("walls");
            wallPlan.clear();
            roomCd = 20;
            endAttack();
        }
    }

    // ---- Slash dance ----------------------------------------------------------------------------------------------

    private void beginDance() {
        act = Act.DANCE;
        actT = 0;
        danceLane = 0;
        laneA = null;
        hitThisAct.clear();
        stat("dance");
    }

    private void tickDance(ServerLevel level, LivingEntity target) {
        int lanes = (int) n("dance_lanes", 5);
        int warn = warn(n("dance_warn", 30), n("dance_damage", 7));
        int rest = (int) n("dance_rest", 8);
        if (laneA == null) {
            if (danceLane >= lanes || target == null) {
                danceCd = (int) n("dance_interval", 500);
                endAttack();
                return;
            }
            double len = n("dance_length", 16);
            double ang = Math.toRadians(boss.getRandom().nextDouble() * 180 + danceLane * (180.0 / lanes));
            Vec3 dir = new Vec3(Math.cos(ang), 0, Math.sin(ang));
            Vec3 mid = new Vec3(target.getX(), floorY(), target.getZ());
            Vec3 start = mid.subtract(dir.scale(len / 2));
            laneA = start;
            laneB = start.add(dir.scale(len));
            laneDir = dir;
            laneLen = len;
            // The gap sits next to the prey, never right under it, so it has to step.
            double side = boss.getRandom().nextBoolean() ? 1 : -1;
            double centre = len / 2 + side * (n("dance_gap_offset", 2.0) + boss.getRandom().nextDouble());
            double gap = n("dance_gap", 3.0);
            gap0 = centre - gap / 2;
            gap1 = centre + gap / 2;
            danceGap = laneA.add(dir.scale(centre));
            danceLaneNo++;
            actT = 0;
            hitThisAct.clear();
            boss.snapTo(start.x, floorY() + n("hover", 0.4), start.z, boss.getYRot(), boss.getXRot());
            face(dir);
            stat("dance_lane_mark");
        }
        if (actT < warn && actT % 3 == 1) {
            Vec3 g0 = laneA.add(laneDir.scale(gap0));
            Vec3 g1 = laneA.add(laneDir.scale(gap1));
            lane(level, laneA, g0, laneHalf(), Telegraph.WARN);
            lane(level, g1, laneB, laneHalf(), Telegraph.WARN);
            lane(level, g0, g1, laneHalf(), Telegraph.SAFE);
        }
        if (actT == warn) {
            stat("dance_lane");
            double reach = laneHalf() + margin();
            for (LivingEntity p : victims(level)) {
                if (!onFloor(p, floorY(), 2.5) || segDist(p, laneA, laneB) > reach) {
                    continue;
                }
                double along = (p.getX() - laneA.x) * laneDir.x + (p.getZ() - laneA.z) * laneDir.z;
                // Safe only with the whole body inside the green gap.
                if (along >= gap0 + margin() && along <= gap1 - margin()) {
                    stat("dance_dodged");
                    continue;
                }
                hurt(level, p, n("dance_damage", 7), null, 0, "dance_hit");
            }
            for (double s = 0; s <= laneLen; s += 1.0) {
                if (s < gap0 || s > gap1) {
                    Vec3 q = laneA.add(laneDir.scale(s));
                    level.sendParticles(ParticleTypes.SWEEP_ATTACK, q.x, floorY() + 1.0, q.z, 1, 0, 0, 0, 0);
                }
            }
            boss.snapTo(laneB.x, floorY() + n("hover", 0.4), laneB.z, boss.getYRot(), boss.getXRot());
        }
        if (actT >= warn + rest) {
            danceLane++;
            laneA = null;
        }
    }
}
