package dev.twilightreckoning.boss.naga;

import dev.twilightreckoning.boss.BossTuning;
import dev.twilightreckoning.boss.Telegraph;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import twilightforest.entity.boss.Naga;

/**
 * The reworked Naga. Approach and bite, then one of: a rattle-warned charge along a marked lane (the Naga is dazed
 * afterwards), a burrow that leaves a visible trail and erupts at a marked ring, or an encircling rush that leaves
 * one gap to dodge through. Expert (tuning "expert_mode"): at low health the Naga sheds its skin and everything speeds up.
 */
public final class NagaFightGoal extends Goal {
    /** Counters for the headless check. */
    public static final Map<String, Integer> STATS = new ConcurrentHashMap<>();

    private enum Act { NONE, CHARGE_WARN, CHARGE, DAZE, SINK, TRAVEL, ERUPT_WARN, RING_WARN, RING, SHED }

    private final Naga naga;
    private Act act = Act.NONE;
    private Act lastAttack = Act.NONE;
    private int t;
    private int cd = 40;
    private int biteCd;
    private boolean shed;
    private final Set<UUID> hitThisAct = new HashSet<>();
    private static final String BURROW_SURFACE = "TwilightReckoningBurrowSurface";
    private Vec3 dir = Vec3.ZERO;
    private Vec3 origin = Vec3.ZERO;
    private Vec3 spot = Vec3.ZERO;
    private double ringAngle;
    private double gapStart;
    private double groundY;
    private int chargeTicks;
    /** Ticks left on a marked bite, 0 when none is wound up. */
    private int biteWarn;
    private int biteTotal;

    /** True while this goal deals its own (warned) damage; any other hit from a reworked Naga is cancelled. */
    static boolean striking;

