package dev.twilightreckoning.boss.alphayeti;

import dev.twilightreckoning.boss.BossTuning;
import dev.twilightreckoning.boss.Telegraph;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import twilightforest.entity.boss.AlphaYeti;

/**
 * The reworked Alpha Yeti. Every damaging move is marked on the floor first, and the mark is the hit area: a player
 * whose body touches the mark (centre within the marked radius plus "hit_margin", half a player's width) is hit.
 * Phase 1: claw swipes with a marked arc, ice bombs that land on marked circles, a slam whose ring rolls out along
 * the floor (jump it), and a rampage charge down a marked lane that leaves it tired after a wall hit. Phase 2
 * (two thirds health): icicles fall from the ceiling onto marked circles. Phase 3 (one third): an avalanche rolls
 * across the cave in a marked band with one marked gap to stand in. Expert (tuning "expert_mode"): at low health it
 * roars (untouchable while it does), then a whiteout marks an icicle under the player every few seconds for the rest
 * of the fight and its specials come faster.
 */
public final class AlphaYetiFightGoal extends Goal {
    /** Counters for the headless check. */
    public static final Map<String, Integer> STATS = new ConcurrentHashMap<>();
    /** Health players lost from this goal's own hits, summed (headless check compares it to the real loss). */
    public static volatile double markedLoss;
    /** Last avalanche: a point on the gap's centre line and the travel direction (headless check). */
    public static volatile Vec3 gapBase;
    public static volatile Vec3 gapDir;

    private enum Act { NONE, SWIPE, BOMB, SLAM_WARN, SLAM_WAVE, CHARGE_WARN, CHARGE, TIRED, RECOVER, ICICLES, AVALANCHE_WARN, AVALANCHE, ROAR }

    /** A marked circle that something lands on when its count runs out. */
    private static final class Drop {
        final Vec3 pos;
        final double radius;
        final int warn;
        final double damage;
        final String key;
        final boolean bomb;
        int left;

        Drop(Vec3 pos, double radius, int warn, double damage, String key, boolean bomb) {
            this.pos = pos;
            this.radius = radius;
            this.warn = warn;
            this.left = warn;
            this.damage = damage;
            this.key = key;
            this.bomb = bomb;
        }
    }

    private final AlphaYeti boss;
    private Act act = Act.NONE;
    private Act lastAttack = Act.NONE;
    private int t;
    private int cd = 60;
    private int swipeCd;
    private int swing;
    private int whiteoutTimer;
    private boolean whiteout;
    private boolean phase2;
    private boolean phase3;
    private final Set<UUID> hitThisAct = new HashSet<>();
    private final List<Drop> drops = new ArrayList<>();
    private Vec3 dir = Vec3.ZERO;
    private Vec3 origin = Vec3.ZERO;
    private double groundY;
    private double front;
    private double gapOffset;
    private int chargeTicks;

