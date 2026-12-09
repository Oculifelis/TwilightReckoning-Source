package dev.twilightreckoning.boss.snowqueen;

import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.boss.BossRework;
import dev.twilightreckoning.boss.BossTuning;
import dev.twilightreckoning.boss.Telegraph;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import twilightforest.entity.boss.SnowQueen;
import twilightforest.entity.boss.SnowQueenIceShield;
import twilightforest.entity.ai.goal.HoverBeamGoal;
import twilightforest.entity.ai.goal.HoverThenDropGoal;

/**
 * Replaces the Snow Queen's hover-drop, breath beam and melee goals with one fight goal: marked ice beams that sweep
 * along a line, ice mirrors that split her into decoys in form 2, a blizzard with calm lanes in form 3, and the Expert
 * mirror prison. TF's entity, ice shields, ice crystal summons and summon/drop/beam phase cycle, targeting, home area,
 * loot and spawner stay as they are. Her ice shields still push but no longer hurt: all of her damage is the goal's own
 * marked hits.
 */
public final class SnowQueenRework implements BossRework<SnowQueen> {
    public static final String NAME = "snow_queen";
    public static final String TAG_REWORKED = "tr_snow_queen";
    public static final String TAG_UNTOUCHABLE = "tr_untouchable";
    public static final String TAG_DECOY = "tr_snow_queen_decoy";
    public static final String TAG_PRISON = "tr_snow_queen_prison";
    /** Set while TF's summon phase has ice crystals still to come: the Queen takes no hits then. */
    public static final String TAG_WARD = "tr_snow_queen_ward";
    /** Saved with the queen once her summon phase is over, so a reload does not replay it. */
    public static final String TAG_WARD_DONE = "tr_snow_queen_ward_done";
    /** Ticks each warded Queen has spent warded with a target, held against summon_ward_max_ticks. */
    private static final Map<UUID, Integer> WARD_TICKS = new ConcurrentHashMap<>();
    /** Decoys made in this server run. A decoy loaded from a save is a leftover and is removed. */
    static final Set<UUID> LIVE_DECOYS = ConcurrentHashMap.newKeySet();

    @Override
    public Identifier target() {
        return Identifier.fromNamespaceAndPath("twilightforest", "snow_queen");
    }

    @Override
    public String tuningName() {
        return NAME;
    }

    @Override
    public void apply(SnowQueen boss) {
        if (boss.entityTags().contains(TAG_DECOY)) {
            if (!LIVE_DECOYS.contains(boss.getUUID())) {
                boss.discard();
            }
            return;
        }
        if (boss.goalSelector.getAvailableGoals().stream().anyMatch(w -> w.getGoal() instanceof SnowQueenFightGoal)) {
            return;
        }
        boss.addTag(TAG_REWORKED);
        boss.goalSelector.removeAllGoals(g -> g instanceof HoverThenDropGoal || g instanceof HoverBeamGoal || g instanceof MeleeAttackGoal);
        // Priority 0, ahead of TF's summon goal (1): the summon goal only takes over while ice crystals are still to come.
        boss.goalSelector.addGoal(0, new SnowQueenFightGoal(boss));
        TwilightReckoning.LOG.info("Snow Queen fight rework applied");
    }

    private static SnowQueen owner(Entity e) {
        if (e instanceof SnowQueenIceShield shield && shield.getParent() instanceof SnowQueen q) {
            e = q;
        }
        return e instanceof SnowQueen q && (q.entityTags().contains(TAG_REWORKED) || q.entityTags().contains(TAG_DECOY)) ? q : null;
    }

    static SnowQueenFightGoal goal(SnowQueen q) {
        return q.goalSelector.getAvailableGoals().stream()
                .filter(w -> w.getGoal() instanceof SnowQueenFightGoal)
                .map(w -> (SnowQueenFightGoal) w.getGoal())
                .findFirst().orElse(null);
    }

