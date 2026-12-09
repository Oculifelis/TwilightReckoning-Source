package dev.twilightreckoning.boss.newboss;

import dev.twilightreckoning.boss.BossTuning;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Shared parts of the new bosses' fight goals, kept to the same rules as the reworks: every damaging move is marked on
 * the floor first and the mark is the hit area (a body touching the mark is hit, "hit_margin" is half a player's
 * width). Numbers come from the boss's tuning file with the built-in value as fallback.
 */
public abstract class NewBossFightGoal<E extends NewBossEntity> extends Goal {
    /** Counters and the health taken by marked hits, read by the headless checks. */
    public static final class Stats {
        public final Map<String, Integer> counts = new ConcurrentHashMap<>();
        public volatile double markedLoss;

        public int get(String key) {
            return counts.getOrDefault(key, 0);
        }

        @Override
        public String toString() {
            return new TreeMap<>(counts).toString();
        }
    }

    protected final E boss;
    protected final Stats stats;
    protected final Set<UUID> hitThisAct = new HashSet<>();
    protected int t;

    protected NewBossFightGoal(E boss, Stats stats) {
        this.boss = boss;
        this.stats = stats;
        // No JUMP: FloatGoal holds it at priority 0 and would stop the fight in deep water.
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    protected double n(String key, double fallback) {
        return BossTuning.num(boss.tuningName(), key, fallback);
    }

    protected String text(String key, String fallback) {
        return BossTuning.text(boss.tuningName(), key, fallback);
    }

    protected void stat(String key) {
        stats.counts.merge(key, 1, Integer::sum);
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    protected boolean expert(ServerLevel level) {
        String mode = text("expert_mode", "hard");
        return mode.equals("always") || (mode.equals("hard") && level.getDifficulty() == Difficulty.HARD);
    }

    protected float healthFrac() {
        return boss.getHealth() / boss.getMaxHealth();
    }

    protected double margin() {
        return n("hit_margin", 0.3);
    }

    protected void face(Vec3 d) {
        boss.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
        boss.setYBodyRot(boss.getYRot());
        boss.setYHeadRot(boss.getYRot());
    }

    protected void hold() {
        boss.getNavigation().stop();
        boss.setDeltaMovement(0, boss.getDeltaMovement().y, 0);
    }

    protected Vec3 flatTo(Vec3 from, Vec3 to) {
        Vec3 f = new Vec3(to.x - from.x, 0, to.z - from.z);
        return f.lengthSqr() < 1.0e-6 ? Vec3.directionFromRotation(0, boss.getYRot()) : f.normalize();
    }

    /** What can be hit: every player in the level plus the current target, which may be a pet or other mob. */
    protected List<LivingEntity> victims(ServerLevel level) {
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

    /** One marked hit. Counts what it took so the headless check can tell marked damage from stray damage. */
    protected void hurt(ServerLevel level, LivingEntity p, double damage, Vec3 from, double push, String key) {
        float before = p.getHealth() + p.getAbsorptionAmount();
        p.hurtServer(level, boss.damageSources().mobAttack(boss), (float) damage);
        float lost = before - (p.getHealth() + p.getAbsorptionAmount());
        stat(key);
        if (lost > 0) {
            stats.markedLoss += lost;
            stat(key + "_dmg");
        }
        if (from != null && push > 0) {
            Vec3 d = new Vec3(p.getX() - from.x, 0, p.getZ() - from.z);
            if (d.lengthSqr() > 1.0e-4) {
                d = d.normalize();
                p.knockback(push, -d.x, -d.z);
            }
        }
    }

    protected static double flatDist(LivingEntity p, Vec3 c) {
        double dx = p.getX() - c.x;
        double dz = p.getZ() - c.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    /** Flat distance from a body's centre to the segment a-b. */
    protected static double segDist(LivingEntity p, Vec3 a, Vec3 b) {
        double abx = b.x - a.x;
        double abz = b.z - a.z;
        double len = abx * abx + abz * abz;
        double s = len < 1.0e-6 ? 0 : ((p.getX() - a.x) * abx + (p.getZ() - a.z) * abz) / len;
        s = Math.max(0, Math.min(1, s));
        double dx = p.getX() - (a.x + abx * s);
        double dz = p.getZ() - (a.z + abz * s);
        return Math.sqrt(dx * dx + dz * dz);
    }

    /** A marked lane on the floor: the strip within "half" of the line a-b, drawn as its outline. */
    protected static void lane(ServerLevel level, Vec3 a, Vec3 b, double half, int color) {
        Vec3 d = new Vec3(b.x - a.x, 0, b.z - a.z);
        if (d.lengthSqr() < 1.0e-6) {
            return;
        }
        d = d.normalize();
        Vec3 side = new Vec3(-d.z, 0, d.x).scale(half);
        Vec3 a0 = new Vec3(a.x, a.y + 0.1, a.z);
        Vec3 b0 = new Vec3(b.x, b.y + 0.1, b.z);
        dev.twilightreckoning.boss.Telegraph.line(level, a0.add(side), b0.add(side), color);
        dev.twilightreckoning.boss.Telegraph.line(level, a0.subtract(side), b0.subtract(side), color);
        dev.twilightreckoning.boss.Telegraph.line(level, a0.add(side), a0.subtract(side), color);
        dev.twilightreckoning.boss.Telegraph.line(level, b0.add(side), b0.subtract(side), color);
    }

    /** Close enough in height to be standing on the floor a mark is drawn on. */
    protected static boolean onFloor(LivingEntity p, double floorY, double reach) {
        return p.getY() >= floorY - 1.5 && p.getY() <= floorY + reach;
    }
}
