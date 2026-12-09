package dev.twilightreckoning.boss.naga;

import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.boss.BossRework;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import twilightforest.entity.ai.goal.NagaMovementPattern;
import twilightforest.entity.ai.goal.SimplifiedAttackGoal;
import twilightforest.entity.boss.Naga;

/** Replaces the Naga's movement pattern: rattle-warned charge, burrow, encircling rush, and an Expert skin-shed. */
@EventBusSubscriber(modid = TwilightReckoning.MOD_ID)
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

    /**
     * A reworked Naga only deals the damage its fight goal deals, each after a red warning. Twilight Forest's own body
     * contact damage (every segment hurts on touch) has no warning, so it is cancelled; the body still pushes.
     */
    @SubscribeEvent
    public static void onIncoming(LivingIncomingDamageEvent event) {
        if (event.getSource().getEntity() instanceof Naga naga && !NagaFightGoal.striking
                && naga.goalSelector.getAvailableGoals().stream().anyMatch(w -> w.getGoal() instanceof NagaFightGoal)) {
            event.setCanceled(true);
        }
    }
}
