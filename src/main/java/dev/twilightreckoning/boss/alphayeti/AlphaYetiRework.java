package dev.twilightreckoning.boss.alphayeti;

import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.boss.BossRework;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import twilightforest.entity.ai.goal.YetiRampageGoal;
import twilightforest.entity.ai.goal.YetiTiredGoal;
import twilightforest.entity.boss.AlphaYeti;

/**
 * Replaces the Alpha Yeti's ice bomb volley, grab-and-throw, rampage and tired goals with one fight goal: marked claw
 * swipes, marked ice bomb circles, a jumpable slam ring, a marked rampage charge that tires it out on a wall, icicle
 * falls in phase 2, a snow avalanche with a marked gap in phase 3, and an Expert whiteout. TF's entity, targeting,
 * wander and look goals, loot and spawner stay as they are.
 */
public final class AlphaYetiRework implements BossRework<AlphaYeti> {
    public static final String NAME = "alpha_yeti";
    public static final String TAG_UNTOUCHABLE = "tr_untouchable";
    public static final String TAG_WHITEOUT = "tr_alpha_yeti_whiteout";

    @Override
    public Identifier target() {
        return Identifier.fromNamespaceAndPath("twilightforest", "alpha_yeti");
    }

    @Override
    public String tuningName() {
        return NAME;
    }

    @Override
    public void apply(AlphaYeti boss) {
        if (boss.goalSelector.getAvailableGoals().stream().anyMatch(w -> w.getGoal() instanceof AlphaYetiFightGoal)) {
            return;
        }
        // The grab-and-throw goal is a MeleeAttackGoal; the ice bomb volley is a RangedAttackGoal.
        boss.goalSelector.removeAllGoals(g -> g instanceof RangedAttackGoal || g instanceof MeleeAttackGoal
                || g instanceof YetiRampageGoal || g instanceof YetiTiredGoal);
        boss.goalSelector.addGoal(1, new AlphaYetiFightGoal(boss));
        TwilightReckoning.LOG.info("Alpha Yeti fight rework applied");
    }
}
