package dev.twilightreckoning.boss.hydra;

import dev.twilightreckoning.boss.BossTuning;
import dev.twilightreckoning.boss.Telegraph;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import twilightforest.entity.boss.Hydra;
import twilightforest.entity.boss.HydraHeadContainer;

/**
 * The reworked Hydra. Phase 1: three heads, one job each (marked fire cone, bite lane, mortar circles). Phase 2
 * (half health or every head down): severed heads regrow unless their stump is burned with a fire hit, and two more
 * heads join. Phase 3: with every head gone for good the body fights alone (tail slam behind it, stomp in front,
 * a jumpable lava ring). Expert: regrown heads are tougher and quicker to return, and a last head rises at 10%.
 * Every hit area is marked on the floor before it lands; TF's own bite, fire and mortar damage is blocked.
 */
public final class HydraFightGoal extends Goal {
    /** Counters for the headless check. */
    public static final Map<String, Integer> STATS = new ConcurrentHashMap<>();

    private enum Job { FLAME, BITE, MORTAR }

    private enum BodyAct { NONE, RISE, TAIL, STOMP, RING }

    /** Reflection access to TF's head state machine (the state enum is package-private). */
    private static final class St {
        static final Object[] VALUES;
        static final Method SET_NEXT;
        static final Field CUR;
        static final Field NEXT;
        static final Field TX;
        static final Field TY;
        static final Field TZ;

        static {
            try {
                Class<?> state = Class.forName("twilightforest.entity.boss.HydraHeadContainer$State");
                VALUES = state.getEnumConstants();
                SET_NEXT = HydraHeadContainer.class.getMethod("setNextState", state);
                CUR = field("currentState");
                NEXT = field("nextState");
                TX = field("targetX");
                TY = field("targetY");
                TZ = field("targetZ");
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Hydra head state not found", e);
            }
        }

        private static Field field(String name) throws NoSuchFieldException {
            Field f = HydraHeadContainer.class.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        }

        static Object of(String name) {
            for (Object o : VALUES) {
                if (((Enum<?>) o).name().equals(name)) {
                    return o;
                }
            }
            throw new IllegalArgumentException(name);
        }

        static String cur(HydraHeadContainer h) {
            try {
                return ((Enum<?>) CUR.get(h)).name();
            } catch (IllegalAccessException e) {
                return "IDLE";
            }
        }

        static String next(HydraHeadContainer h) {
            try {
                Object o = NEXT.get(h);
                return o == null ? null : ((Enum<?>) o).name();
            } catch (IllegalAccessException e) {
                return null;
            }
        }

        /** Sets the state the head moves to when its current one runs out. */
        static void hold(HydraHeadContainer h, String name) {
            try {
                SET_NEXT.invoke(h, of(name));
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }

        /** Moves the head to a state on its next tick. */
        static void go(HydraHeadContainer h, String name) {
            hold(h, name);
            h.endCurrentAction();
        }

        static void aim(HydraHeadContainer h, Vec3 p) {
            try {
                TX.setDouble(h, p.x);
                TY.setDouble(h, p.y);
                TZ.setDouble(h, p.z);
            } catch (IllegalAccessException ignored) {
                // Aim is only the look of the breath; the marked cone is what hits.
            }
        }
    }

    /** Per-head bookkeeping. */
    private static final class H {
        final int i;
        Job job;
        int step;
        int t;
        int readyAt;
        int cycle;
        Vec3 apex = Vec3.ZERO;
        Vec3 aim = Vec3.ZERO;
        double ang;
        double len;
        Entity lock;
        final List<Vec3> spots = new ArrayList<>();
        int landed;
        final Set<UUID> hit = new HashSet<>();
        boolean wasAlive;
        Vec3 stump;
        int severedAt;
        int regrowAt = -1;
        boolean growing;
        int toughOnBorn;
        int taken;

        H(int i) {
            this.i = i;
        }

        boolean openStump() {
            return stump != null && regrowAt >= 0;
        }
    }

    private static final int MANAGED = 5;
    private static final int[] JOB_OF = {0, 1, 2, 0, 2};

    private final Hydra boss;
    private final H[] heads = new H[7];
    private boolean phase2;
    private boolean bodyPhase;
    private boolean lastRisen;
    private boolean initDone;
    private int globalReady;
    private LivingEntity lastTarget;
    private BodyAct bodyAct = BodyAct.NONE;
    private BodyAct lastBody = BodyAct.NONE;
    private int bodyStep;
    private int bodyT;
    private int bodyReady;
    private double bodyAng;
    private double ringR = -1;
    private float heldYaw;
    private final Set<UUID> bodyHit = new HashSet<>();
    /** Regrows started this fight, held against regrow_cap. */
    private int regrowsUsed;
    /** Set by onHurt when a hit was cut down by Twilight Forest's closed-mouth rule; the next tick tops up the head that took it. */
    private float pendingHeadMult = 1;
    private int pendingTick = -1;