    public NagaFightGoal(Naga naga) {
        this.naga = naga;
        shed = naga.entityTags().contains(NagaRework.TAG_SHED);
        if (naga.entityTags().contains(NagaRework.TAG_BURROWED)) {
            groundY = naga.getPersistentData().getDoubleOr(BURROW_SURFACE, naga.getY() + n("burrow_depth", 3));
            surface();
        }
        // Active goals are not restored across saves. Clear the protection from a saved windup.
        naga.removeTag(NagaRework.TAG_UNTOUCHABLE);
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    private static double n(String key, double fallback) {
        return BossTuning.num(NagaRework.NAME, key, fallback);
    }

    private static void stat(String key) {
        STATS.merge(key, 1, Integer::sum);
    }

    @Override
    public boolean canUse() {
        return naga.getTarget() != null || act != Act.NONE;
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
        surface();
        naga.removeTag(NagaRework.TAG_UNTOUCHABLE);
        naga.setDazed(false);
        naga.setCharging(false);
        act = Act.NONE;
        biteWarn = 0;
    }

    /** Damage dealt by this goal; it is the only damage a reworked Naga deals, and every call follows a red warning. */
    private void strike(ServerLevel level, ServerPlayer p, double damage) {
        striking = true;
        try {
            p.hurtServer(level, naga.damageSources().mobAttack(naga), (float) damage);
        } finally {
            striking = false;
        }
    }

    private static int warn(String key, double fallback, double damage) {
        return Telegraph.windup(NagaRework.NAME, n(key, fallback), damage);
    }

    private boolean expert(ServerLevel level) {
        String mode = BossTuning.text(NagaRework.NAME, "expert_mode", "hard");
        return mode.equals("always") || (mode.equals("hard") && level.getDifficulty() == Difficulty.HARD);
    }

    private double speedMul() {
        return shed ? n("shed_speed", 1.3) : 1.0;
    }

    private int cooldown() {
        return (int) (n("cooldown", 60) * (shed ? n("shed_cooldown", 0.5) : 1.0));
    }

    private void begin(Act a) {
        act = a;
        t = 0;
        hitThisAct.clear();
    }

    private void end() {
        act = Act.NONE;
        cd = cooldown();
    }

    /** A warning is as wide as the thing that hits. */
    private double halfWidth() {
        return naga.getBbWidth() / 2.0 + 0.3;
    }

    @Override
    public void tick() {
        if (!(naga.level() instanceof ServerLevel level)) {
            return;
        }
        LivingEntity target = naga.getTarget();
        naga.setStunlessCharging(false);
        naga.setDazed(act == Act.DAZE);
        naga.setCharging(act == Act.CHARGE || act == Act.RING);
        if (biteCd > 0) {
            biteCd--;
        }
        if (act == Act.NONE) {
            if (target != null) {
                tickApproach(level, target);
            }
            return;
        }
        t++;
        switch (act) {
            case CHARGE_WARN -> tickChargeWarn(level);
            case CHARGE -> tickCharge(level);
            case DAZE -> tickDaze(level);
            case SINK -> tickSink(level);
            case TRAVEL -> tickTravel(level);
            case ERUPT_WARN -> tickEruptWarn(level);
            case RING_WARN -> tickRingWarn(level);
            case RING -> tickRing(level);
            case SHED -> tickShed(level);
            default -> end();
        }
    }

    // ---------------------------------------------------------------- approach and choosing

    private static final double BITE_REACH = 3.0;

    private void tickApproach(ServerLevel level, LivingEntity target) {
        naga.getLookControl().setLookAt(target, 30, 30);
        naga.getNavigation().moveTo(target, 1.0 * speedMul());
        if (biteWarn > 0) {
            // a marked bite: the ring is the bite's reach round the Naga, it lands when the wind-up ends
            biteWarn--;
            int done = biteTotal - biteWarn;
            if (done % 3 == 1 || biteWarn == 0) {
                Telegraph.circle(level, naga.position(), BITE_REACH, (double) done / biteTotal, Telegraph.WARN);
            }
            if (biteWarn == 0) {
                if (naga.distanceToSqr(target) < BITE_REACH * BITE_REACH) {
                    striking = true;
                    try {
                        naga.doHurtTarget(level, target);
                    } finally {
                        striking = false;
                    }
                    stat("bite");
                }
                biteCd = 25;
            }
            return;
        }
        if (naga.distanceToSqr(target) < BITE_REACH * BITE_REACH && biteCd <= 0) {
            biteTotal = warn("bite_windup", 26, 0);
            biteWarn = biteTotal;
            Telegraph.circle(level, naga.position(), BITE_REACH, 0, Telegraph.WARN);
            stat("bite_warn");
        }
        if (!shed && expert(level) && naga.getHealth() / naga.getMaxHealth() <= n("expert_health", 0.3)) {
            naga.getNavigation().stop();
            begin(Act.SHED);
            return;
        }
        if (cd > 0) {
            cd--;
            return;
        }
        naga.getNavigation().stop();
        choose(level, target);
    }

    private void choose(ServerLevel level, LivingEntity target) {
        double r = level.getRandom().nextDouble() * 3;
        Act pick = r < 1 ? Act.CHARGE_WARN : r < 2 ? Act.SINK : Act.RING_WARN;
        if (pick == lastAttack) {
            pick = pick == Act.CHARGE_WARN ? Act.SINK : pick == Act.SINK ? Act.RING_WARN : Act.CHARGE_WARN;
        }
        lastAttack = pick;
        groundY = naga.getY();
        if (pick == Act.CHARGE_WARN) {
            Vec3 d = target.position().subtract(naga.position());
            dir = new Vec3(d.x, 0, d.z).normalize();
            origin = naga.position();
        } else if (pick == Act.RING_WARN) {
            spot = target.position();
            ringAngle = 0;
            gapStart = level.getRandom().nextDouble() * Math.PI * 2;
        }
        begin(pick);
        stat("start_" + pick.name().toLowerCase());
    }

    // ---------------------------------------------------------------- charge

    private double chargeLength() {
        return n("charge_length", 18);
    }

    private void tickChargeWarn(ServerLevel level) {
        int warn = warn("charge_windup", 44, n("charge_damage", 10));
        naga.getNavigation().stop();
        naga.setYRot((float) Math.toDegrees(Math.atan2(-dir.x, dir.z)));
        naga.setYBodyRot(naga.getYRot());
        if (t % 3 == 0) {
            level.playSound(null, naga.getX(), naga.getY(), naga.getZ(), SoundEvents.BONE_BLOCK_HIT, SoundSource.HOSTILE, 1.0f, 0.5f + 1.2f * t / warn);
        }
        if (t % 3 == 0 || t == 1) {
            drawLane(level, Telegraph.WARN);
        }
        if (t >= warn) {
            chargeTicks = (int) (chargeLength() / (n("charge_speed", 1.1) * speedMul()));
            begin(Act.CHARGE);
            stat("charge_start");
        }
    }

    private void drawLane(ServerLevel level, int color) {
        Telegraph.lane(level, origin.add(0, 0.1, 0), origin.add(dir.scale(chargeLength())).add(0, 0.1, 0), halfWidth(), color);
    }

    private void tickCharge(ServerLevel level) {
        double speed = n("charge_speed", 1.1) * speedMul();
        naga.setDeltaMovement(dir.x * speed, naga.getDeltaMovement().y, dir.z * speed);
        naga.hurtMarked = true;
        if (t % 3 == 0) {
            drawLane(level, Telegraph.WARN);
        }
        hitPlayers(level, n("charge_damage", 10));
        boolean blocked = naga.horizontalCollision && t > 3;
        if (t >= chargeTicks || blocked) {
            naga.setDeltaMovement(Vec3.ZERO);
            begin(Act.DAZE);
            if (blocked) {
                stat("charge_wall");
                t = -(int) n("wall_bonus_daze", 40);
            }
            stat("charge_done");
        }
    }

    private void tickDaze(ServerLevel level) {
        naga.getNavigation().stop();
        if (t % 6 == 0) {
            level.sendParticles(ParticleTypes.CRIT, naga.getX(), naga.getEyeY() + 0.5, naga.getZ(), 5, 0.4, 0.2, 0.4, 0.05);
        }
        if (t >= (int) n("daze_ticks", 60)) {
            end();
        }
    }

    // ---------------------------------------------------------------- burrow

    private BlockParticleOption dirt() {
        return new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DIRT.defaultBlockState());
    }