    public AlphaYetiFightGoal(AlphaYeti boss) {
        this.boss = boss;
        whiteout = boss.entityTags().contains(AlphaYetiRework.TAG_WHITEOUT);
        // Active goals are not restored across saves. Clear the protection and the tired state from a saved fight.
        boss.removeTag(AlphaYetiRework.TAG_UNTOUCHABLE);
        // No JUMP: Twilight Forest's FloatGoal holds it at priority 0 and would stop the fight in deep water.
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    private static double n(String key, double fallback) {
        return BossTuning.num(AlphaYetiRework.NAME, key, fallback);
    }

    /** A damaging wind-up from tuning, never shorter than the shared minimum (longer minimum for big hits). */
    private static int warnTicks(String key, double fallback, double damage) {
        return Telegraph.windup(AlphaYetiRework.NAME, n(key, fallback), damage);
    }

    private static void stat(String key) {
        STATS.merge(key, 1, Integer::sum);
    }

    @Override
    public boolean canUse() {
        return boss.getTarget() != null || act != Act.NONE || !drops.isEmpty();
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
        if (boss.isTired() && act != Act.TIRED) {
            boss.setTired(false);
        }
    }

    @Override
    public void stop() {
        boss.removeTag(AlphaYetiRework.TAG_UNTOUCHABLE);
        if (boss.isTired()) {
            boss.setTired(false);
        }
        act = Act.NONE;
        drops.clear();
    }

    private boolean expert(ServerLevel level) {
        String mode = BossTuning.text(AlphaYetiRework.NAME, "expert_mode", "hard");
        return mode.equals("always") || (mode.equals("hard") && level.getDifficulty() == Difficulty.HARD);
    }

    private float healthFrac() {
        return boss.getHealth() / boss.getMaxHealth();
    }

    private double margin() {
        return n("hit_margin", 0.3);
    }

    private void begin(Act a) {
        act = a;
        t = 0;
        hitThisAct.clear();
    }

    private void end() {
        act = Act.NONE;
        cd = (int) (n("cooldown", 70) * (whiteout ? n("whiteout_cooldown", 0.7) : 1.0));
    }

    private void face(Vec3 d) {
        boss.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
        boss.setYBodyRot(boss.getYRot());
        boss.setYHeadRot(boss.getYRot());
    }

    private void hold() {
        boss.getNavigation().stop();
        boss.setDeltaMovement(0, boss.getDeltaMovement().y, 0);
    }

    private Vec3 flatTo(LivingEntity e) {
        Vec3 d = e.position().subtract(boss.position());
        Vec3 f = new Vec3(d.x, 0, d.z);
        return f.lengthSqr() < 1.0e-6 ? Vec3.directionFromRotation(0, boss.getYRot()) : f.normalize();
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

    private void hurt(ServerLevel level, LivingEntity p, double damage, Vec3 from, String key) {
        float before = p.getHealth() + p.getAbsorptionAmount();
        p.hurtServer(level, boss.damageSources().mobAttack(boss), (float) damage);
        float lost = before - (p.getHealth() + p.getAbsorptionAmount());
        stat(key);
        if (lost > 0) {
            markedLoss += lost;
            stat(key + "_dmg");
        }
        if (from != null) {
            Vec3 push = new Vec3(p.getX() - from.x, 0, p.getZ() - from.z);
            if (push.lengthSqr() > 1.0e-4) {
                push = push.normalize();
                p.knockback(0.8, -push.x, -push.z);
            }
        }
    }

    private static double flatDist(LivingEntity p, Vec3 c) {
        double dx = p.getX() - c.x;
        double dz = p.getZ() - c.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    @Override
    public void tick() {
        if (!(boss.level() instanceof ServerLevel level)) {
            return;
        }
        LivingEntity target = boss.getTarget();
        if (swipeCd > 0) {
            swipeCd--;
        }
        if (!phase2 && healthFrac() <= n("phase2_health", 0.66)) {
            phase2 = true;
            Telegraph.phase(level, boss);
            stat("phase2");
        }
        if (!phase3 && healthFrac() <= n("phase3_health", 0.33)) {
            phase3 = true;
            Telegraph.phase(level, boss);
            stat("phase3");
        }
        tickDrops(level);
        tickWhiteout(level, target);
        if (act == Act.NONE) {
            if (target != null) {
                tickApproach(level, target);
            }
            return;
        }
        t++;
        switch (act) {
            case SWIPE -> tickSwipe(level);
            case BOMB -> tickBomb(level, target);
            case SLAM_WARN -> tickSlamWarn(level);
            case SLAM_WAVE -> tickSlamWave(level);
            case CHARGE_WARN -> tickChargeWarn(level);
            case CHARGE -> tickCharge(level);
            case TIRED -> tickTired(level);
            case RECOVER -> tickRecover();
            case ICICLES -> tickIcicles(level, target);
            case AVALANCHE_WARN -> tickAvalancheWarn(level);
            case AVALANCHE -> tickAvalanche(level);
            case ROAR -> tickRoar(level);
            default -> end();
        }
    }

    // ---------------------------------------------------------------- approach and choosing

    private double swipeReach() {
        return boss.getBbWidth() / 2.0 + n("swipe_reach", 2.6);
    }

    private void tickApproach(ServerLevel level, LivingEntity target) {
        boss.getLookControl().setLookAt(target, 30, 30);
        if (!whiteout && expert(level) && healthFrac() <= n("expert_health", 0.25)) {
            hold();
            groundY = boss.getY();
            begin(Act.ROAR);
            stat("start_roar");
            return;
        }
        double reach = swipeReach();
        if (boss.distanceToSqr(target) > (reach - 0.8) * (reach - 0.8)) {
            boss.getNavigation().moveTo(target, n("walk_speed", 1.0));
        } else {
            boss.getNavigation().stop();
        }
        if (cd > 0) {
            cd--;
        }
        if (cd > 0 && swipeCd <= 0 && boss.distanceToSqr(target) <= reach * reach) {
            hold();
            swing = 0;
            dir = flatTo(target);
            groundY = boss.getY();
            begin(Act.SWIPE);
            stat("start_swipe");
            return;
        }
        if (cd <= 0) {
            hold();
            choose(level, target);
        }
    }

    private void choose(ServerLevel level, LivingEntity target) {
        List<Act> pool = new ArrayList<>();
        pool.add(Act.BOMB);
        pool.add(Act.SLAM_WARN);
        pool.add(Act.CHARGE_WARN);
        if (phase2) {
            pool.add(Act.ICICLES);
        }
        if (phase3) {
            pool.add(Act.AVALANCHE_WARN);
            // The avalanche is the phase 3 headline; weight it double.
            pool.add(Act.AVALANCHE_WARN);
        }
        if (pool.size() > 1) {
            pool.removeIf(a -> a == lastAttack);
        }
        Act pick = pool.get(level.getRandom().nextInt(pool.size()));
        lastAttack = pick;
        groundY = boss.getY();
        dir = flatTo(target);
        origin = boss.position();
        face(dir);
        begin(pick);
        stat("start_" + pick.name().toLowerCase());
    }

    // ---------------------------------------------------------------- marked drops (ice bombs, icicles, whiteout)

    private void addDrop(Vec3 pos, double radius, int warn, double damage, String key, boolean bomb) {
        // The mark sits on the boss's own floor; the yeti cave floor is flat.
        drops.add(new Drop(pos, radius, warn, damage, key, bomb));
        stat(key.replace("_hit", "_marked"));
    }

    private void tickDrops(ServerLevel level) {
        Iterator<Drop> it = drops.iterator();
        while (it.hasNext()) {
            Drop d = it.next();
            d.left--;
            double progress = 1.0 - (double) d.left / d.warn;
            if (d.left % 2 == 0) {
                Telegraph.circle(level, d.pos, d.radius, progress, Telegraph.WARN);
            }
            if (d.bomb) {
                if (d.left == d.warn - 1) {
                    Telegraph.line(level, boss.position().add(0, boss.getBbHeight() * 0.7, 0), d.pos.add(0, 0.3, 0), Telegraph.WARN);
                }
            } else if (d.left % 4 == 0) {
                // Loose snow trickling from above the mark.
                level.sendParticles(ParticleTypes.SNOWFLAKE, d.pos.x, d.pos.y + 4, d.pos.z, 3, d.radius * 0.4, 1.0, d.radius * 0.4, 0.01);
            }
            if (d.left > 0) {
                continue;
            }
            it.remove();
            level.playSound(null, d.pos.x, d.pos.y, d.pos.z, d.bomb ? SoundEvents.GLASS_BREAK : SoundEvents.POWDER_SNOW_BREAK, SoundSource.HOSTILE, 1.0f, d.bomb ? 0.8f : 0.6f);
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState()), d.pos.x, d.pos.y + 0.3, d.pos.z, 24, d.radius * 0.5, 0.3, d.radius * 0.5, 0.15);
            level.sendParticles(ParticleTypes.ITEM_SNOWBALL, d.pos.x, d.pos.y + 0.5, d.pos.z, 12, d.radius * 0.5, 0.3, d.radius * 0.5, 0.1);
            for (LivingEntity p : victims(level)) {
                double lift = p.getY() - d.pos.y;
                if (flatDist(p, d.pos) <= d.radius + margin() && lift > -1.5 && lift < 3.0) {
                    hurt(level, p, d.damage, d.pos, d.key);
                    if (d.bomb) {
                        p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, (int) n("bomb_slow_ticks", 60), 1), boss);
                    }
                }
            }
        }
    }

    private Vec3 scatter(ServerLevel level, LivingEntity target, double spread) {
        double a = level.getRandom().nextDouble() * Math.PI * 2;
        double r = Math.sqrt(level.getRandom().nextDouble()) * spread;
        return new Vec3(target.getX() + Math.cos(a) * r, groundY, target.getZ() + Math.sin(a) * r);
    }

    // ---------------------------------------------------------------- claw swipe

    private void tickSwipe(ServerLevel level) {
        int warn = warnTicks("swipe_windup", 24, n("swipe_damage", 7));
        double reach = swipeReach();
        double half = Math.toRadians(n("swipe_arc_degrees", 120) / 2);
        double a = Math.atan2(dir.z, dir.x);
        hold();
        face(dir);
        if (t == 1) {
            level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.POLAR_BEAR_WARNING, SoundSource.HOSTILE, 1.0f, 0.6f);
        }
        if (t % 3 == 1) {
            Telegraph.sector(level, new Vec3(boss.getX(), groundY, boss.getZ()), a - half, a + half, 0.5, reach, Telegraph.WARN);
        }
        if (t < warn) {
            return;
        }
        level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1.0f, 0.5f);
        level.sendParticles(ParticleTypes.SWEEP_ATTACK, boss.getX() + dir.x * 2.5, boss.getY() + 1.5, boss.getZ() + dir.z * 2.5, 1, 0, 0, 0, 0);
        boss.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        for (LivingEntity p : victims(level)) {
            double dx = p.getX() - boss.getX();
            double dz = p.getZ() - boss.getZ();
            double dist = Math.sqrt(dx * dx + dz * dz);
            double off = Math.abs(Math.atan2(Math.sin(Math.atan2(dz, dx) - a), Math.cos(Math.atan2(dz, dx) - a)));
            if (dist <= reach + margin() && off <= half && Math.abs(p.getY() - groundY) < 3.0) {
                hurt(level, p, n("swipe_damage", 7), boss.position(), "swipe_hit");
            }
        }
        swing++;
        stat("swipe_swing");
        if (swing >= (int) n("swipe_swings", 2)) {
            swipeCd = (int) n("swipe_cooldown", 30);
            act = Act.NONE;
            cd = Math.max(cd, 10);
            return;
        }
        LivingEntity target = boss.getTarget();
        if (target != null) {
            dir = flatTo(target);
        }
        t = 0;
    }

    // ---------------------------------------------------------------- ice bombs

    private void tickBomb(ServerLevel level, LivingEntity target) {
        int count = (int) n("bomb_count", 3);
        int stagger = Math.max(1, (int) n("bomb_stagger", 6));
        hold();
        if (target != null) {
            dir = flatTo(target);
            face(dir);
        }
        if (t == 1) {
            level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.SNOW_BREAK, SoundSource.HOSTILE, 1.2f, 0.6f);
        }
        if (target != null && t % stagger == 1 && t / stagger < count) {
            boss.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            // The first bomb lands on the player, the rest scatter around them.
            Vec3 at = t == 1 ? new Vec3(target.getX(), groundY, target.getZ()) : scatter(level, target, n("bomb_spread", 4));
            addDrop(at, n("bomb_radius", 2.0), warnTicks("bomb_windup", 38, n("bomb_damage", 6)), n("bomb_damage", 6), "bomb_hit", true);
        }
        if (t >= stagger * count + 10) {
            begin(Act.RECOVER);
        }
    }

    // ---------------------------------------------------------------- slam ring (jump it)

    private void tickSlamWarn(ServerLevel level) {
        int warn = warnTicks("slam_windup", 35, n("slam_damage", 8));
        double r = n("slam_radius", 7);
        hold();
        if (t == 1) {
            level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.0f, 0.6f);
        }
        if (t % 2 == 0) {
            Telegraph.circle(level, new Vec3(boss.getX(), groundY, boss.getZ()), r, (double) t / warn, Telegraph.WARN);
        }
        if (t >= warn) {
            level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.HOSTILE, 1.2f, 0.5f);
            origin = boss.position();
            front = boss.getBbWidth() / 2.0;
            begin(Act.SLAM_WAVE);
            stat("slam");
        }
    }

    private void tickSlamWave(ServerLevel level) {
        double r = n("slam_radius", 7);
        double prev = front;
        front = Math.min(r, front + n("slam_wave_speed", 0.5));
        Vec3 c = new Vec3(origin.x, groundY, origin.z);
        Telegraph.circle(level, c, front, 0, Telegraph.WARN);
        int k = Math.max(8, (int) (front * 4));
        for (int i = 0; i < k; i++) {
            double a = Math.PI * 2 * i / k;
            level.sendParticles(ParticleTypes.ITEM_SNOWBALL, c.x + Math.cos(a) * front, groundY + 0.2, c.z + Math.sin(a) * front, 1, 0, 0.05, 0, 0.02);
        }
        for (LivingEntity p : victims(level)) {
            if (hitThisAct.contains(p.getUUID())) {
                continue;
            }
            double d = flatDist(p, c);
            double lift = p.getY() - groundY;
            if (d >= prev - margin() && d <= front + margin() && lift > -1.5) {
                if (lift < n("slam_clear_height", 0.6)) {
                    hitThisAct.add(p.getUUID());
                    hurt(level, p, n("slam_damage", 8), c, "slam_hit");
                    p.push(0, 0.4, 0);
                    p.hurtMarked = true;
                } else {
                    hitThisAct.add(p.getUUID());
                    stat("slam_jumped");
                }
            }
        }
        if (front >= r) {
            begin(Act.RECOVER);
        }
    }

    // ---------------------------------------------------------------- rampage charge

    private double halfWidth() {
        return boss.getBbWidth() / 2.0 + margin();
    }

    private void tickChargeWarn(ServerLevel level) {
        int warn = warnTicks("charge_windup", 38, n("charge_damage", 11));
        double len = n("charge_length", 16);
        hold();
        face(dir);
        if (t % 8 == 1) {
            level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.POLAR_BEAR_WARNING, SoundSource.HOSTILE, 1.2f, 0.5f);
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SNOW_BLOCK.defaultBlockState()), boss.getX(), groundY + 0.1, boss.getZ(), 10, 0.6, 0.1, 0.6, 0.1);
        }
        if (t % 3 == 0) {
            drawChargeLane(level, len);
        }
        if (t >= warn) {
            level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.2f, 0.8f);
            chargeTicks = (int) (len / n("charge_speed", 0.8));
            begin(Act.CHARGE);
            stat("charge_start");
        }
    }

    private void drawChargeLane(ServerLevel level, double len) {
        Vec3 start = new Vec3(origin.x, groundY + 0.1, origin.z);
        Telegraph.lane(level, start, start.add(dir.scale(len)), halfWidth(), Telegraph.WARN);
    }

    private void tickCharge(ServerLevel level) {
        double speed = n("charge_speed", 0.8);
        face(dir);
        // The lane stays marked while the charge runs down it.
        if (t % 3 == 0) {
            drawChargeLane(level, n("charge_length", 16));
        }
        boss.setDeltaMovement(dir.x * speed, boss.getDeltaMovement().y, dir.z * speed);
        boss.hurtMarked = true;
        if (t % 2 == 0) {
            level.sendParticles(ParticleTypes.SNOWFLAKE, boss.getX(), boss.getY() + 0.5, boss.getZ(), 6, 1.0, 0.5, 1.0, 0.05);
        }
        for (LivingEntity p : victims(level)) {
            if (!hitThisAct.contains(p.getUUID()) && boss.getBoundingBox().inflate(margin(), 0.2, margin()).intersects(p.getBoundingBox())) {
                hitThisAct.add(p.getUUID());
                hurt(level, p, n("charge_damage", 11), boss.position(), "charge_hit");
            }
        }
        boolean wall = boss.horizontalCollision && t > 3;
        double run = boss.position().subtract(origin).multiply(1, 0, 1).length();
        if (wall || t >= chargeTicks || run >= n("charge_length", 16)) {
            boss.setDeltaMovement(0, boss.getDeltaMovement().y, 0);
            if (wall) {
                level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 0.8f, 0.5f);
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState()), boss.getX() + dir.x * 2, boss.getY() + 2, boss.getZ() + dir.z * 2, 30, 0.8, 0.8, 0.8, 0.2);
                // TF's tired flag: the sweat particles show, and projectiles can hurt it while it lasts.
                boss.setTired(true);
                begin(Act.TIRED);
                stat("charge_wall");
            } else {
                begin(Act.RECOVER);
            }
            stat("charge_done");
        }
    }

    private void tickTired(ServerLevel level) {
        hold();
        if (t % 6 == 0) {
            level.sendParticles(ParticleTypes.CRIT, boss.getX(), boss.getEyeY() + 0.5, boss.getZ(), 5, 0.5, 0.2, 0.5, 0.05);
        }
        if (t >= (int) n("tired_ticks", 80)) {
            boss.setTired(false);
            stat("tired_done");
            end();
        }
    }

    private void tickRecover() {
        hold();
        if (t >= (int) n("recover_ticks", 20)) {
            end();
        }
    }

    // ---------------------------------------------------------------- phase 2: icicle fall

    private void tickIcicles(ServerLevel level, LivingEntity target) {
        int count = (int) n("icicle_count", 6);
        int stagger = Math.max(1, (int) n("icicle_stagger", 5));
        hold();
        if (t == 1) {
            level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.4f, 0.4f);
            boss.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            level.sendParticles(ParticleTypes.SNOWFLAKE, boss.getX(), boss.getY() + 6, boss.getZ(), 40, 6, 1, 6, 0.02);
        }
        if (target != null && t % stagger == 1 && t / stagger < count) {
            Vec3 at = t == 1 ? new Vec3(target.getX(), groundY, target.getZ()) : scatter(level, target, n("icicle_spread", 7));
            addDrop(at, n("icicle_radius", 1.5), warnTicks("icicle_windup", 50, n("icicle_damage", 8)), n("icicle_damage", 8), "icicle_hit", false);
        }
        if (t >= stagger * count + 10) {
            begin(Act.RECOVER);
        }
    }

    // ---------------------------------------------------------------- phase 3: avalanche with a gap

    private Vec3 side() {
        return new Vec3(-dir.z, 0, dir.x);
    }

    private void tickAvalancheWarn(ServerLevel level) {
        int warn = warnTicks("avalanche_windup", 62, n("avalanche_damage", 10));
        double len = n("avalanche_length", 22);
        double hw = n("avalanche_width", 14) / 2;
        double gap = n("avalanche_gap", 3.0);
        hold();
        face(dir);
        if (t == 1) {
            double room = Math.max(0, hw - gap / 2);
            gapOffset = (level.getRandom().nextDouble() * 2 - 1) * room;
            Vec3 base = new Vec3(origin.x, groundY, origin.z).add(side().scale(gapOffset));
            gapBase = base;
            gapDir = dir;
            level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.6f, 0.35f);
        }
        if (t % 3 == 0) {
            drawAvalanche(level, 0, len, hw, gap);
        }
        if (t % 5 == 0) {
            level.sendParticles(ParticleTypes.SNOWFLAKE, origin.x, groundY + 5, origin.z, 20, hw * 0.6, 1, hw * 0.6, 0.02);
        }
        if (t >= warn) {
            front = 0;
            begin(Act.AVALANCHE);
            stat("avalanche");
        }
    }

    /** The marked band from "from" to "len" along the path, with the safe gap lane in green. */
    private void drawAvalanche(ServerLevel level, double from, double len, double hw, double gap) {
        Vec3 s = side();
        Vec3 start = new Vec3(origin.x, groundY + 0.1, origin.z).add(dir.scale(from));
        Vec3 endPos = new Vec3(origin.x, groundY + 0.1, origin.z).add(dir.scale(len));
        len -= from;
        Telegraph.line(level, start.add(s.scale(hw)), endPos.add(s.scale(hw)), Telegraph.WARN);
        Telegraph.line(level, start.subtract(s.scale(hw)), endPos.subtract(s.scale(hw)), Telegraph.WARN);
        Telegraph.line(level, start.add(s.scale(hw)), start.subtract(s.scale(hw)), Telegraph.WARN);
        Telegraph.line(level, endPos.add(s.scale(hw)), endPos.subtract(s.scale(hw)), Telegraph.WARN);
        // The gap: a lane of safe green running the whole length.
        Vec3 g0 = start.add(s.scale(gapOffset - gap / 2));
        Vec3 g1 = start.add(s.scale(gapOffset + gap / 2));
        Telegraph.line(level, g0, g0.add(dir.scale(len)), Telegraph.SAFE);
        Telegraph.line(level, g1, g1.add(dir.scale(len)), Telegraph.SAFE);
    }

    private void tickAvalanche(ServerLevel level) {
        double len = n("avalanche_length", 22);
        double hw = n("avalanche_width", 14) / 2;
        double gap = n("avalanche_gap", 3.0);
        hold();
        double prev = front;
        front = Math.min(len, front + n("avalanche_speed", 0.6));
        Vec3 s = side();
        Vec3 c = new Vec3(origin.x, groundY, origin.z).add(dir.scale(front));
        // The part of the band not yet swept stays marked.
        if (t % 3 == 0 && front < len - 0.5) {
            drawAvalanche(level, front, len, hw, gap);
        }
        if (t % 2 == 0) {
            level.playSound(null, c.x, c.y, c.z, SoundEvents.POWDER_SNOW_BREAK, SoundSource.HOSTILE, 0.8f, 0.5f);
        }
        for (double l = -hw; l <= hw; l += 1.0) {
            if (Math.abs(l - gapOffset) < gap / 2) {
                continue;
            }
            Vec3 at = c.add(s.scale(l));
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SNOW_BLOCK.defaultBlockState()), at.x, groundY + 0.6, at.z, 3, 0.3, 0.6, 0.3, 0.05);
            level.sendParticles(ParticleTypes.SNOWFLAKE, at.x, groundY + 1.5, at.z, 1, 0.3, 0.8, 0.3, 0.02);
        }
        for (LivingEntity p : victims(level)) {
            if (hitThisAct.contains(p.getUUID())) {
                continue;
            }
            Vec3 rel = new Vec3(p.getX() - origin.x, 0, p.getZ() - origin.z);
            double along = rel.dot(dir);
            double lateral = rel.dot(s);
            double lift = p.getY() - groundY;
            if (along < prev - margin() || along > front + margin() || Math.abs(lateral) > hw + margin() || lift < -1.5 || lift > 3.5) {
                continue;
            }
            hitThisAct.add(p.getUUID());
            // Safe only with the whole body inside the gap.
            if (Math.abs(lateral - gapOffset) <= gap / 2 - margin()) {
                stat("avalanche_dodged");
            } else {
                hurt(level, p, n("avalanche_damage", 10), c.subtract(dir), "avalanche_hit");
                p.push(dir.x * 0.8, 0.3, dir.z * 0.8);
                p.hurtMarked = true;
            }
        }
        if (front >= len) {
            begin(Act.RECOVER);
        }
    }

    // ---------------------------------------------------------------- Expert: roar, then whiteout

    private void tickRoar(ServerLevel level) {
        int total = (int) n("roar_ticks", 40);
        hold();
        if (t == 1) {
            boss.addTag(AlphaYetiRework.TAG_UNTOUCHABLE);
            Telegraph.phase(level, boss);
            level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 2.0f, 0.3f);
        }
        if (t % 4 == 0) {
            Telegraph.circle(level, new Vec3(boss.getX(), groundY, boss.getZ()), 3.0, (double) t / total, Telegraph.RUNE);
            level.sendParticles(ParticleTypes.SNOWFLAKE, boss.getX(), boss.getY() + 4, boss.getZ(), 30, 8, 2, 8, 0.05);
        }
        if (t >= total) {
            boss.removeTag(AlphaYetiRework.TAG_UNTOUCHABLE);
            boss.addTag(AlphaYetiRework.TAG_WHITEOUT);
            whiteout = true;
            whiteoutTimer = 0;
            lastAttack = Act.NONE;
            stat("whiteout");
            act = Act.NONE;
            cd = 30;
        }
    }

    private void tickWhiteout(ServerLevel level, LivingEntity target) {
        if (!whiteout || target == null || act == Act.ROAR) {
            return;
        }
        if (++whiteoutTimer % Math.max(10, (int) n("whiteout_interval", 30)) == 0) {
            if (whiteoutTimer % 10 == 0) {
                level.sendParticles(ParticleTypes.SNOWFLAKE, target.getX(), target.getY() + 3, target.getZ(), 30, 6, 2, 6, 0.05);
            }
            addDrop(new Vec3(target.getX(), boss.getY(), target.getZ()), n("whiteout_radius", 1.5), warnTicks("whiteout_windup", 38, n("whiteout_damage", 6)),
                    n("whiteout_damage", 6), "whiteout_hit", false);
        }
    }
}