    public HydraFightGoal(Hydra boss) {
        this.boss = boss;
        for (int i = 0; i < heads.length; i++) {
            heads[i] = new H(i);
        }
        phase2 = boss.entityTags().contains(HydraRework.TAG_PHASE2);
        bodyPhase = boss.entityTags().contains(HydraRework.TAG_BODY);
        lastRisen = boss.entityTags().contains(HydraRework.TAG_LAST);
    }

    private static double n(String key, double fallback) {
        return BossTuning.num(HydraRework.NAME, key, fallback);
    }

    private static int ni(String key, int fallback) {
        return BossTuning.integer(HydraRework.NAME, key, fallback);
    }

    /** A damaging wind-up from tuning, never shorter than the shared minimum (longer minimum for big hits). */
    private static int warnTicks(String key, int fallback, double damage) {
        return Telegraph.windup(HydraRework.NAME, ni(key, fallback), damage);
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

    /** Body ring radius for the headless check; -1 when no ring is moving. */
    public double ringRadius() {
        return ringR;
    }

    public boolean bodyPhase() {
        return bodyPhase;
    }

    private boolean expert(ServerLevel level) {
        String mode = BossTuning.text(HydraRework.NAME, "expert_mode", "hard");
        return mode.equals("always") || (mode.equals("hard") && level.getDifficulty() == Difficulty.HARD);
    }

    private float healthFrac() {
        // A hair over the true fraction, so a boss held at exactly a floor (36/360 as a float is above 0.1) still counts as there.
        return boss.getHealth() / boss.getMaxHealth() - 1.0e-4f;
    }

    private boolean managed(int i) {
        if (i == 0 && lastRisen) {
            return true;
        }
        if (bodyPhase) {
            return false;
        }
        return i < 3 || (phase2 && i < MANAGED);
    }

    private HydraHeadContainer hc(int i) {
        return boss.hc[i];
    }

    private Vec3 ground(int i) {
        Entity e = hc(i).headEntity;
        return new Vec3(e.getX(), boss.getY(), e.getZ());
    }

    private LivingEntity pickTarget() {
        LivingEntity t = boss.getTarget();
        if (t instanceof Player && t.isAlive()) {
            lastTarget = t;
            return t;
        }
        if (lastTarget != null && lastTarget.isAlive() && lastTarget.level() == boss.level() && lastTarget.distanceToSqr(boss) < 48 * 48) {
            return lastTarget;
        }
        lastTarget = null;
        return null;
    }

    /** Players that can be hit: everyone in the level plus the current player target. */
    private List<Player> victims(ServerLevel level) {
        List<Player> out = new ArrayList<>();
        for (Player p : level.players()) {
            if (!p.isSpectator() && !p.isCreative() && p.isAlive()) {
                out.add(p);
            }
        }
        if (lastTarget instanceof Player p && !out.contains(p) && p.level() == level && p.isAlive()) {
            out.add(p);
        }
        return out;
    }

    private void hurt(ServerLevel level, Player p, double damage, Vec3 push, int burnSeconds, String key) {
        p.hurtServer(level, boss.damageSources().mobAttack(boss), (float) damage);
        if (push != null && push.lengthSqr() > 1.0e-6) {
            Vec3 d = push.normalize();
            p.knockback(1.0, -d.x, -d.z);
        }
        if (burnSeconds > 0) {
            p.igniteForSeconds(burnSeconds);
        }
        stat(key);
    }

    private static double wrap(double a) {
        return Mth.wrapDegrees(Math.toDegrees(a)) * Math.PI / 180.0;
    }

    private static boolean inSector(Vec3 c, Vec3 p, double ang, double half, double rIn, double rOut) {
        double dx = p.x - c.x;
        double dz = p.z - c.z;
        double d = Math.sqrt(dx * dx + dz * dz);
        if (d < rIn || d > rOut) {
            return false;
        }
        return d < 0.5 || Math.abs(wrap(Math.atan2(dz, dx) - ang)) <= half;
    }

    private double facing() {
        double yaw = Math.toRadians(boss.getYRot());
        return Math.atan2(Math.cos(yaw), -Math.sin(yaw));
    }

    // ---------------------------------------------------------------- main tick

    @Override
    public void tick() {
        if (!(boss.level() instanceof ServerLevel level)) {
            return;
        }
        int now = boss.tickCount;
        LivingEntity target = pickTarget();
        boolean expert = expert(level);
        if (!initDone) {
            initDone = true;
            heldYaw = boss.getYRot();
            for (int i = 0; i < MANAGED; i++) {
                H h = heads[i];
                h.wasAlive = !hc(i).isDead();
                if (!h.wasAlive && managed(i)) {
                    h.stump = ground(i);
                    h.severedAt = now;
                    h.regrowAt = now + regrowTicks(expert);
                }
            }
        }
        for (int i = 0; i < 7; i++) {
            String cur = St.cur(hc(i));
            if (cur.equals("BITING") || cur.equals("MORTAR_SHOOTING")) {
                stat("tf_bad_state");
            }
        }
        topUpHeadDamage(now);
        tickHeads(level, now, expert);
        if (!phase2 && (healthFrac() <= n("phase2_health", 0.5) || allFirstHeadsDown())) {
            startPhase2(level, now, expert);
        }
        if (phase2 && !bodyPhase && noHeadLeft()) {
            startBody(level, now);
        }
        if (bodyPhase) {
            if (expert && !lastRisen && healthFrac() <= n("expert_health", 0.1)) {
                raiseLastHead(level);
            }
            holdYaw();
            tickBody(level, now, target);
        }
        startAttacks(level, now, target, expert);
    }

    private int regrowTicks(boolean expert) {
        return expert ? ni("expert_regrow_ticks", 450) : ni("regrow_ticks", 600);
    }

    /** regrow_cap is the number of heads that may grow back in one fight; below 0 means no cap. */
    private boolean regrowLeft() {
        int cap = ni("regrow_cap", 2);
        return cap < 0 || regrowsUsed < cap;
    }

    /**
     * Twilight Forest counts a closed-mouth hit on a head as an eighth, for the head and the body alike.
     * onHurt already scales the body's share up to closed_hit_share; this gives the head that was hit the same share.
     */
    private void topUpHeadDamage(int now) {
        boolean top = pendingTick >= 0 && now - pendingTick <= 1 && pendingHeadMult > 1;
        for (int i = 0; i < 7; i++) {
            HydraHeadContainer c = hc(i);
            int cur = c.getDamageTaken();
            int d = cur - heads[i].taken;
            if (top && d > 0 && !c.isDead()) {
                int extra = Math.round(d * (pendingHeadMult - 1));
                c.addDamage(extra);
                cur += extra;
                stat("head_topup");
            }
            heads[i].taken = cur;
        }
        if (now - pendingTick > 1) {
            pendingTick = -1;
        }
    }

    private boolean allFirstHeadsDown() {
        for (int i = 0; i < 3; i++) {
            if (!hc(i).isDead() || heads[i].growing) {
                return false;
            }
        }
        return true;
    }

    private boolean noHeadLeft() {
        for (int i = 0; i < MANAGED; i++) {
            H h = heads[i];
            if (!hc(i).isDead() || h.growing || h.openStump()) {
                return false;
            }
        }
        return true;
    }

    private void tickHeads(ServerLevel level, int now, boolean expert) {
        for (int i = 0; i < 7; i++) {
            HydraHeadContainer c = hc(i);
            H h = heads[i];
            boolean alive = !c.isDead();
            String cur = St.cur(c);
            if (h.growing && !cur.equals("DEAD")) {
                h.growing = false;
                if (h.toughOnBorn > 0) {
                    c.addDamage(-h.toughOnBorn);
                    stat("tough_head");
                }
                h.toughOnBorn = 0;
            }
            if (h.wasAlive && !alive) {
                severed(level, h, now, expert);
            }
            h.wasAlive = alive;
            if (cur.equals("DEAD") && !h.growing) {
                // TF would regrow heads on its own timer; this fight decides when heads come back.
                c.setRespawnCounter(-1);
            }
            if (h.openStump()) {
                if (now % 5 == 0) {
                    double prog = (now - h.severedAt) / (double) Math.max(1, h.regrowAt - h.severedAt);
                    Telegraph.circle(level, h.stump, 1.5, prog, Telegraph.RUNE);
                    level.sendParticles(ParticleTypes.SMOKE, h.stump.x, h.stump.y + 0.5, h.stump.z, 2, 0.4, 0.3, 0.4, 0.01);
                }
                if (now >= h.regrowAt && cur.equals("DEAD")) {
                    grow(level, h, expert ? (int) n("expert_regrow_toughness", 60) : 0);
                    stat("regrow");
                }
            }
            if (!alive) {
                h.step = 0;
                continue;
            }
            if (h.step == 0 && cur.equals("IDLE") && St.next(c) == null) {
                // Keeps TF from choosing its own attacks; the cooldown pose is the idle pose.
                St.hold(c, "ATTACK_COOLDOWN");
            }
            if (h.step != 0) {
                tickJob(level, h, now);
            }
        }
    }

    private void severed(ServerLevel level, H h, int now, boolean expert) {
        stat("severed");
        h.step = 0;
        h.stump = ground(h.i);
        h.severedAt = now;
        // Heads cut at or below no_regrow_below health stay down (0 turns this off).
        boolean low = healthFrac() <= n("no_regrow_below", 0.3);
        if (low) {
            stat("stay_down");
        }
        if (bodyPhase || low || (h.i == 0 && lastRisen) || h.i >= MANAGED || !regrowLeft()) {
            h.regrowAt = -1;
        } else {
            regrowsUsed++;
            h.regrowAt = now + regrowTicks(expert);
        }
        level.playSound(null, h.stump.x, h.stump.y, h.stump.z, SoundEvents.LAVA_POP, SoundSource.HOSTILE, 1.5f, 0.6f);
    }

    private void grow(ServerLevel level, H h, int tough) {
        hc(h.i).setRespawnCounter(1);
        h.growing = true;
        h.toughOnBorn = tough;
        h.stump = null;
        h.regrowAt = -1;
        h.readyAt = boss.tickCount + 80;
        Vec3 g = ground(h.i);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, g.x, g.y + 1, g.z, 12, 0.8, 0.6, 0.8, 0.02);
    }

