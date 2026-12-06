package dev.twilightreckoning.boss.urghast;

import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.boss.BossRework;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import twilightforest.entity.ai.goal.UrGhastAttackGoal;
import twilightforest.entity.ai.goal.UrGhastFlightGoal;
import twilightforest.entity.boss.UrGhast;

/**
 * Replaces the Ur-Ghast's trap-circuit flight, its fireball spit and its sight-based targeting with one fight goal:
 * marked ember barrages, tear lanes, breath wedges, fire pillars and body dives, health-tied tantrums with a marked
 * safe sector, a lower tower phase, and an Expert last grief. TF's entity, look goal, ghast traps, loot and spawner
 * stay as they are.
 */
public final class UrGhastRework implements BossRework<UrGhast> {
    public static final String NAME = "ur_ghast";
    public static final String TAG_UNTOUCHABLE = "tr_untouchable";
    public static final String TAG_TANTRUM1 = "tr_urghast_tantrum1";
    public static final String TAG_TANTRUM2 = "tr_urghast_tantrum2";
    public static final String TAG_GRIEF = "tr_urghast_grief";

    @Override
    public Identifier target() {
        return Identifier.fromNamespaceAndPath("twilightforest", "ur_ghast");
    }

    @Override
    public String tuningName() {
        return NAME;
    }

    @Override
    public void apply(UrGhast boss) {
        if (boss.goalSelector.getAvailableGoals().stream().anyMatch(w -> w.getGoal() instanceof UrGhastFightGoal)) {
            return;
        }
        boss.goalSelector.removeAllGoals(g -> g instanceof UrGhastFlightGoal || g instanceof UrGhastAttackGoal);
        // TF's target goal drops a player it cannot see; the fight goal holds the target itself.
        boss.targetSelector.removeAllGoals(g -> g instanceof NearestAttackableTargetGoal<?>);
        boss.goalSelector.addGoal(1, new UrGhastFightGoal(boss));
        TwilightReckoning.LOG.info("Ur-Ghast fight rework applied");
    }
}