    private void tickSink(ServerLevel level) {
        int total = (int) n("sink_ticks", 25);
        naga.getNavigation().stop();
        naga.setDeltaMovement(Vec3.ZERO);
        if (t == 1) {
            level.playSound(null, naga.getX(), naga.getY(), naga.getZ(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 0.8f, 1.4f);
        }
        level.sendParticles(dirt(), naga.getX(), groundY + 0.2, naga.getZ(), 12, 1.2, 0.2, 1.2, 0.1);
        if (t >= total) {
            naga.getPersistentData().putDouble(BURROW_SURFACE, groundY);
            naga.addTag(NagaRework.TAG_BURROWED);
            naga.addTag(NagaRework.TAG_UNTOUCHABLE);
            naga.noPhysics = true;
            naga.setNoGravity(true);
            LivingEntity target = naga.getTarget();
            spot = target != null ? target.position() : naga.position();
            begin(Act.TRAVEL);
            stat("burrowed");
        }
    }

    private void tickTravel(ServerLevel level) {
        double speed = n("burrow_speed", 0.9) * speedMul();
        Vec3 here = naga.position();
        Vec3 flat = new Vec3(spot.x - here.x, 0, spot.z - here.z);
        double dist = flat.length();
        double dy = groundY - n("burrow_depth", 3) - here.y;
        Vec3 horizontal = dist > 1.0e-4 ? flat.scale(Math.min(speed, dist) / dist) : Vec3.ZERO;
        naga.setDeltaMovement(horizontal.add(0, Math.max(-0.5, Math.min(0.5, dy)), 0));
        naga.hurtMarked = true;
        level.sendParticles(dirt(), here.x, groundY + 0.15, here.z, 6, 0.6, 0.1, 0.6, 0.05);
        if (dist < 1.0 || t > 160) {
            begin(Act.ERUPT_WARN);
            stat("travel_done");
        }
    }

    private double eruptRadius() {
        return n("erupt_radius", 3.5);
    }

    private void tickEruptWarn(ServerLevel level) {
        int warn = warn("erupt_windup", 44, n("erupt_damage", 9));
        naga.setDeltaMovement(Vec3.ZERO);
        if (t == 1) {
            level.playSound(null, spot.x, groundY, spot.z, SoundEvents.BONE_BLOCK_HIT, SoundSource.HOSTILE, 1.2f, 0.5f);
        }
        if (t % 2 == 0 || t == 1) {
            Telegraph.circle(level, new Vec3(spot.x, groundY, spot.z), eruptRadius(), (double) t / warn, Telegraph.WARN);
        }
        if (t >= warn) {
            surface();
            naga.snapTo(spot.x, groundY, spot.z, naga.getYRot(), 0);
            naga.setDeltaMovement(0, 0.4, 0);
            level.playSound(null, spot.x, groundY, spot.z, SoundEvents.DRAGON_FIREBALL_EXPLODE, SoundSource.HOSTILE, 1.0f, 0.8f);
            level.sendParticles(dirt(), spot.x, groundY + 0.3, spot.z, 60, eruptRadius() * 0.5, 0.4, eruptRadius() * 0.5, 0.2);
            for (ServerPlayer p : level.players()) {
                double dx = p.getX() - spot.x;
                double dz = p.getZ() - spot.z;
                if (!p.isSpectator() && !p.isCreative() && Math.sqrt(dx * dx + dz * dz) <= eruptRadius() && Math.abs(p.getY() - groundY) < 3) {
                    strike(level, p, n("erupt_damage", 9));
                    stat("erupt_hit");
                }
            }
            stat("erupt");
            begin(Act.DAZE);
        }
    }

    private void surface() {
        if (naga.entityTags().contains(NagaRework.TAG_BURROWED)) {
            naga.removeTag(NagaRework.TAG_UNTOUCHABLE);
            naga.removeTag(NagaRework.TAG_BURROWED);
            naga.getPersistentData().remove(BURROW_SURFACE);
            naga.setDeltaMovement(Vec3.ZERO);
            naga.noPhysics = false;
            naga.setNoGravity(false);
            naga.snapTo(naga.getX(), groundY, naga.getZ(), naga.getYRot(), 0);
        }
    }

    // ---------------------------------------------------------------- encircling rush

    private double ringRadius() {
        return n("ring_radius", 9);
    }

    private double gapWidth() {
        return Math.toRadians(n("ring_gap_degrees", 70));
    }

    private Vec3 ringPoint(double a) {
        return new Vec3(spot.x + Math.cos(a) * ringRadius(), groundY, spot.z + Math.sin(a) * ringRadius());
    }

    private void tickRingWarn(ServerLevel level) {
        int warn = warn("ring_windup", 50, n("ring_damage", 8));
        naga.getNavigation().stop();
        naga.setDeltaMovement(Vec3.ZERO);
        if (t == 1) {
            level.playSound(null, naga.getX(), naga.getY(), naga.getZ(), SoundEvents.BONE_BLOCK_HIT, SoundSource.HOSTILE, 1.2f, 0.6f);
        }
        if (t % 3 == 0 || t == 1) {
            double r = ringRadius();
            Vec3 c = new Vec3(spot.x, groundY, spot.z);
            Telegraph.sector(level, c, gapStart + gapWidth(), gapStart + Math.PI * 2, r - halfWidth(), r + halfWidth(), Telegraph.WARN);
            Telegraph.sector(level, c, gapStart, gapStart + gapWidth(), r - halfWidth(), r + halfWidth(), Telegraph.SAFE);
        }
        if (t >= warn) {
            ringAngle = gapStart + gapWidth();
            begin(Act.RING);
            stat("ring_start");
        }
    }

    private void tickRing(ServerLevel level) {
        double endAngle = gapStart + Math.PI * 2;
        double previous = ringAngle - (gapStart + gapWidth());
        ringAngle = Math.min(endAngle, ringAngle + n("ring_speed", 1.0) * speedMul() / ringRadius());
        double done = ringAngle - (gapStart + gapWidth());
        if (t % 3 == 0) {
            // the part of the ring still to be swept stays marked until the Naga passes
            double r = ringRadius();
            Telegraph.sector(level, new Vec3(spot.x, groundY, spot.z), ringAngle, endAngle, r - halfWidth(), r + halfWidth(), Telegraph.WARN);
        }
        Vec3 p = ringPoint(ringAngle);
        Vec3 tangent = new Vec3(-Math.sin(ringAngle), 0, Math.cos(ringAngle));
        naga.snapTo(p.x, p.y, p.z, (float) Math.toDegrees(Math.atan2(-tangent.x, tangent.z)), 0);
        naga.setDeltaMovement(Vec3.ZERO);
        for (ServerPlayer pl : level.players()) {
            if (hitThisAct.contains(pl.getUUID()) || pl.isSpectator() || pl.isCreative()) {
                continue;
            }
            double dx = pl.getX() - spot.x;
            double dz = pl.getZ() - spot.z;
            double rr = Math.sqrt(dx * dx + dz * dz);
            if (Math.abs(rr - ringRadius()) > halfWidth() || Math.abs(pl.getY() - groundY) > 2.5) {
                continue;
            }
            double rel = ((Math.atan2(dz, dx) - (gapStart + gapWidth())) % (Math.PI * 2) + Math.PI * 2) % (Math.PI * 2);
            if (rel <= done && rel >= previous) {
                strike(level, pl, n("ring_damage", 8));
                hitThisAct.add(pl.getUUID());
                stat("ring_hit");
            }
        }
        if (ringAngle >= endAngle) {
            stat("ring_done");
            begin(Act.DAZE);
        }
    }

    // ---------------------------------------------------------------- Expert: skin-shed last stand

    private void tickShed(ServerLevel level) {
        naga.getNavigation().stop();
        naga.setDeltaMovement(Vec3.ZERO);
        int total = (int) n("shed_ticks", 50);
        if (t == 1) {
            naga.addTag(NagaRework.TAG_UNTOUCHABLE);
            Telegraph.phase(level, naga);
            level.playSound(null, naga.getX(), naga.getY(), naga.getZ(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 1.5f, 0.6f);
        }
        if (t % 4 == 0) {
            Telegraph.circle(level, naga.position(), 3.0, (double) t / total, Telegraph.RUNE);
            level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, naga.getX(), naga.getY() + 1, naga.getZ(), 4, 1.0, 0.8, 1.0, 0.01);
        }
        if (t >= total) {
            naga.removeTag(NagaRework.TAG_UNTOUCHABLE);
            naga.addTag(NagaRework.TAG_SHED);
            shed = true;
            stat("shed");
            act = Act.NONE;
            cd = 20;
        }
    }

    // ---------------------------------------------------------------- shared

    private void hitPlayers(ServerLevel level, double damage) {
        AABB box = naga.getBoundingBox().inflate(0.4, 0.2, 0.4);
        for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class, box)) {
            if (p.isSpectator() || p.isCreative() || !hitThisAct.add(p.getUUID())) {
                continue;
            }
            strike(level, p, damage);
            p.knockback(1.2, -dir.x, -dir.z);
            stat("charge_hit");
        }
    }
}