    private void startPhase2(ServerLevel level, int now, boolean expert) {
        phase2 = true;
        boss.addTag(HydraRework.TAG_PHASE2);
        stat("phase2");
        Telegraph.phase(level, boss);
        boss.playSound(SoundEvents.RAVAGER_ROAR, 3.0f, 0.6f);
        for (int i = 3; i < MANAGED; i++) {
            if (hc(i).isDead() && !heads[i].growing) {
                grow(level, heads[i], 0);
                stat("join");
            }
        }
    }

    private void startBody(ServerLevel level, int now) {
        bodyPhase = true;
        boss.addTag(HydraRework.TAG_BODY);
        stat("body_phase");
        heldYaw = boss.getYRot();
        bodyAct = BodyAct.RISE;
        bodyT = 0;
        Telegraph.phase(level, boss);
        boss.playSound(SoundEvents.RAVAGER_ROAR, 4.0f, 0.4f);
        level.sendParticles(ParticleTypes.LAVA, boss.getX(), boss.getY() + 2, boss.getZ(), 30, 3, 1, 3, 0.1);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, boss.getX(), boss.getY() + 2, boss.getZ(), 30, 3, 1, 3, 0.05);
    }

    private void raiseLastHead(ServerLevel level) {
        lastRisen = true;
        boss.addTag(HydraRework.TAG_LAST);
        H h = heads[0];
        h.stump = null;
        h.regrowAt = -1;
        h.cycle = 0;
        grow(level, h, (int) n("last_head_toughness", 80));
        stat("last_head");
        Telegraph.phase(level, boss);
        boss.playSound(SoundEvents.RAVAGER_ROAR, 4.0f, 0.8f);
    }

