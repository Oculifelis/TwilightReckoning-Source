package dev.twilightreckoning.boss.hydra;

import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.boss.BossRework;
import net.minecraft.resources.Identifier;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import twilightforest.entity.boss.Hydra;
import twilightforest.entity.boss.HydraPart;

/**
 * Replaces the Hydra's attacks: marked fire cones, bite lanes and mortar circles, stumps that regrow unless burned,
 * a body that fights alone once every head is gone, and an Expert last head. The Hydra has no TF goals to remove:
 * its heads are held out of TF's own attack states by the fight goal instead.
 */
public final class HydraRework implements BossRework<Hydra> {
    public static final String NAME = "hydra";
    public static final String TAG_REWORKED = "tr_hydra";
    public static final String TAG_PHASE2 = "tr_hydra_phase2";
    public static final String TAG_BODY = "tr_hydra_body";
    public static final String TAG_LAST = "tr_hydra_last";

    @Override
    public Identifier target() {
        return Identifier.fromNamespaceAndPath("twilightforest", "hydra");
    }

    @Override
    public String tuningName() {
        return NAME;
    }

    @Override
    public void apply(Hydra boss) {
        if (boss.goalSelector.getAvailableGoals().stream().anyMatch(w -> w.getGoal() instanceof HydraFightGoal)) {
            return;
        }
        boss.addTag(TAG_REWORKED);
        boss.goalSelector.addGoal(1, new HydraFightGoal(boss));
        TwilightReckoning.LOG.info("Hydra fight rework applied");
    }

    private static Hydra reworked(Entity e) {
        if (e instanceof HydraPart part && part.getParent() instanceof Hydra h) {
            e = h;
        }
        return e instanceof Hydra h && h.entityTags().contains(TAG_REWORKED) ? h : null;
    }

    private static HydraFightGoal goal(Hydra h) {
        return h.goalSelector.getAvailableGoals().stream()
                .filter(w -> w.getGoal() instanceof HydraFightGoal)
                .map(w -> (HydraFightGoal) w.getGoal())
                .findFirst().orElse(null);
    }

    /** Blocks TF's own Hydra bite and fire damage (the rework deals its own), and routes hits on the Hydra to the goal. */
    @SubscribeEvent
    public static void onIncoming(LivingIncomingDamageEvent event) {
        DamageSource src = event.getSource();
        if (src.getEntity() != null && reworked(src.getEntity()) != null
                && src.typeHolder().unwrapKey().map(k -> k.identifier().getNamespace().equals("twilightforest")).orElse(false)) {
            event.setCanceled(true);
            HydraFightGoal.STATS.merge("tf_damage_blocked", 1, Integer::sum);
            return;
        }
        Hydra h = reworked(event.getEntity());
        if (h != null) {
            HydraFightGoal g = goal(h);
            if (g != null) {
                g.onHurt(event);
            }
        }
    }
}
