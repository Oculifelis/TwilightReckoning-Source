package dev.twilightreckoning.boss.lich;

import dev.twilightreckoning.boss.BossTuning;
import dev.twilightreckoning.boss.Telegraph;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.monster.skeleton.Skeleton;
import net.minecraft.world.level.block.AbstractCandleBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;
import twilightforest.block.LightableBlock;
import twilightforest.entity.boss.Lich;
import twilightforest.entity.monster.LichMinion;
import twilightforest.entity.projectile.LichBolt;
import twilightforest.entity.projectile.LichBomb;
import twilightforest.init.TFSounds;

/**
 * The reworked Lich fight. Phase 1: shielded caster (soul volleys, marked flare rain). Phase 2: fixed four-point
 * teleports with rune marks and shadow clones. Phase 3: capped helpers and a soul storm with safe gaps. Expert
 * (tuning "expert_mode"): at 25% health a floating skull, unhurtable while a phylactery stands.
 */
public final class LichFightGoal extends Goal {
    /** Counters for the headless check. */
    public static final Map<String, Integer> STATS = new ConcurrentHashMap<>();

    private enum Act { NONE, VOLLEY, FLARES, JUMP, HELPERS, STORM, RISE }

    private static final int SKULL = 4;
    private static final double[] DX = {0, 1, 0, -1};
    private static final double[] DZ = {-1, 0, 1, 0};

    private static final class Strike {
        final Vec3 pos;
        final double radius;
        final float damage;
        final int total;
        int left;

        Strike(Vec3 pos, double radius, float damage, int total) {
            this.pos = pos;
            this.radius = radius;
            this.damage = damage;
            this.total = total;
            this.left = total;
        }
    }

    private final Lich lich;
    private int phase = 1;
    private int nextPhase = 1;
    private int shift;
    private Act act = Act.NONE;
    private int t;
    private int cd = 40;
    private int helperCd = 60;
    private int stormCd = 100;
    private int lastPoint = -1;
    private Vec3 anchor;
    private boolean lastWasVolley;
    private int fired;
    private final List<Strike> strikes = new ArrayList<>();
    private final Vec3[] points = new Vec3[4];
    private int jumpIdx;
    private final List<Integer> cloneIdx = new ArrayList<>();
    private final List<Vec3> spots = new ArrayList<>();
    private final boolean[] marked = new boolean[8];
    private Vec3 stormCenter = Vec3.ZERO;
    private List<BlockPos> candles = List.of();
    private double riseY;
    private static final String CRYSTAL_ID = "TwilightReckoningPhylactery";
    private static final String CRYSTAL_POS = "TwilightReckoningPhylacteryPos";
    private static final String CRYSTAL_OWNER = "TwilightReckoningLich";
    private UUID crystalId;
    private int crystalMissingTicks;

