package dev.twilightreckoning.boss.lich;

import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.boss.BossRework;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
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
                || g instanceof MeleeAttackGoal);
        if (lich.isShadowClone()) {
            lich.goalSelector.addGoal(1, new LichCloneGoal(lich));
        } else {
            if (!lich.entityTags().contains(TAG_SKULL) && lich.removeTag(TAG_UNTOUCHABLE)) {
                lich.setNoGravity(false);
                lich.setTeleportInvisibility(0);
            }
            lich.goalSelector.addGoal(1, new LichFightGoal(lich));
        }
        TwilightReckoning.LOG.info("Lich fight rework applied (clone: {})", lich.isShadowClone());
    }
}
