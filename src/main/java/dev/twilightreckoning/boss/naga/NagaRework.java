package dev.twilightreckoning.boss.naga;

import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.boss.BossRework;
import net.minecraft.resources.Identifier;
import twilightforest.entity.ai.goal.NagaMovementPattern;
import twilightforest.entity.ai.goal.SimplifiedAttackGoal;
import twilightforest.entity.boss.Naga;

/** Replaces the Naga's movement pattern: rattle-warned charge, burrow, encircling rush, and an Expert skin-shed. */
public final class NagaRework implements BossRework<Naga> {
    public static final String NAME = "naga";
    public static final String TAG_BURROWED = "tr_naga_burrowed";
    public static final String TAG_SHED = "tr_naga_shed";
    public static final String TAG_UNTOUCHABLE = "tr_untouchable";

    @Override
    public Identifier target() {
        return Identifier.fromNamespaceAndPath("twilightforest", "naga");
    }

    @Override
    public String tuningName() {
        return NAME;
    }

    @Override
    public void apply(Naga naga) {
        if (naga.goalSelector.getAvailableGoals().stream().anyMatch(w -> w.getGoal() instanceof NagaFightGoal)) {
            return;
        }
        naga.goalSelector.removeAllGoals(g -> g instanceof NagaMovementPattern || g instanceof SimplifiedAttackGoal);
        naga.goalSelector.addGoal(1, new NagaFightGoal(naga));
        TwilightReckoning.LOG.info("Naga fight rework applied");
    }
}