    public LichFightGoal(Lich lich) {
        this.lich = lich;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    private static double n(String key, double fallback) {
        return BossTuning.num(LichRework.NAME, key, fallback);
    }

    /** A wind-up after every speed scale, never shorter than the shared minimum for a hit of this size. */
    private static int warn(double ticks, double damage) {
        return Telegraph.windup(LichRework.NAME, ticks, damage);
    }

    private static int warn(double ticks) {
        return Telegraph.windup(LichRework.NAME, ticks);
    }

    private static void stat(String key) {
        STATS.merge(key, 1, Integer::sum);
    }

    @Override
    public boolean canUse() {
        return lich.entityTags().contains(LichRework.TAG_SKULL) || (lich.getTarget() != null && lich.tickCount > 20);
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
        if (lich.entityTags().contains(LichRework.TAG_SKULL)) {
            phase = SKULL;
            lich.setNoGravity(true);
        } else {
            anchor = null;
            phase = wantPhase();
            if (phase == 2) {
                lich.addTag(LichRework.TAG_P2);
            }
        }
    }

    @Override
    public void stop() {
        if (phase != SKULL) {
            strikes.clear();
            if (act == Act.RISE) {
                lich.removeTag(LichRework.TAG_UNTOUCHABLE);
                lich.setNoGravity(false);
            }
            act = Act.NONE;
            if (shift > 0) {
                shift = 0;
                lich.removeTag(LichRework.TAG_UNTOUCHABLE);
            }
        }
    }

    private boolean expert(ServerLevel level) {
        String mode = BossTuning.text(LichRework.NAME, "expert_mode", "hard");
        return mode.equals("always") || (mode.equals("hard") && level.getDifficulty() == Difficulty.HARD);
    }

    private double frac() {
        return lich.getHealth() / lich.getMaxHealth();
    }

    private int wantPhase() {
        if (lich.getShieldStrength() > 0) {
            return 1;
        }
        double f = frac();
        if (f > n("p2_health", 0.66)) {
            return 1;
        }
        return f > n("p3_health", 0.33) ? 2 : 3;
    }

    @Override
    public void tick() {
        if (!(lich.level() instanceof ServerLevel level)) {
            return;
        }
        LivingEntity target = lich.getTarget();
        if (phase == SKULL) {
            tickSkull(level, target);
            return;
        }
        if (target == null) {
            return;
        }
        lich.getLookControl().setLookAt(target, 30, 30);
        lich.getNavigation().stop();
        LichRework.holdTeleports(lich, LichRework.lookMinions(phase < 3));
        tickStrikes(level);
        if (act != Act.RISE) {
            holdSpot();
        }
        if (shift > 0) {
            tickShift(level);
            return;
        }
        if (act == Act.NONE) {
            int want = wantPhase();
            if (want > phase) {
                beginShift(level, phase + 1);
                return;
            }
            if (phase == 3 && expert(level) && lich.getShieldStrength() == 0 && frac() <= n("expert_health", 0.25)) {
                begin(Act.RISE);
                return;
            }
            if (cd > 0) {
                cd--;
            } else {
                choose(level, target);
            }
        } else if ((act == Act.VOLLEY || act == Act.FLARES || act == Act.STORM) && wantPhase() > phase) {
            // a phase starts on time even mid-attack, so the longer wind-ups never let a phase be skipped
            act = Act.NONE;
            beginShift(level, phase + 1);
            return;
        } else {
            runAct(level, target);
        }
        if (helperCd > 0) {
            helperCd--;
        }
        if (stormCd > 0) {
            stormCd--;
        }
    }

    /**
     * Twilight Forest teleports the Lich when it is hit, when it stands in a wall and when it strays from home.
     * In every phase only this goal moves it, so any other move is undone and the teleport fade is cleared.
     */
    private void holdSpot() {
        if (anchor == null) {
            anchor = lich.position();
            return;
        }
        if (lich.position().distanceToSqr(anchor) > 2.25) {
            if (outsideHome(anchor)) {
                // The spot itself is out of the tower (it fell, or was pushed out): Twilight Forest's trip home stands.
                anchor = lich.position();
                return;
            }
            lich.snapTo(anchor.x, anchor.y, anchor.z, lich.getYRot(), lich.getXRot());
            lich.setDeltaMovement(Vec3.ZERO);
            lich.setTeleportInvisibility(0);
            stat("tf_teleport_undone");
        }
    }

    /** Same test as Twilight Forest's home check, for a spot instead of the Lich's own height. */
    private boolean outsideHome(Vec3 p) {
        if (lich.getRestrictionPoint() == null) {
            return false;
        }
        BlockPos home = lich.getRestrictionPoint().pos();
        int r = lich.getHomeRadius();
        return home.distToCenterSqr(p) > (double) r * r || lich.getPhase() == 3 && p.y < home.getY() - 3;
    }

    private void begin(Act a) {
        act = a;
        t = 0;
    }

    private void end(int cooldown) {
        act = Act.NONE;
        cd = cooldown;
    }

    // ---------------------------------------------------------------- phase shift

    private void beginShift(ServerLevel level, int to) {
        nextPhase = to;
        shift = (int) n("shift_ticks", 40);
        lich.addTag(LichRework.TAG_UNTOUCHABLE);
        lich.removeTag(LichRework.TAG_P2);
        lich.despawnClones();
        Telegraph.phase(level, lich);
        level.playSound(null, lich.getX(), lich.getY(), lich.getZ(), TFSounds.SHIELD_ADD.get(), SoundSource.HOSTILE, 1.2f, 0.7f);
        stat("shift" + to);
    }

    private void tickShift(ServerLevel level) {
        shift--;
        if (shift <= 0) {
            phase = nextPhase;
            lich.removeTag(LichRework.TAG_UNTOUCHABLE);
            anchor = lich.position();
            if (phase == 2) {
                lich.addTag(LichRework.TAG_P2);
            }
            cd = 20;
            helperCd = (int) n("helper_first", 60);
            stormCd = (int) n("storm_first", 120);
        }
    }

    // ---------------------------------------------------------------- choosing and running attacks

    private void choose(ServerLevel level, LivingEntity target) {
        switch (phase) {
            case 1, SKULL -> {
                begin(lastWasVolley ? Act.FLARES : Act.VOLLEY);
                lastWasVolley = !lastWasVolley;
            }
            case 2 -> begin(Act.JUMP);
            default -> {
                if (helperCd <= 0 && helperCount(level) < (int) n("helper_cap", 4)) {
                    begin(Act.HELPERS);
                } else if (stormCd <= 0) {
                    begin(Act.STORM);
                } else {
                    begin(Act.VOLLEY);
                }
            }
        }
    }

    private void runAct(ServerLevel level, LivingEntity target) {
        switch (act) {
            case VOLLEY -> runVolley(level, target);
            case FLARES -> runFlares(level, target);
            case JUMP -> runJump(level, target);
            case HELPERS -> runHelpers(level);
            case STORM -> runStorm(level);
            case RISE -> runRise(level);
            default -> act = Act.NONE;
        }
        t++;
    }

    private void runVolley(ServerLevel level, LivingEntity target) {
        int windup = warn(n("volley_windup", 26));
        int count = (int) n("volley_count", 3);
        if (t == 0) {
            fired = 0;
        }
        // the aim stays marked until the last bolt of the volley has left
        if (t % 2 == 0 && fired < count) {
            Telegraph.aim(level, lich.getEyePosition(), Telegraph.chest(target), Telegraph.WARN);
            if (phase == 2) {
                // clones copy the aim so the real caster cannot be picked out by its marks
                for (Lich c : lich.getAllClones()) {
                    Telegraph.aim(level, c.getEyePosition(), Telegraph.chest(target), Telegraph.WARN);
                }
            }
        }
        if (t < windup) {
            lich.setAttackCooldown(windup - t);
            return;
        }
        if ((t - windup) % 4 == 0 && fired < count) {
            boolean bomb = fired == count - 1 && lich.getRandom().nextInt(3) == 0;
            lich.launchProjectileAt(bomb ? new LichBomb(level, lich) : new LichBolt(level, lich));
            lich.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            if (phase == 2) {
                for (Lich c : lich.getAllClones()) {
                    c.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                    level.sendParticles(ParticleTypes.SMOKE, c.getX(), c.getEyeY(), c.getZ(), 6, 0.2, 0.2, 0.2, 0.01);
                    c.playSound(TFSounds.LICH_SHOOT.get(), 1.0f, 1.1f);
                }
            }
            fired++;
            stat("bolt");
        }
        if (fired >= count) {
            stat("volley");
            end((int) n(phase == SKULL ? "skull_cooldown" : "volley_cooldown", phase == SKULL ? 90 : 60));
        }
    }

    private void runFlares(ServerLevel level, LivingEntity target) {
        if (t == 0) {
            int count = (int) n(phase == SKULL ? "skull_flare_count" : "flare_count", phase == SKULL ? 3 : 5);
            double radius = n("flare_radius", 2.0);
            float damage = (float) n("flare_damage", 6.0);
            int windup = warn(n("flare_windup", 38), damage);
            List<Vec3> chosen = new ArrayList<>();
            Vec3 first = stand(level, target.getX(), target.getY(), target.getZ());
            if (first != null) {
                chosen.add(first);
            }
            for (int tries = 0; tries < 20 && chosen.size() < count; tries++) {
                double a = lich.getRandom().nextDouble() * Math.PI * 2;
                double r = 2.5 + lich.getRandom().nextDouble() * 5.0;
                Vec3 p = stand(level, target.getX() + Math.cos(a) * r, target.getY(), target.getZ() + Math.sin(a) * r);
                if (p != null && chosen.stream().noneMatch(o -> o.distanceTo(p) < radius * 1.8)) {
                    chosen.add(p);
                }
            }
            for (Vec3 p : chosen) {
                strikes.add(new Strike(p, radius, damage, windup));
                Telegraph.circle(level, p, radius, 0, Telegraph.WARN);
            }
            lich.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            stat("flare");
            if (chosen.isEmpty()) {
                end(20);
            }
            return;
        }
        if (strikes.isEmpty()) {
            end((int) n(phase == SKULL ? "skull_cooldown" : "flare_cooldown", phase == SKULL ? 90 : 90));
        }
    }

    private void tickStrikes(ServerLevel level) {
        for (int i = strikes.size() - 1; i >= 0; i--) {
            Strike s = strikes.get(i);
            s.left--;
            if (s.left > 0) {
                if (s.left % 3 == 0) {
                    Telegraph.circle(level, s.pos, s.radius, 1.0 - (double) s.left / s.total, Telegraph.WARN);
                }
            } else {
                Telegraph.burst(level, s.pos, s.radius, Telegraph.WARN);
                level.playSound(null, s.pos.x, s.pos.y, s.pos.z, SoundEvents.WITHER_SHOOT, SoundSource.HOSTILE, 0.5f, 1.4f);
                hitPlayers(level, p -> {
                    double dx = p.getX() - s.pos.x;
                    double dz = p.getZ() - s.pos.z;
                    return dx * dx + dz * dz <= s.radius * s.radius && Math.abs(p.getY() - s.pos.y) < 3.0;
                }, s.damage);
                strikes.remove(i);
            }
        }
    }

    private void hitPlayers(ServerLevel level, java.util.function.Predicate<ServerPlayer> inside, float damage) {
        for (ServerPlayer p : level.players()) {
            if (p.isAlive() && !p.isSpectator() && inside.test(p)) {
                p.hurtServer(level, lich.damageSources().indirectMagic(lich, lich), damage);
                stat("hit");
            }
        }
    }

    // ---------------------------------------------------------------- phase 2: four-point jumps

    private void runJump(ServerLevel level, LivingEntity target) {
        int mark = (int) n("teleport_mark", 25);
        if (t == 0) {
            double radius = n("teleport_radius", 8.0);
            Vec3 c = target.position();
            for (int i = 0; i < 4; i++) {
                points[i] = stand(level, c.x + DX[i] * radius, c.y, c.z + DZ[i] * radius);
                if (points[i] != null && outsideHome(points[i])) {
                    points[i] = null;
                }
            }
            List<Integer> ok = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                if (points[i] != null) {
                    ok.add(i);
                }
            }
            if (ok.isEmpty()) {
                end(30);
                return;
            }
            List<Integer> pool = new ArrayList<>(ok);
            if (pool.size() > 1) {
                pool.remove((Integer) lastPoint);
            }
            jumpIdx = pool.get(lich.getRandom().nextInt(pool.size()));
            lastPoint = jumpIdx;
            cloneIdx.clear();
            int clones = (int) n("clone_count", 2);
            for (int i : ok) {
                if (i != jumpIdx && cloneIdx.size() < clones) {
                    cloneIdx.add(i);
                }
            }
            level.playSound(null, lich.getX(), lich.getY(), lich.getZ(), TFSounds.LICH_TELEPORT.get(), SoundSource.HOSTILE, 0.8f, 0.6f);
        }
        if (t < mark) {
            if (t % 2 == 0) {
                double progress = (double) t / mark;
                Telegraph.circle(level, points[jumpIdx], 1.2, progress, Telegraph.RUNE);
                for (int i : cloneIdx) {
                    Telegraph.circle(level, points[i], 1.2, progress, Telegraph.RUNE);
                }
            }
            return;
        }
        lich.lichTeleportParticles(false);
        lich.setTeleportInvisibility(12);
        Vec3 p = points[jumpIdx];
        lich.snapTo(p.x, p.y, p.z, lich.getYRot(), lich.getXRot());
        anchor = p;
        List<Lich> existing = new ArrayList<>(lich.getAllClones());
        for (int k = 0; k < cloneIdx.size(); k++) {
            Vec3 cp = points[cloneIdx.get(k)];
            Lich clone;
            if (k < existing.size()) {
                clone = existing.get(k);
            } else {
                clone = new Lich(level, lich);
                level.addFreshEntity(clone);
                lich.addClone(clone.getUUID());
            }
            clone.snapTo(cp.x, cp.y, cp.z, clone.getYRot(), clone.getXRot());
            clone.setTarget(target);
            clone.setTeleportInvisibility(12);
        }
        stat("jump");
        if (!cloneIdx.isEmpty()) {
            STATS.merge("clones", lich.countMyClones(), Math::max);
        }
        begin(Act.VOLLEY);
        t = -1; // runAct adds one, the volley starts at 0
        lastWasVolley = true;
    }

