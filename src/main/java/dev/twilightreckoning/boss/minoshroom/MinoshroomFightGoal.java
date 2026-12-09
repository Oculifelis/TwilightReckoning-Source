package dev.twilightreckoning.boss.minoshroom;

import dev.twilightreckoning.boss.BossTuning;
import dev.twilightreckoning.boss.Telegraph;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import twilightforest.entity.boss.Minoshroom;

/**
 * The reworked Minoshroom. Phase 1: axe combos with a marked wind-up arc, and a straight charge along a marked lane
 * that stuns it when it hits a wall. Phase 2 (half health): a ground slam that sends a marked spore wave along the
 * floor, and a low spinning sweep that can be jumped. Expert (tuning "expert_mode"): at low health the axe breaks,
 * it fights with both halves (faster combos) and gains a steered whirlwind that opens with a war cry.
 */
public final class MinoshroomFightGoal extends Goal {
    /** Counters for the headless check. */
    public static final Map<String, Integer> STATS = new ConcurrentHashMap<>();

    private enum Act { NONE, COMBO, CHARGE_WARN, CHARGE, STUN, RECOVER, SLAM_WARN, SLAM_WAVE, SWEEP_WARN, SWEEP, BREAK, CRY, WHIRL }

    private final Minoshroom boss;
    private Act act = Act.NONE;
    private Act lastAttack = Act.NONE;
    private int t;
    private int cd = 60;
    private int comboCd;
    private int swing;
    private int stunFor;
    private boolean broken;
    private boolean phase2;
    private final Set<UUID> hitThisAct = new HashSet<>();
    private final Map<UUID, Integer> whirlHitAt = new HashMap<>();
    private Vec3 dir = Vec3.ZERO;
    private Vec3 origin = Vec3.ZERO;
    private double groundY;
    private double waveDone;
    private int chargeTicks;