    /**
     * Blocks the ice shields' contact hits (all her damage comes from the goal's marked attacks), keeps decoys from
     * dying (a kill command removes them instead, so no loot), and tells the goal when the real Queen is hit.
     */
    @SubscribeEvent
    public static void onIncoming(LivingIncomingDamageEvent event) {
        SnowQueen attacker = owner(event.getSource().getEntity());
        if (attacker != null && !SnowQueenFightGoal.dealing) {
            event.setCanceled(true);
            SnowQueenFightGoal.STATS.merge("tf_damage_blocked", 1, Integer::sum);
            return;
        }
        Entity hit = event.getEntity();
        if (hit instanceof SnowQueen q && q.entityTags().contains(TAG_DECOY)) {
            event.setCanceled(true);
            if (event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
                q.discard();
                return;
            }
            if (q.level() instanceof ServerLevel level) {
                level.sendParticles(ParticleTypes.END_ROD, q.getX(), q.getY() + q.getBbHeight() * 0.6, q.getZ(), 6, 0.3, 0.4, 0.3, 0.02);
            }
            SnowQueenFightGoal.STATS.merge("decoy_hit_ignored", 1, Integer::sum);
            return;
        }
        if (hit instanceof SnowQueen q && q.entityTags().contains(TAG_REWORKED) && q.entityTags().contains(TAG_WARD)
                && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            event.setCanceled(true);
            if (q.level() instanceof ServerLevel level) {
                level.sendParticles(ParticleTypes.SNOWFLAKE, q.getX(), q.getY() + q.getBbHeight() * 0.6, q.getZ(), 10, 0.4, 0.5, 0.4, 0.05);
                level.playSound(null, q.getX(), q.getY(), q.getZ(), SoundEvents.AMETHYST_BLOCK_HIT, SoundSource.HOSTILE, 1.0f, 1.4f);
            }
            SnowQueenFightGoal.STATS.merge("ward_blocked", 1, Integer::sum);
            return;
        }
        if (hit instanceof SnowQueen q && q.entityTags().contains(TAG_REWORKED)) {
            SnowQueenFightGoal g = goal(q);
            if (g != null) {
                g.onHurt(event);
            }
        }
    }

    /**
     * The summon ward: while TF's summon phase still has ice crystals to call, the Queen cannot be hurt. A frost ring
     * and chime mark it going up, a shatter marks it going down, and a faint shimmer shows while it holds. After
     * summon_ward_max_ticks with a target the summon phase is cut short so the fight never stalls.
     */
    @SubscribeEvent
    public static void onTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof SnowQueen q) || !(q.level() instanceof ServerLevel level) || !q.entityTags().contains(TAG_REWORKED)) {
            return;
        }
        boolean warded = q.entityTags().contains(TAG_WARD);
        if (q.entityTags().contains(TAG_WARD_DONE) && q.getCurrentPhase() == SnowQueen.Phase.SUMMON && q.getSummonsRemaining() > 0) {
            // Twilight Forest does not save the summon count, so a reloaded queen would start her summons over.
            q.setSummonsRemaining(0);
        }
        boolean want = BossTuning.num(NAME, "summon_ward", 1) > 0 && q.isAlive()
                && q.getCurrentPhase() == SnowQueen.Phase.SUMMON && q.getSummonsRemaining() > 0;
        if (want && q.getTarget() != null) {
            int t = WARD_TICKS.merge(q.getUUID(), 1, Integer::sum);
            if (t > BossTuning.integer(NAME, "summon_ward_max_ticks", 600)) {
                q.setSummonsRemaining(0);
                SnowQueenFightGoal.STATS.merge("ward_timed_out", 1, Integer::sum);
                want = false;
            }
        }
        Vec3 c = q.position();
        if (want && !warded) {
            q.addTag(TAG_WARD);
            Telegraph.burst(level, c, 3.0, Telegraph.RUNE);
            level.sendParticles(ParticleTypes.SNOWFLAKE, c.x, c.y + q.getBbHeight() * 0.5, c.z, 40, 1.2, 1.0, 1.2, 0.08);
            level.playSound(null, c.x, c.y, c.z, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 2.0f, 0.8f);
            SnowQueenFightGoal.STATS.merge("ward_up", 1, Integer::sum);
        } else if (!want && warded) {
            q.removeTag(TAG_WARD);
            q.addTag(TAG_WARD_DONE);
            WARD_TICKS.remove(q.getUUID());
            level.sendParticles(ParticleTypes.ITEM_SNOWBALL, c.x, c.y + q.getBbHeight() * 0.5, c.z, 40, 1.0, 1.0, 1.0, 0.2);
            level.sendParticles(ParticleTypes.CLOUD, c.x, c.y + q.getBbHeight() * 0.5, c.z, 16, 0.8, 0.8, 0.8, 0.05);
            level.playSound(null, c.x, c.y, c.z, SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 2.0f, 0.7f);
            SnowQueenFightGoal.STATS.merge("ward_down", 1, Integer::sum);
        } else if (warded && q.tickCount % 4 == 0) {
            level.sendParticles(ParticleTypes.SNOWFLAKE, c.x, c.y + q.getBbHeight() * 0.5, c.z, 3, 0.6, 0.8, 0.6, 0.01);
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof SnowQueen q && q.entityTags().contains(TAG_REWORKED)) {
            SnowQueenFightGoal g = goal(q);
            if (g != null) {
                g.cleanup();
            }
        }
    }

    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent event) {
        if (event.getEntity() instanceof SnowQueen q) {
            if (q.entityTags().contains(TAG_DECOY)) {
                LIVE_DECOYS.remove(q.getUUID());
            } else if (q.entityTags().contains(TAG_REWORKED) && !event.getLevel().isClientSide()) {
                WARD_TICKS.remove(q.getUUID());
                SnowQueenFightGoal g = goal(q);
                if (g != null) {
                    g.cleanup();
                }
            }
        }
    }
}