    // ---------------------------------------------------------------- phase 3: helpers and storm

    private int helperCount(ServerLevel level) {
        return level.getEntitiesOfClass(Mob.class, lich.getBoundingBox().inflate(48),
                m -> m.isAlive() && m.entityTags().contains(LichRework.TAG_HELPER)).size();
    }

    private void runHelpers(ServerLevel level) {
        int windup = (int) n("helper_windup", 30);
        if (t == 0) {
            spots.clear();
            for (int tries = 0; tries < 20 && spots.size() < 2; tries++) {
                double a = lich.getRandom().nextDouble() * Math.PI * 2;
                double r = 4 + lich.getRandom().nextDouble() * 3;
                Vec3 p = stand(level, lich.getX() + Math.cos(a) * r, lich.getY(), lich.getZ() + Math.sin(a) * r);
                if (p != null) {
                    spots.add(p);
                }
            }
            lich.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        }
        if (t < windup) {
            if (t % 3 == 0) {
                for (Vec3 p : spots) {
                    Telegraph.circle(level, p, 1.0, (double) t / windup, Telegraph.RUNE);
                }
            }
            return;
        }
        LivingEntity target = lich.getTarget();
        int cap = (int) n("helper_cap", 4);
        for (int i = 0; i < spots.size(); i++) {
            if (helperCount(level) >= cap) {
                break;
            }
            Vec3 p = spots.get(i);
            Mob mob;
            if (i % 2 == 0) {
                mob = new LichMinion(level, lich);
            } else {
                mob = EntityType.SKELETON.create(level, EntitySpawnReason.MOB_SUMMONED);
            }
            if (mob == null) {
                continue;
            }
            mob.snapTo(p.x, p.y, p.z, lich.getRandom().nextFloat() * 360f, 0f);
            EventHooks.finalizeMobSpawn(mob, level, level.getCurrentDifficultyAt(BlockPos.containing(p)), EntitySpawnReason.MOB_SUMMONED, null);
            mob.addTag(LichRework.TAG_HELPER);
            level.addFreshEntity(mob);
            mob.setTarget(target);
            mob.spawnAnim();
            stat("helper");
        }
        helperCd = (int) n("helper_interval", 160);
        end(30);
    }