    public MinoshroomFightGoal(Minoshroom boss) {
        this.boss = boss;
        broken = boss.entityTags().contains(MinoshroomRework.TAG_BROKEN);
        // a reloaded fight already past half health does not replay the phase cue
        phase2 = boss.getHealth() / boss.getMaxHealth() <= n("phase2_health", 0.5);
        // Active goals are not restored across saves. Clear the protection from a saved break.
        boss.removeTag(MinoshroomRework.TAG_UNTOUCHABLE);
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    private static double n(String key, double fallback) {
        return BossTuning.num(MinoshroomRework.NAME, key, fallback);
    }

    /** A wind-up after every speed scale, never shorter than the shared minimum for a hit of this size. */
    private static int warn(double ticks, double damage) {
        return Telegraph.windup(MinoshroomRework.NAME, ticks, damage);
    }

    private static void stat(String key) {
        STATS.merge(key, 1, Integer::sum);
    }

    @Override
    public boolean canUse() {
        return boss.getTarget() != null || act != Act.NONE;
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
        boss.removeTag(MinoshroomRework.TAG_UNTOUCHABLE);
        boss.setCharging(false);
        boss.setGroundAttackCharge(false);
        act = Act.NONE;
    }

    private boolean expert(ServerLevel level) {
        String mode = BossTuning.text(MinoshroomRework.NAME, "expert_mode", "hard");
        return mode.equals("always") || (mode.equals("hard") && level.getDifficulty() == Difficulty.HARD);
    }

    private float healthFrac() {
        return boss.getHealth() / boss.getMaxHealth();
    }

    private void begin(Act a) {
        act = a;
        t = 0;
        hitThisAct.clear();
    }

    private void end() {
        act = Act.NONE;
        cd = (int) (n("cooldown", 60) * (broken ? n("broken_cooldown", 0.6) : 1.0));
    }

    private void face(Vec3 d) {
        boss.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
        boss.setYBodyRot(boss.getYRot());
        boss.setYHeadRot(boss.getYRot());
    }

    private Vec3 flatTo(LivingEntity e) {
        Vec3 d = e.position().subtract(boss.position());
        Vec3 f = new Vec3(d.x, 0, d.z);
        return f.lengthSqr() < 1.0e-6 ? Vec3.directionFromRotation(0, boss.getYRot()) : f.normalize();
    }

    /** Players that can be hit: everyone in the level plus the current player target. */
    private List<Player> victims(ServerLevel level) {
        List<Player> out = new ArrayList<>();
        for (Player p : level.players()) {
            if (!p.isSpectator() && !p.isCreative() && p.isAlive()) {
                out.add(p);
            }
        }
        if (boss.getTarget() instanceof Player p && !out.contains(p) && p.level() == level && p.isAlive()) {
            out.add(p);
        }
        return out;
    }

    private void hurt(ServerLevel level, Player p, double damage, Vec3 push, String key) {
        p.hurtServer(level, boss.damageSources().mobAttack(boss), (float) damage);
        if (push != null) {
            p.knockback(1.0, -push.x, -push.z);
        }
        stat(key);
    }

    @Override
    public void tick() {
        if (!(boss.level() instanceof ServerLevel level)) {
            return;
        }
        LivingEntity target = boss.getTarget();
        boss.setCharging(act == Act.CHARGE_WARN || act == Act.CHARGE || act == Act.WHIRL);
        boss.setGroundAttackCharge(act == Act.SLAM_WARN || act == Act.SWEEP_WARN || act == Act.CRY);
        if (comboCd > 0) {
            comboCd--;
        }
        if (!phase2 && healthFrac() <= n("phase2_health", 0.5)) {
            phase2 = true;
            Telegraph.phase(level, boss);
            stat("phase2");
        }
        if (act == Act.NONE) {
            if (target != null) {
                tickApproach(level, target);
            }
            return;
        }
        t++;
        switch (act) {
            case COMBO -> tickCombo(level);
            case CHARGE_WARN -> tickChargeWarn(level);
            case CHARGE -> tickCharge(level);
            case STUN -> tickStun(level);
            case RECOVER -> tickRecover();
            case SLAM_WARN -> tickSlamWarn(level);
            case SLAM_WAVE -> tickSlamWave(level);
            case SWEEP_WARN -> tickSweepWarn(level);
            case SWEEP -> tickSweep(level);
            case BREAK -> tickBreak(level);
            case CRY -> tickCry(level);
            case WHIRL -> tickWhirl(level);
            default -> end();
        }
    }

    // ---------------------------------------------------------------- approach and choosing

    private void tickApproach(ServerLevel level, LivingEntity target) {
        boss.getLookControl().setLookAt(target, 30, 30);
        if (!broken && expert(level) && healthFrac() <= n("expert_health", 0.25)) {
            boss.getNavigation().stop();
            groundY = boss.getY();
            begin(Act.BREAK);
            return;
        }
        double reach = n("combo_reach", 3.8);
        if (boss.distanceToSqr(target) > (reach - 0.8) * (reach - 0.8)) {
            boss.getNavigation().moveTo(target, n("walk_speed", 1.0));
        } else {
            boss.getNavigation().stop();
        }
        if (cd > 0) {
            cd--;
        }
        if (cd > 0 && comboCd <= 0 && boss.distanceToSqr(target) <= reach * reach) {
            boss.getNavigation().stop();
            swing = 0;
            dir = flatTo(target);
            groundY = boss.getY();
            begin(Act.COMBO);
            stat("start_combo");
            return;
        }
        if (cd <= 0) {
            boss.getNavigation().stop();
            choose(level, target);
        }
    }

    private void choose(ServerLevel level, LivingEntity target) {
        List<Act> pool = new ArrayList<>();
        pool.add(Act.CHARGE_WARN);
        if (phase2) {
            pool.add(Act.SLAM_WARN);
            pool.add(Act.SWEEP_WARN);
        }
        if (broken) {
            pool.add(Act.CRY);
        }
        if (pool.size() > 1) {
            pool.remove(lastAttack);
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

    // ---------------------------------------------------------------- axe combo

    private int comboWindup() {
        return warn(n("combo_windup", 26) * (broken ? n("broken_windup", 0.6) : 1.0), n("combo_damage", 8));
    }

    private void tickCombo(ServerLevel level) {
        int warn = comboWindup();
        double reach = n("combo_reach", 3.8);
        double half = Math.toRadians(n("combo_arc_degrees", 110) / 2);
        double a = Math.atan2(dir.z, dir.x);
        boss.getNavigation().stop();
        face(dir);
        if (t == 1) {
            level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.RAVAGER_STEP, SoundSource.HOSTILE, 1.0f, 0.7f);
        }
        if (t % 3 == 1) {
            Telegraph.sector(level, new Vec3(boss.getX(), groundY, boss.getZ()), a - half, a + half, 0.5, reach, Telegraph.WARN);
        }
        if (t < warn) {
            return;
        }
        level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1.0f, 0.6f);
        level.sendParticles(ParticleTypes.SWEEP_ATTACK, boss.getX() + dir.x * 2, boss.getY() + 1, boss.getZ() + dir.z * 2, 1, 0, 0, 0, 0);
        boss.swing(swing % 2 == 0 || !broken ? net.minecraft.world.InteractionHand.MAIN_HAND : net.minecraft.world.InteractionHand.OFF_HAND);
        for (Player p : victims(level)) {
            double dx = p.getX() - boss.getX();
            double dz = p.getZ() - boss.getZ();
            double dist = Math.sqrt(dx * dx + dz * dz);
            double off = Math.abs(Math.atan2(Math.sin(Math.atan2(dz, dx) - a), Math.cos(Math.atan2(dz, dx) - a)));
            if (dist <= reach && off <= half && Math.abs(p.getY() - groundY) < 2.5) {
                hurt(level, p, n("combo_damage", 8), dir.scale(-1), "combo_hit");
            }
        }
        swing++;
        stat("combo_swing");
        int swings = (int) (broken ? n("broken_combo_swings", 3) : n("combo_swings", 2));
        if (swing >= swings) {
            // A combo does not reset the special-attack timer.
            comboCd = (int) n("combo_cooldown", 30);
            act = Act.NONE;
            cd = Math.max(cd, 10);
            return;
        }
        // Re-aim for the next swing; the new arc is marked before it lands.
        LivingEntity target = boss.getTarget();
        if (target != null) {
            dir = flatTo(target);
        }
        t = 0;
    }

    // ---------------------------------------------------------------- charge

    private double chargeLength() {
        return n("charge_length", 16);
    }

    private double halfWidth() {
        return boss.getBbWidth() / 2.0 + 0.3;
    }

    private void tickChargeWarn(ServerLevel level) {
        int warn = warn(n("charge_windup", 38), n("charge_damage", 12));
        boss.getNavigation().stop();
        boss.setDeltaMovement(0, boss.getDeltaMovement().y, 0);
        face(dir);
        if (t % 8 == 1) {
            level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.RAVAGER_STEP, SoundSource.HOSTILE, 1.0f, 0.8f);
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DIRT.defaultBlockState()), boss.getX(), groundY + 0.1, boss.getZ(), 8, 0.4, 0.1, 0.4, 0.1);
        }
        if (t % 3 == 0 || t == 1) {
            drawChargeLane(level);
        }
        if (t >= warn) {
            level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.0f, 1.2f);
            chargeTicks = (int) (chargeLength() / n("charge_speed", 0.9));
            begin(Act.CHARGE);
            stat("charge_start");
        }
    }

    private void drawChargeLane(ServerLevel level) {
        Telegraph.lane(level, origin.add(0, 0.1, 0), origin.add(dir.scale(chargeLength())).add(0, 0.1, 0), halfWidth(), Telegraph.WARN);
    }

    private void tickCharge(ServerLevel level) {
        double speed = n("charge_speed", 0.9);
        if (t % 3 == 0) {
            drawChargeLane(level);
        }
        face(dir);
        boss.setDeltaMovement(dir.x * speed, boss.getDeltaMovement().y, dir.z * speed);
        boss.hurtMarked = true;
        for (Player p : victims(level)) {
            if (!hitThisAct.contains(p.getUUID()) && boss.getBoundingBox().inflate(0.4, 0.2, 0.4).intersects(p.getBoundingBox())) {
                hitThisAct.add(p.getUUID());
                hurt(level, p, n("charge_damage", 12), dir.scale(-1.5), "charge_hit");
            }
        }
        boolean wall = boss.horizontalCollision && t > 3;
        if (wall || t >= chargeTicks) {
            boss.setDeltaMovement(Vec3.ZERO);
            if (wall) {
                level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 0.8f, 0.6f);
                stunFor = (int) n("wall_stun_ticks", 60);
                begin(Act.STUN);
                stat("charge_wall");
            } else {
                begin(Act.RECOVER);
            }
            stat("charge_done");
        }
    }

    private void tickStun(ServerLevel level) {
        boss.getNavigation().stop();
        boss.setDeltaMovement(0, boss.getDeltaMovement().y, 0);
        if (t % 6 == 0) {
            level.sendParticles(ParticleTypes.CRIT, boss.getX(), boss.getEyeY() + 0.5, boss.getZ(), 5, 0.4, 0.2, 0.4, 0.05);
        }
        if (t >= stunFor) {
            stat("stun_done");
            end();
        }
    }

    private void tickRecover() {
        boss.getNavigation().stop();
        if (t >= (int) n("recover_ticks", 20)) {
            end();
        }
    }

    // ---------------------------------------------------------------- phase 2: slam wave

    private void tickSlamWarn(ServerLevel level) {
        int warn = warn(n("slam_windup", 38), n("slam_damage", 9));
        double len = n("slam_length", 14);
        double hw = n("slam_width", 2.5) / 2;
        boss.getNavigation().stop();
        boss.setDeltaMovement(0, boss.getDeltaMovement().y, 0);
        face(dir);
        if (t == 1) {
            level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 0.8f, 0.7f);
        }
        if (t % 3 == 0 || t == 1) {
            drawSlamLane(level, 0, len, hw);
        }
        if (t >= warn) {
            level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.HOSTILE, 1.0f, 0.6f);
            waveDone = 0;
            begin(Act.SLAM_WAVE);
            stat("slam");
        }
    }

    private void drawSlamLane(ServerLevel level, double from, double len, double hw) {
        Vec3 start = new Vec3(origin.x, groundY + 0.1, origin.z);
        Telegraph.lane(level, start.add(dir.scale(from)), start.add(dir.scale(len)), hw, Telegraph.WARN);
    }

    private void tickSlamWave(ServerLevel level) {
        double len = n("slam_length", 14);
        double hw = n("slam_width", 2.5) / 2;
        double prev = waveDone;
        if (t % 3 == 0 && len - waveDone > 1.0) {
            // the stretch the wave has not reached yet stays marked
            drawSlamLane(level, waveDone, len, hw);
        }
        waveDone = Math.min(len, waveDone + n("slam_wave_speed", 0.8));
        Vec3 front = new Vec3(origin.x, groundY, origin.z).add(dir.scale(waveDone));
        level.sendParticles(ParticleTypes.MYCELIUM, front.x, groundY + 0.2, front.z, 10, hw * 0.6, 0.1, hw * 0.6, 0.02);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MYCELIUM.defaultBlockState()), front.x, groundY + 0.15, front.z, 6, hw * 0.5, 0.1, hw * 0.5, 0.1);
        for (Player p : victims(level)) {
            if (hitThisAct.contains(p.getUUID())) {
                continue;
            }
            Vec3 rel = new Vec3(p.getX() - origin.x, 0, p.getZ() - origin.z);
            double along = rel.dot(dir);
            double lateral = Math.abs(rel.x * -dir.z + rel.z * dir.x);
            if (along >= prev - 0.5 && along <= waveDone + 0.5 && lateral <= hw && p.getY() - groundY < 1.0 && p.getY() - groundY > -1.5) {
                hitThisAct.add(p.getUUID());
                hurt(level, p, n("slam_damage", 9), null, "slam_hit");
                p.push(0, 0.5, 0);
                p.hurtMarked = true;
            }
        }
        if (waveDone >= len) {
            begin(Act.RECOVER);
        }
    }

    // ---------------------------------------------------------------- phase 2: low sweep (jump it)

    private void tickSweepWarn(ServerLevel level) {
        int warn = warn(n("sweep_windup", 32), n("sweep_damage", 8));
        double r = n("sweep_radius", 4.5);
        boss.getNavigation().stop();
        boss.setDeltaMovement(0, boss.getDeltaMovement().y, 0);
        if (t == 1) {
            level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.RAVAGER_ATTACK, SoundSource.HOSTILE, 1.0f, 0.6f);
        }
        if (t % 2 == 0 || t == 1) {
            Telegraph.circle(level, new Vec3(boss.getX(), groundY, boss.getZ()), r, (double) t / warn, Telegraph.WARN);
        }
        if (t >= warn) {
            begin(Act.SWEEP);
            stat("sweep");
        }
    }

    private void tickSweep(ServerLevel level) {
        double r = n("sweep_radius", 4.5);
        int spin = (int) n("sweep_ticks", 6);
        boss.setYRot(boss.getYRot() + 360f / spin);
        boss.setYBodyRot(boss.getYRot());
        if (t == 1) {
            level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1.2f, 0.5f);
        }
        double a = Math.toRadians(boss.getYRot() + 90);
        level.sendParticles(ParticleTypes.SWEEP_ATTACK, boss.getX() + Math.cos(a) * r * 0.6, groundY + 0.4, boss.getZ() + Math.sin(a) * r * 0.6, 1, 0, 0, 0, 0);
        for (Player p : victims(level)) {
            if (hitThisAct.contains(p.getUUID())) {
                continue;
            }
            double dx = p.getX() - boss.getX();
            double dz = p.getZ() - boss.getZ();
            double lift = p.getY() - groundY;
            if (Math.sqrt(dx * dx + dz * dz) <= r && lift < n("sweep_clear_height", 0.6) && lift > -1.5) {
                hitThisAct.add(p.getUUID());
                hurt(level, p, n("sweep_damage", 8), new Vec3(-dx, 0, -dz).normalize(), "sweep_hit");
            } else if (Math.sqrt(dx * dx + dz * dz) <= r && lift >= n("sweep_clear_height", 0.6)) {
                stat("sweep_jumped");
            }
        }
        if (t >= spin) {
            begin(Act.RECOVER);
        }
    }

    // ---------------------------------------------------------------- Expert: broken axe

    private void tickBreak(ServerLevel level) {
        int total = (int) n("break_ticks", 40);
        boss.getNavigation().stop();
        boss.setDeltaMovement(0, boss.getDeltaMovement().y, 0);
        if (t == 1) {
            boss.addTag(MinoshroomRework.TAG_UNTOUCHABLE);
            Telegraph.phase(level, boss);
            level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 1.2f, 0.5f);
        }
        if (t >= total) {
            ItemStack axe = boss.getMainHandItem();
            if (!axe.isEmpty()) {
                level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, axe.getItem()), boss.getX(), boss.getY() + 1.6, boss.getZ(), 30, 0.5, 0.4, 0.5, 0.15);
                if (boss.getOffhandItem().isEmpty()) {
                    // Second half in the off hand. It never drops, so the loot stays as it was.
                    boss.setItemSlot(EquipmentSlot.OFFHAND, axe.copy());
                    boss.setDropChance(EquipmentSlot.OFFHAND, 0f);
                }
            }
            level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.HOSTILE, 1.2f, 1.4f);
            boss.removeTag(MinoshroomRework.TAG_UNTOUCHABLE);
            boss.addTag(MinoshroomRework.TAG_BROKEN);
            broken = true;
            lastAttack = Act.NONE;
            stat("broken");
            act = Act.NONE;
            cd = 20;
            comboCd = 0;
        }
    }

    private void tickCry(ServerLevel level) {
        // the war cry is the whirlwind's wind-up: its ring is the whirl's reach
        int warn = warn(n("cry_ticks", 38), n("whirl_damage", 5));
        double r = n("whirl_radius", 2.5);
        boss.getNavigation().stop();
        boss.setDeltaMovement(0, boss.getDeltaMovement().y, 0);
        if (t == 1) {
            level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.5f, 0.8f);
        }
        if (t % 2 == 0 || t == 1) {
            Telegraph.circle(level, new Vec3(boss.getX(), groundY, boss.getZ()), r, (double) t / warn, Telegraph.WARN);
        }
        if (t >= warn) {
            whirlHitAt.clear();
            begin(Act.WHIRL);
            stat("whirl_start");
        }
    }

    private void tickWhirl(ServerLevel level) {
        double r = n("whirl_radius", 2.5);
        int total = (int) n("whirl_ticks", 80);
        LivingEntity target = boss.getTarget();
        if (target != null) {
            Vec3 want = flatTo(target);
            double cur = Math.atan2(dir.z, dir.x);
            double aim = Math.atan2(want.z, want.x);
            double diff = Math.atan2(Math.sin(aim - cur), Math.cos(aim - cur));
            double turn = n("whirl_turn", 0.08);
            cur += Math.max(-turn, Math.min(turn, diff));
            dir = new Vec3(Math.cos(cur), 0, Math.sin(cur));
        }
        double speed = n("whirl_speed", 0.3);
        boss.setDeltaMovement(dir.x * speed, boss.getDeltaMovement().y, dir.z * speed);
        boss.hurtMarked = true;
        boss.setYRot(boss.getYRot() + 40f);
        boss.setYBodyRot(boss.getYRot());
        groundY = boss.getY();
        if (t % 2 == 0) {
            Telegraph.circle(level, boss.position(), r, 1.0, Telegraph.WARN);
        }
        if (t % 5 == 0) {
            level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 0.8f, 0.7f);
            level.sendParticles(ParticleTypes.SWEEP_ATTACK, boss.getX(), boss.getY() + 1, boss.getZ(), 2, r * 0.4, 0.2, r * 0.4, 0);
        }
        int gap = (int) n("whirl_hit_interval", 10);
        for (Player p : victims(level)) {
            double dx = p.getX() - boss.getX();
            double dz = p.getZ() - boss.getZ();
            if (Math.sqrt(dx * dx + dz * dz) > r || Math.abs(p.getY() - boss.getY()) > 2.5) {
                continue;
            }
            Integer last = whirlHitAt.get(p.getUUID());
            if (last == null || t - last >= gap) {
                whirlHitAt.put(p.getUUID(), t);
                hurt(level, p, n("whirl_damage", 5), new Vec3(-dx, 0, -dz).normalize(), "whirl_hit");
            }
        }
        if (t >= total || (boss.horizontalCollision && t > 10)) {
            boss.setDeltaMovement(Vec3.ZERO);
            stunFor = (int) n("whirl_dizzy_ticks", 40);
            begin(Act.STUN);
            stat("whirl_done");
        }
    }
}