    /** In the body phase the Hydra turns slowly, so players can get behind it (where the tail reaches). */
    private void holdYaw() {
        float limit = (float) n("body_turn_degrees", 3);
        float d = Mth.clamp(Mth.wrapDegrees(boss.getYRot() - heldYaw), -limit, limit);
        heldYaw = Mth.wrapDegrees(heldYaw + d);
        boss.setYRot(heldYaw);
        boss.setYBodyRot(heldYaw);
    }

    // ---------------------------------------------------------------- hits on the Hydra

    private boolean fireHit(DamageSource src) {
        if (src.is(DamageTypeTags.IS_FIRE)) {
            return true;
        }
        Entity direct = src.getDirectEntity();
        Entity owner = src.getEntity();
        if (direct != null && direct != owner && direct.isOnFire()) {
            return true;
        }
        if (owner instanceof LivingEntity le && (direct == null || direct == le)) {
            ItemStack held = le.getMainHandItem();
            if (!held.isEmpty()) {
                Holder<Enchantment> fire = boss.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.FIRE_ASPECT);
                return EnchantmentHelper.getItemEnchantmentLevel(fire, held) > 0;
            }
        }
        return false;
    }

    void onHurt(LivingIncomingDamageEvent event) {
        if (!(boss.level() instanceof ServerLevel level)) {
            return;
        }
        DamageSource src = event.getSource();
        if (src.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return; // kill commands and the void always go through the health floors
        }
        if (fireHit(src)) {
            burnStump(level, src.getEntity());
        }
        boolean lastAlive = lastRisen && !hc(0).isDead();
        if ((!bodyPhase || lastAlive) && cutToEighth(src)) {
            // Twilight Forest let through an eighth of this hit; closed_hit_share is the part that should land.
            float mult = (float) (8.0 * n("closed_hit_share", 0.75));
            if (mult > 1) {
                event.setAmount(event.getAmount() * mult);
                pendingHeadMult = mult;
                pendingTick = boss.tickCount;
                stat("closed_hit_scaled");
            }
        }
        if (bodyPhase && !lastAlive) {
            float amt = (float) Math.max(event.getAmount() * n("body_damage_mult", 5.0), n("body_damage_min", 2.0));
            event.setAmount(amt);
            stat("body_hit");
        }
        double floor;
        if (lastAlive) {
            floor = n("last_head_floor", 0.03);
        } else if (bodyPhase) {
            floor = expert(level) && !lastRisen ? n("expert_health", 0.1) : 0;
        } else {
            floor = n("body_floor", 0.3);
        }
        float min = (float) (floor * boss.getMaxHealth());
        if (min > 0 && boss.getHealth() - event.getAmount() < min) {
            float allowed = boss.getHealth() - min;
            if (allowed <= 0.01f) {
                event.setCanceled(true);
            } else {
                event.setAmount(allowed);
            }
            stat("floor_block");
        }
    }

    /**
     * True when Twilight Forest cut this hit to an eighth: every hit except one on a head whose mouth is open.
     * The open head counts as hit when the attacker looks at it, or a projectile lands next to it.
     */
    private boolean cutToEighth(DamageSource src) {
        Entity by = src.getEntity();
        Entity direct = src.getDirectEntity();
        for (int i = 0; i < 7; i++) {
            HydraHeadContainer c = hc(i);
            if (c.isDead() || c.headEntity == null || c.headEntity.getMouthOpen() <= 0.5f) {
                continue;
            }
            AABB box = c.headEntity.getBoundingBox().inflate(0.6);
            if (direct != null && direct != by) {
                if (box.inflate(1.0).contains(direct.position())) {
                    return false;
                }
            } else if (by instanceof LivingEntity le) {
                Vec3 eye = le.getEyePosition();
                if (box.contains(eye) || box.clip(eye, eye.add(le.getLookAngle().scale(24))).isPresent()) {
                    return false;
                }
            }
        }
        return true;
    }

    private void burnStump(ServerLevel level, Entity by) {
        H best = null;
        double bestD = Double.MAX_VALUE;
        double reach = n("burn_radius", 24.0);
        for (int i = 0; i < MANAGED; i++) {
            H h = heads[i];
            if (!h.openStump()) {
                continue;
            }
            double d = by == null ? 0 : by.position().distanceTo(h.stump);
            if (d <= reach && d < bestD) {
                best = h;
                bestD = d;
            }
        }
        if (best == null) {
            return;
        }
        best.regrowAt = -1;
        stat("burn");
        Telegraph.burst(level, best.stump, 1.5, Telegraph.SAFE);
        level.sendParticles(ParticleTypes.FLAME, best.stump.x, best.stump.y + 0.5, best.stump.z, 20, 0.6, 0.4, 0.6, 0.02);
        level.playSound(null, best.stump.x, best.stump.y, best.stump.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.HOSTILE, 1.5f, 0.7f);
    }

    // ---------------------------------------------------------------- head attacks

    private void startAttacks(ServerLevel level, int now, LivingEntity target, boolean expert) {
        if (target == null || now < globalReady || target.distanceToSqr(boss) > 40 * 40) {
            return;
        }
        int limit = phase2 && !bodyPhase ? ni("phase2_heads_at_once", 2) : ni("phase1_heads_at_once", 1);
        if (expert) {
            limit += ni("expert_extra_heads", 1);
        }
        int busy = 0;
        for (int i = 0; i < MANAGED; i++) {
            if (heads[i].step != 0) {
                busy++;
            }
        }
        if (busy >= limit) {
            return;
        }
        H pick = null;
        for (int i = 0; i < MANAGED; i++) {
            H h = heads[i];
            if (!managed(i) || h.step != 0 || h.growing || hc(i).isDead() || now < h.readyAt) {
                continue;
            }
            String cur = St.cur(hc(i));
            if (!cur.equals("IDLE") && !cur.equals("ATTACK_COOLDOWN")) {
                continue;
            }
            if (pick == null || h.readyAt < pick.readyAt) {
                pick = h;
            }
        }
        if (pick == null) {
            return;
        }
        Job job;
        if (pick.i == 0 && lastRisen) {
            job = Job.values()[pick.cycle++ % 3];
        } else {
            job = Job.values()[JOB_OF[pick.i]];
        }
        if (job == Job.BITE && (pick.i > 2 || flat(ground(pick.i), target.position()) > n("bite_reach", 10.0) + 1.0)) {
            job = Job.FLAME;
        }
        begin(level, pick, job, target);
        globalReady = now + ni("stagger", 25);
    }

    private static double flat(Vec3 a, Vec3 b) {
        double dx = a.x - b.x;
        double dz = a.z - b.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    private void begin(ServerLevel level, H h, Job job, LivingEntity target) {
        HydraHeadContainer c = hc(h.i);
        h.job = job;
        h.step = 1;
        h.t = 0;
        h.hit.clear();
        h.apex = ground(h.i);
        Vec3 tp = new Vec3(target.getX(), boss.getY(), target.getZ());
        h.ang = Math.atan2(tp.z - h.apex.z, tp.x - h.apex.x);
        stat("start_" + job.name().toLowerCase());
        switch (job) {
            case FLAME -> {
                St.go(c, "FLAME_BEGINNING");
                c.targetEntity = null;
                h.aim = flameAim(h);
                St.aim(c, h.aim);
                level.playSound(null, h.apex.x, h.apex.y, h.apex.z, SoundEvents.BLAZE_SHOOT, SoundSource.HOSTILE, 1.5f, 0.6f);
            }
            case BITE -> {
                St.go(c, "BITE_BEGINNING");
                h.lock = target;
                c.targetEntity = target;
                h.len = Math.min(flat(h.apex, tp) + 1.5, n("bite_reach", 10.0));
                level.playSound(null, h.apex.x, h.apex.y, h.apex.z, SoundEvents.EVOKER_PREPARE_ATTACK, SoundSource.HOSTILE, 1.5f, 0.6f);
            }
            case MORTAR -> {
                St.go(c, "MORTAR_BEGINNING");
                h.spots.clear();
                h.landed = 0;
                int count = ni("mortar_count", 3) + (phase2 ? 1 : 0);
                double spread = n("mortar_spread", 3.5);
                h.spots.add(tp);
                for (int k = 1; k < count; k++) {
                    double a = boss.getRandom().nextDouble() * Math.PI * 2;
                    double r = spread * (0.6 + 0.4 * boss.getRandom().nextDouble());
                    h.spots.add(tp.add(Math.cos(a) * r, 0, Math.sin(a) * r));
                }
                level.playSound(null, h.apex.x, h.apex.y, h.apex.z, SoundEvents.FIRECHARGE_USE, SoundSource.HOSTILE, 1.5f, 0.5f);
            }
        }
    }

    private Vec3 flameAim(H h) {
        double r = n("flame_range", 12.0) * 0.6;
        return new Vec3(h.apex.x + Math.cos(h.ang) * r, boss.getY(), h.apex.z + Math.sin(h.ang) * r);
    }

    private void finish(H h, int now) {
        h.step = 0;
        h.readyAt = now + ni("head_cooldown", 70) + boss.getRandom().nextInt(20);
    }

    private void tickJob(ServerLevel level, H h, int now) {
        h.t++;
        switch (h.job) {
            case FLAME -> tickFlame(level, h, now);
            case BITE -> tickBite(level, h, now);
            case MORTAR -> tickMortar(level, h, now);
        }
    }

    private void tickFlame(ServerLevel level, H h, int now) {
        HydraHeadContainer c = hc(h.i);
        double half = Math.toRadians(n("flame_half_degrees", 20));
        double range = n("flame_range", 12.0);
        c.targetEntity = null;
        St.aim(c, h.aim);
        if (h.t % 2 == 0) {
            Telegraph.sector(level, h.apex, h.ang - half, h.ang + half, 0.5, range, Telegraph.WARN);
        }
        if (h.step == 1) {
            St.hold(c, "FLAME_BEGINNING");
            if (h.t >= warnTicks("flame_windup", 38, n("flame_damage", 5.0))) {
                h.step = 2;
                h.t = 0;
                St.go(c, "FLAMING");
                level.playSound(null, h.apex.x, h.apex.y, h.apex.z, SoundEvents.BLAZE_SHOOT, SoundSource.HOSTILE, 2.0f, 0.4f);
            }
            return;
        }
        St.hold(c, "FLAMING");
        for (int k = 0; k < 6; k++) {
            double r = 0.5 + boss.getRandom().nextDouble() * (range - 0.5);
            double a = h.ang + (boss.getRandom().nextDouble() * 2 - 1) * half * 0.9;
            level.sendParticles(ParticleTypes.FLAME, h.apex.x + Math.cos(a) * r, h.apex.y + 0.3, h.apex.z + Math.sin(a) * r, 1, 0.1, 0.2, 0.1, 0.01);
        }
        if (h.t % ni("flame_interval", 10) == 1) {
            for (Player p : victims(level)) {
                if (Math.abs(p.getY() - boss.getY()) < 3 && inSector(h.apex, p.position(), h.ang, half, 0, range)) {
                    hurt(level, p, n("flame_damage", 5.0), null, ni("flame_burn_seconds", 3), "hit_flame");
                }
            }
        }
        if (h.t >= ni("flame_ticks", 40)) {
            St.go(c, "FLAME_ENDING");
            finish(h, now);
        }
    }

    private void tickBite(ServerLevel level, H h, int now) {
        HydraHeadContainer c = hc(h.i);
        if (c.targetEntity == null) {
            c.targetEntity = h.lock;
        }
        Vec3 dir = new Vec3(Math.cos(h.ang), 0, Math.sin(h.ang));
        Vec3 perp = new Vec3(-dir.z, 0, dir.x);
        double w = n("bite_width", 3.0) / 2;
        int windup = warnTicks("bite_windup", 45, n("bite_damage", 16.0));
        if (h.t % 2 == 0) {
            Vec3 a = h.apex.add(0, 0.1, 0);
            Vec3 b = a.add(dir.scale(h.len));
            Telegraph.lane(level, a, b, w, Telegraph.WARN);
            // a white stripe runs up the lane as the bite gets close
            double prog = Math.min(1.0, h.t / (double) windup);
            if (prog >= 0.5) {
                Telegraph.line(level, a, a.add(dir.scale(h.len * (prog - 0.5) * 2)), Telegraph.HOT);
            }
        }
        if (h.t < ni("bite_open", 18)) {
            St.hold(c, "BITE_READY");
            return;
        }
        if (h.t == ni("bite_open", 18)) {
            St.go(c, "BITE_READY");
        }
        St.hold(c, "BITE_READY");
        if (h.t < windup) {
            return;
        }
        // Skips TF's own BITING state; the marked lane is the hit.
        St.go(c, "BITE_ENDING");
        level.playSound(null, h.apex.x, h.apex.y, h.apex.z, SoundEvents.RAVAGER_ATTACK, SoundSource.HOSTILE, 2.0f, 0.6f);
        for (Player p : victims(level)) {
            Vec3 d = p.position().subtract(h.apex);
            double along = d.x * dir.x + d.z * dir.z;
            double side = d.x * perp.x + d.z * perp.z;
            if (Math.abs(p.getY() - boss.getY()) < 3 && along >= 0 && along <= h.len && Math.abs(side) <= w) {
                hurt(level, p, n("bite_damage", 16.0), dir, 0, "hit_bite");
            }
        }
        Vec3 end = h.apex.add(dir.scale(h.len));
        level.sendParticles(ParticleTypes.CRIT, end.x, end.y + 0.5, end.z, 12, 0.6, 0.3, 0.6, 0.1);
        finish(h, now);
    }

    private void tickMortar(ServerLevel level, H h, int now) {
        HydraHeadContainer c = hc(h.i);
        St.hold(c, "MORTAR_BEGINNING");
        double radius = n("mortar_radius", 2.5);
        int windup = warnTicks("mortar_windup", 50, n("mortar_damage", 8.0));
        int gap = ni("mortar_gap", 8);
        if (h.t % 2 == 0) {
            double prog = h.step == 1 ? h.t / (double) windup : 1.0;
            for (int k = h.landed; k < h.spots.size(); k++) {
                Telegraph.circle(level, h.spots.get(k), radius, prog, Telegraph.WARN);
            }
        }
        if (h.step == 1) {
            if (h.t >= windup) {
                h.step = 2;
                h.t = 0;
            }
            return;
        }
        if (h.landed < h.spots.size()) {
            Vec3 from = c.headEntity.position();
            Vec3 to = h.spots.get(h.landed);
            double f = Math.min(1.0, (h.t - gap * h.landed) / (double) gap);
            if (f > 0) {
                Vec3 p = from.lerp(to, f).add(0, Math.sin(Math.PI * f) * 4, 0);
                level.sendParticles(ParticleTypes.FLAME, p.x, p.y, p.z, 3, 0.15, 0.15, 0.15, 0.01);
                level.sendParticles(ParticleTypes.SMOKE, p.x, p.y, p.z, 1, 0.1, 0.1, 0.1, 0.01);
            }
            if (h.t >= gap * (h.landed + 1)) {
                land(level, h, to, radius);
                h.landed++;
            }
        }
        if (h.landed >= h.spots.size()) {
            St.go(c, "MORTAR_ENDING");
            finish(h, now);
        }
    }

    private void land(ServerLevel level, H h, Vec3 at, double radius) {
        Telegraph.burst(level, at, radius, Telegraph.WARN);
        level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + 0.5, at.z, 1, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.LAVA, at.x, at.y + 0.3, at.z, 6, radius * 0.4, 0.2, radius * 0.4, 0.1);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.0f, 1.3f);
        stat("mortar_land");
        for (Player p : victims(level)) {
            if (flat(p.position(), at) <= radius && Math.abs(p.getY() - at.y) < 2.5) {
                hurt(level, p, n("mortar_damage", 8.0), p.position().subtract(at), 3, "hit_mortar");
            }
        }
    }

    // ---------------------------------------------------------------- body phase

    private void tickBody(ServerLevel level, int now, LivingEntity target) {
        Vec3 c = boss.position();
        if (bodyAct == BodyAct.RISE) {
            bodyT++;
            if (bodyT % 4 == 0) {
                level.sendParticles(ParticleTypes.LARGE_SMOKE, c.x, c.y + 3, c.z, 6, 2, 1, 2, 0.02);
            }
            if (bodyT >= ni("body_rise_ticks", 40)) {
                bodyAct = BodyAct.NONE;
                bodyReady = now;
            }
            return;
        }
        if (bodyAct == BodyAct.NONE) {
            ringR = -1;
            if (target == null || now < bodyReady) {
                return;
            }
            double fa = facing();
            boolean behind = false;
            boolean front = false;
            for (Player p : victims(level)) {
                double d = flat(p.position(), c);
                double off = Math.abs(wrap(Math.atan2(p.getZ() - c.z, p.getX() - c.x) - fa));
                if (off > Math.toRadians(100) && d <= n("tail_radius", 13.0)) {
                    behind = true;
                }
                if (off <= Math.toRadians(n("stomp_half_degrees", 60)) && d <= n("stomp_radius", 9.0)) {
                    front = true;
                }
            }
            BodyAct pick = behind ? BodyAct.TAIL : (front && lastBody != BodyAct.STOMP ? BodyAct.STOMP : BodyAct.RING);
            bodyAct = pick;
            lastBody = pick;
            bodyStep = 1;
            bodyT = 0;
            bodyHit.clear();
            bodyAng = pick == BodyAct.TAIL ? fa + Math.PI : fa;
            stat("start_" + pick.name().toLowerCase());
            boss.playSound(pick == BodyAct.RING ? SoundEvents.FIRECHARGE_USE : SoundEvents.EVOKER_PREPARE_ATTACK, 2.0f, 0.5f);
            // Show the red area on the pick tick so the full wind-up is warned, not wind-up minus the first redraw gap.
            if (pick != BodyAct.RING) {
                double half = Math.toRadians(pick == BodyAct.TAIL ? n("tail_half_degrees", 70) : n("stomp_half_degrees", 60));
                double rIn = pick == BodyAct.TAIL ? n("tail_inner", 2.0) : 0;
                double rOut = pick == BodyAct.TAIL ? n("tail_radius", 13.0) : n("stomp_radius", 9.0);
                Telegraph.sector(level, c, bodyAng - half, bodyAng + half, rIn, rOut, Telegraph.WARN);
            }
            return;
        }
        bodyT++;
        switch (bodyAct) {
            case TAIL -> tickSector(level, now, c, warnTicks("tail_windup", 38, n("tail_damage", 12.0)), Math.toRadians(n("tail_half_degrees", 70)),
                    n("tail_inner", 2.0), n("tail_radius", 13.0), n("tail_damage", 12.0), "hit_tail");
            case STOMP -> tickSector(level, now, c, warnTicks("stomp_windup", 34, n("stomp_damage", 14.0)), Math.toRadians(n("stomp_half_degrees", 60)),
                    0, n("stomp_radius", 9.0), n("stomp_damage", 14.0), "hit_stomp");
            case RING -> tickRing(level, now, c);
            default -> bodyAct = BodyAct.NONE;
        }
    }

    private void endBody(int now) {
        bodyAct = BodyAct.NONE;
        ringR = -1;
        bodyReady = now + ni("body_cooldown", 45);
    }

    private void tickSector(ServerLevel level, int now, Vec3 c, int windup, double half, double rIn, double rOut, double dmg, String key) {
        if (bodyT % 2 == 0) {
            Telegraph.sector(level, c, bodyAng - half, bodyAng + half, rIn, rOut, Telegraph.WARN);
        }
        if (bodyT < windup) {
            return;
        }
        for (Player p : victims(level)) {
            if (Math.abs(p.getY() - boss.getY()) < 3 && inSector(c, p.position(), bodyAng, half, rIn, rOut)) {
                hurt(level, p, dmg, p.position().subtract(c), 0, key);
            }
        }
        for (int k = 0; k < 10; k++) {
            double a = bodyAng + (boss.getRandom().nextDouble() * 2 - 1) * half;
            double r = rIn + boss.getRandom().nextDouble() * (rOut - rIn);
            level.sendParticles(ParticleTypes.EXPLOSION, c.x + Math.cos(a) * r, c.y + 0.3, c.z + Math.sin(a) * r, 1, 0, 0, 0, 0);
        }
        boss.playSound(SoundEvents.ANVIL_LAND, 1.5f, 0.4f);
        endBody(now);
    }

    private void tickRing(ServerLevel level, int now, Vec3 c) {
        double start = n("ring_start", 3.0);
        double end = n("ring_end", 16.0);
        if (bodyStep == 1) {
            int windup = warnTicks("ring_windup", 38, n("ring_damage", 8.0));
            if (bodyT % 2 == 0) {
                Telegraph.circle(level, c, start, bodyT / (double) windup, Telegraph.WARN);
                Telegraph.circle(level, c, end, 0, Telegraph.WARN);
            }
            if (bodyT >= windup) {
                bodyStep = 2;
                bodyT = 0;
                boss.playSound(SoundEvents.LAVA_POP, 3.0f, 0.5f);
            }
            return;
        }
        ringR = start + n("ring_speed", 0.5) * bodyT;
        if (ringR > end) {
            endBody(now);
            return;
        }
        double band = n("ring_band", 1.2) / 2;
        int pts = (int) (ringR * 3);
        for (int k = 0; k < pts; k++) {
            double a = Math.PI * 2 * k / pts;
            level.sendParticles(ParticleTypes.LAVA, c.x + Math.cos(a) * ringR, c.y + 0.2, c.z + Math.sin(a) * ringR, 1, 0, 0, 0, 0);
        }
        if (bodyT % 2 == 0) {
            Telegraph.circle(level, c, Math.min(end, ringR + 1.5), 0, Telegraph.WARN);
        }
        for (Player p : victims(level)) {
            double d = flat(p.position(), c);
            if (Math.abs(d - ringR) <= band && p.getY() - boss.getY() < n("ring_clear_height", 0.6)
                    && p.getY() - boss.getY() > -2 && bodyHit.add(p.getUUID())) {
                hurt(level, p, n("ring_damage", 8.0), p.position().subtract(c), 3, "hit_ring");
            }
        }
    }
}