    private List<BlockPos> scanCandles(ServerLevel level) {
        BlockPos home = lich.getRestrictionPoint() == null ? lich.blockPosition() : lich.getRestrictionPoint().pos();
        int max = (int) n("storm_candles", 10);
        List<BlockPos> found = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(home.offset(-16, -2, -16), home.offset(16, 12, 16))) {
            BlockState st = level.getBlockState(pos);
            if (st.getBlock() instanceof AbstractCandleBlock || st.getBlock() instanceof LightableBlock) {
                found.add(pos.immutable());
                if (found.size() >= max) {
                    break;
                }
            }
        }
        return found;
    }

    private void runStorm(ServerLevel level) {
        int pull = (int) n("storm_pull", 50);
        int windup = warn(n("storm_windup", 50), n("storm_damage", 8.0));
        int gap = (int) n("storm_gap", 15);
        int waves = (int) n("storm_waves", 3);
        double rIn = 2.0;
        double rOut = n("storm_radius", 14.0);
        if (t == 0) {
            stormCenter = lich.position();
            candles = scanCandles(level);
            lich.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            stat("storm");
        }
        if (t < pull) {
            lich.setAttackCooldown(pull - t);
            if (t % 3 == 0) {
                Vec3 to = lich.getEyePosition();
                for (BlockPos c : candles) {
                    Vec3 from = new Vec3(c.getX() + 0.5, c.getY() + 0.7, c.getZ() + 0.5);
                    Vec3 d = to.subtract(from).normalize();
                    level.sendParticles(ParticleTypes.SOUL, from.x, from.y, from.z, 0, d.x, d.y, d.z, 0.25);
                }
                Telegraph.circle(level, lich.position(), 2.0, (double) t / pull, Telegraph.RUNE);
            }
            return;
        }
        int wt = t - pull;
        int wave = wt / (windup + gap);
        int local = wt % (windup + gap);
        if (wave >= waves) {
            stormCd = (int) n("storm_cooldown", 220);
            end(40);
            return;
        }
        if (local == 0) {
            pickSectors();
        }
        double step = Math.PI / 4;
        if (local < windup) {
            if (local % 3 == 0) {
                for (int i = 0; i < 8; i++) {
                    if (marked[i]) {
                        Telegraph.sector(level, stormCenter, i * step, (i + 1) * step, rIn, rOut, Telegraph.WARN);
                    } else {
                        Telegraph.sector(level, stormCenter, i * step, (i + 1) * step, rIn, rOut, Telegraph.SAFE);
                    }
                }
            }
        } else if (local == windup) {
            level.playSound(null, stormCenter.x, stormCenter.y, stormCenter.z, SoundEvents.WITHER_SHOOT, SoundSource.HOSTILE, 0.8f, 0.8f);
            float damage = (float) n("storm_damage", 8.0);
            for (int i = 0; i < 8; i++) {
                if (marked[i]) {
                    double mid = (i + 0.5) * step;
                    for (int k = 0; k < 12; k++) {
                        double a = mid + (lich.getRandom().nextDouble() - 0.5) * step;
                        double r = rIn + lich.getRandom().nextDouble() * (rOut - rIn);
                        level.sendParticles(ParticleTypes.SOUL, stormCenter.x + Math.cos(a) * r, stormCenter.y + 0.3,
                                stormCenter.z + Math.sin(a) * r, 1, 0.1, 0.4, 0.1, 0.02);
                    }
                }
            }
            hitPlayers(level, p -> {
                double dx = p.getX() - stormCenter.x;
                double dz = p.getZ() - stormCenter.z;
                double dist = Math.sqrt(dx * dx + dz * dz);
                if (dist < rIn || dist > rOut || Math.abs(p.getY() - stormCenter.y) > 4.0) {
                    return false;
                }
                double ang = Math.atan2(dz, dx);
                if (ang < 0) {
                    ang += Math.PI * 2;
                }
                return marked[Math.min(7, (int) (ang / step))];
            }, damage);
        }
    }

    /** Five of eight sectors strike. Two neighbouring sectors plus one more are always safe. */
    private void pickSectors() {
        java.util.Arrays.fill(marked, true);
        int s = lich.getRandom().nextInt(8);
        marked[s] = false;
        marked[(s + 1) % 8] = false;
        int extra = (s + 3 + lich.getRandom().nextInt(4)) % 8;
        marked[extra] = false;
    }

    // ---------------------------------------------------------------- Expert: skull and phylactery

    private void runRise(ServerLevel level) {
        int rise = (int) n("rise_ticks", 60);
        double hover = n("skull_hover", 3.0);
        if (t == 0) {
            lich.addTag(LichRework.TAG_UNTOUCHABLE);
            lich.setNoGravity(true);
            riseY = lich.getY();
            strikes.clear();
            lich.despawnClones();
            Telegraph.phase(level, lich);
            level.playSound(null, lich.getX(), lich.getY(), lich.getZ(), TFSounds.SHIELD_BREAK.get(), SoundSource.HOSTILE, 1.5f, 0.5f);
        }
        if (t < rise) {
            lich.snapTo(lich.getX(), riseY + hover * Mth.sin((float) (t / (double) rise * Math.PI / 2)), lich.getZ());
            lich.setDeltaMovement(Vec3.ZERO);
            return;
        }
        if (!spawnPhylactery(level)) {
            lich.removeTag(LichRework.TAG_UNTOUCHABLE);
            lich.setNoGravity(false);
            end(40);
            return;
        }
        lich.addTag(LichRework.TAG_SKULL);
        phase = SKULL;
        act = Act.NONE;
        cd = 40;
        stat("skull");
    }

    private boolean spawnPhylactery(ServerLevel level) {
        double dist = n("phylactery_distance", 7.0);
        Vec3 spot = null;
        int start = lich.getRandom().nextInt(8);
        for (int i = 0; i < 8 && spot == null; i++) {
            double a = (start + i) * Math.PI / 4;
            spot = stand(level, lich.getX() + Math.cos(a) * dist, riseY, lich.getZ() + Math.sin(a) * dist);
        }
        if (spot == null) {
            spot = stand(level, lich.getX(), riseY, lich.getZ());
        }
        if (spot == null) {
            spot = new Vec3(lich.getX(), riseY, lich.getZ());
        }
        EndCrystal crystal = new EndCrystal(level, spot.x, spot.y + 0.5, spot.z);
        crystal.setShowBottom(false);
        crystal.setBeamTarget(lich.blockPosition());
        crystal.addTag(LichRework.TAG_PHYLACTERY);
        crystal.getPersistentData().putString(CRYSTAL_OWNER, lich.getUUID().toString());
        if (!level.addFreshEntity(crystal)) {
            return false;
        }
        rememberCrystal(crystal);
        level.playSound(null, spot.x, spot.y, spot.z, TFSounds.SHIELD_ADD.get(), SoundSource.HOSTILE, 1.5f, 0.6f);
        return true;
    }

    private void rememberCrystal(EndCrystal crystal) {
        crystalId = crystal.getUUID();
        lich.getPersistentData().putString(CRYSTAL_ID, crystalId.toString());
        lich.getPersistentData().putLong(CRYSTAL_POS, crystal.blockPosition().asLong());
    }

    private EndCrystal findCrystal(ServerLevel level) {
        if (crystalId == null) {
            String saved = lich.getPersistentData().getStringOr(CRYSTAL_ID, "");
            if (!saved.isEmpty()) {
                crystalId = UUID.fromString(saved);
            }
        }
        if (crystalId != null) {
            return level.getEntity(crystalId) instanceof EndCrystal crystal && !crystal.isRemoved() ? crystal : null;
        }
        String owner = lich.getUUID().toString();
        for (EndCrystal crystal : level.getEntitiesOfClass(EndCrystal.class, lich.getBoundingBox().inflate(40),
                e -> !e.isRemoved() && e.entityTags().contains(LichRework.TAG_PHYLACTERY))) {
            String claimedBy = crystal.getPersistentData().getStringOr(CRYSTAL_OWNER, "");
            if (owner.equals(claimedBy) || claimedBy.isEmpty() && lich.blockPosition().equals(crystal.getBeamTarget())) {
                crystal.getPersistentData().putString(CRYSTAL_OWNER, owner);
                rememberCrystal(crystal);
                return crystal;
            }
        }
        return null;
    }

    private void tickSkull(ServerLevel level, LivingEntity target) {
        lich.setNoGravity(true);
        lich.setDeltaMovement(Vec3.ZERO);
        lich.getNavigation().stop();
        EndCrystal crystal = findCrystal(level);
        if (crystal == null) {
            if (lich.getPersistentData().contains(CRYSTAL_POS)
                    && !level.hasChunkAt(BlockPos.of(lich.getPersistentData().getLongOr(CRYSTAL_POS, 0L)))) {
                crystalMissingTicks = 0;
                return;
            }
            if (++crystalMissingTicks >= 20) {
                endSkull(level);
            }
            return;
        }
        crystalMissingTicks = 0;
        if (target != null) {
            lich.getLookControl().setLookAt(target, 30, 30);
        }
        if (lich.tickCount % 20 == 0) {
            crystal.setBeamTarget(lich.blockPosition());
            lich.heal((float) n("phylactery_heal", 2.0));
            Telegraph.circle(level, crystal.position().add(0, -0.4, 0), 1.0, 0.5, Telegraph.RUNE);
        }
        tickStrikes(level);
        if (target == null) {
            return;
        }
        if (act == Act.NONE) {
            if (cd > 0) {
                cd--;
            } else {
                choose(level, target);
            }
        } else {
            runAct(level, target);
        }
    }

    private void endSkull(ServerLevel level) {
        lich.removeTag(LichRework.TAG_SKULL);
        lich.removeTag(LichRework.TAG_UNTOUCHABLE);
        lich.setNoGravity(false);
        lich.setTeleportInvisibility(0);
        strikes.clear();
        stat("phylactery_broken");
        lich.kill(level);
    }

    // ---------------------------------------------------------------- floor search

    /** Standing spot at or near the given height: solid below, two clear blocks above. Null if none. */
    public static Vec3 stand(ServerLevel level, double x, double y, double z) {
        int bx = Mth.floor(x);
        int bz = Mth.floor(z);
        int top = Mth.floor(y) + 3;
        for (int by = top; by > top - 12; by--) {
            BlockPos feet = new BlockPos(bx, by, bz);
            if (!level.getBlockState(feet.below()).getCollisionShape(level, feet.below()).isEmpty()
                    && level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                    && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()) {
                return new Vec3(bx + 0.5, by, bz + 0.5);
            }
        }
        return null;
    }
}
