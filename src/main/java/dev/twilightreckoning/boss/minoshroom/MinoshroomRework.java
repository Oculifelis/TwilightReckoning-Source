package dev.twilightreckoning.boss.minoshroom;

import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.boss.BossRework;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import twilightforest.entity.ai.goal.ChargeAttackGoal;
import twilightforest.entity.ai.goal.GroundAttackGoal;
import twilightforest.entity.boss.Minoshroom;

/** Replaces the Minoshroom's attacks: wound-up axe combos, a wall-stun charge, slam waves, a jumpable sweep, and an Expert broken-axe stand. */
public final class MinoshroomRework implements BossRework<Minoshroom> {
    public static final String NAME = "minoshroom";
    public static final String TAG_BROKEN = "tr_minoshroom_broken";
    public static final String TAG_UNTOUCHABLE = "tr_untouchable";

    @Override
    public Identifier target() {
        return Identifier.fromNamespaceAndPath("twilightforest", "minoshroom");
    }

    @Override
    public String tuningName() {
        return NAME;
    }

    @Override
    public void apply(Minoshroom boss) {
        if (boss.goalSelector.getAvailableGoals().stream().anyMatch(w -> w.getGoal() instanceof MinoshroomFightGoal)) {
            return;
        }
        boss.goalSelector.removeAllGoals(g -> g instanceof MeleeAttackGoal || g instanceof ChargeAttackGoal || g instanceof GroundAttackGoal);
        boss.goalSelector.addGoal(1, new MinoshroomFightGoal(boss));
        TwilightReckoning.LOG.info("Minoshroom fight rework applied");
    }
}
