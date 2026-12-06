package dev.twilightreckoning.boss.snowqueen;

import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.boss.BossRework;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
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
        if (hit instanceof SnowQueen q && q.entityTags().contains(TAG_REWORKED)) {
            SnowQueenFightGoal g = goal(q);
            if (g != null) {
                g.onHurt(event);
            }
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
                SnowQueenFightGoal g = goal(q);
                if (g != null) {
                    g.cleanup();
                }
            }
        }
    }
}
