package dev.twilightreckoning.boss.lich;

import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.boss.BossRework;
import dev.twilightreckoning.boss.BossTuning;
import net.minecraft.resources.Identifier;
import java.lang.reflect.Field;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import twilightforest.entity.ai.goal.AttemptToGoHomeGoal;
import twilightforest.entity.ai.goal.LichAbsorbMinionsGoal;
import twilightforest.entity.ai.goal.LichMinionsGoal;
import twilightforest.entity.ai.goal.LichPopMobsGoal;
import twilightforest.entity.ai.goal.LichShadowsGoal;
import twilightforest.entity.boss.Lich;

/** Replaces the Lich's spell goals: shielded caster, four-point teleports with clones, helpers and a soul storm, then Expert. */
public final class LichRework implements BossRework<Lich> {
    public static final String NAME = "lich";
    public static final String TAG_UNTOUCHABLE = "tr_untouchable";
    public static final String TAG_P2 = "tr_lich_p2";
    public static final String TAG_SKULL = "tr_lich_skull";
    public static final String TAG_HELPER = "tr_lich_helper";
    public static final String TAG_PHYLACTERY = "tr_phylactery";

    @Override
    public Identifier target() {
        return Identifier.fromNamespaceAndPath("twilightforest", "lich");
    }

    @Override
    public String tuningName() {
        return NAME;
    }

    @Override
    public void apply(Lich lich) {
        if (lich.goalSelector.getAvailableGoals().stream().anyMatch(w -> w.getGoal() instanceof LichFightGoal || w.getGoal() instanceof LichCloneGoal)) {
            return;
        }
        lich.goalSelector.removeAllGoals(g -> g instanceof LichShadowsGoal
                || g instanceof LichMinionsGoal
                || g instanceof LichPopMobsGoal
                || g instanceof LichAbsorbMinionsGoal
                || g instanceof MeleeAttackGoal
                // Twilight Forest's go-home goals sit at priority 0 and teleport the Lich; they would stop the fight goal.
                || g instanceof AttemptToGoHomeGoal);
        if (lich.isShadowClone()) {
            lich.goalSelector.addGoal(0, new LichCloneGoal(lich));
        } else {
            if (!lich.entityTags().contains(TAG_SKULL) && lich.removeTag(TAG_UNTOUCHABLE)) {
                lich.setNoGravity(false);
                lich.setTeleportInvisibility(0);
            }
            boolean beforeLast = !lich.entityTags().contains(TAG_SKULL)
                    && lich.getHealth() > lich.getMaxHealth() * BossTuning.num(NAME, "p3_health", 0.33);
            holdTeleports(lich, lookMinions(beforeLast));
            lich.goalSelector.addGoal(0, new LichFightGoal(lich));
        }
        TwilightReckoning.LOG.info("Lich fight rework applied (clone: {})", lich.isShadowClone());
    }

    /** Minion count to hold: 1 before this fight's phase 3 while hide_last_phase_look is on, else 0. */
    public static int lookMinions(boolean beforeOurPhase3) {
        return beforeOurPhase3 && BossTuning.num(NAME, "hide_last_phase_look", 1) > 0 ? 1 : 0;
    }

    private static final Field HITS_WITHOUT_TELEPORT = hitsField();

    private static Field hitsField() {
        try {
            Field f = Lich.class.getDeclaredField("hitsWithoutTeleport");
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException | RuntimeException e) {
            TwilightReckoning.LOG.warn("Lich hit teleports cannot be held off directly: {}", e.toString());
            return null;
        }
    }

    /**
     * Keeps Twilight Forest's own Lich logic quiet: no minions to summon, and the hit counter that decides a
     * teleport on hit is pushed far below zero so the roll never passes. Called on join and every fight tick.
     */
    public static void holdTeleports(Lich lich) {
        holdTeleports(lich, 0);
    }

    /**
     * Same as {@link #holdTeleports(Lich)}, with the minion count Twilight Forest reads for its phase. One minion "to
     * come" keeps TF's phase at 2, so its red last-phase bar and angry particles stay off. No minion is ever summoned:
     * the minion goals are removed, the deflect tag is emptied, and the teleport roll is held off either way.
     */
    public static void holdTeleports(Lich lich, int minions) {
        if (lich.getMinionsToSummon() != minions) {
            lich.setMinionsToSummon(minions);
        }
        if (HITS_WITHOUT_TELEPORT != null) {
            try {
                HITS_WITHOUT_TELEPORT.setInt(lich, Integer.MIN_VALUE / 2);
            } catch (IllegalAccessException ignored) {
                // The fight goal still snaps the Lich back to its spot.
            }
        }
    }
}
