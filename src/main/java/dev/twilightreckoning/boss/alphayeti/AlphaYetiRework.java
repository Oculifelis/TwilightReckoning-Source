package dev.twilightreckoning.boss.alphayeti;

import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.boss.BossRework;
import dev.twilightreckoning.boss.BossTuning;
import java.lang.reflect.Field;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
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
    private static Field canRampage;
    private static boolean canRampageMissing;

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

    /**
     * Twilight Forest's Alpha Yeti shrugs off arrows and other projectiles until it has been hit once since its last rest
     * (its "can rampage" flag). This fight has no TF rampage, so with projectiles_always_hurt on the flag is held up and
     * projectiles always land.
     */
    static void openToProjectiles(AlphaYeti yeti) {
        if (BossTuning.num(NAME, "projectiles_always_hurt", 1) <= 0 || canRampageMissing) {
            return;
        }
        try {
            if (canRampage == null) {
                canRampage = AlphaYeti.class.getDeclaredField("canRampage");
                canRampage.setAccessible(true);
            }
            canRampage.setBoolean(yeti, true);
        } catch (ReflectiveOperationException | RuntimeException e) {
            canRampageMissing = true;
            TwilightReckoning.LOG.warn("Alpha Yeti projectile fix unavailable: {}", e.toString());
        }
    }

    @SubscribeEvent
    public static void onTick(EntityTickEvent.Post event) {
        if (event.getEntity() instanceof AlphaYeti yeti && !yeti.level().isClientSide()) {
            openToProjectiles(yeti);
        }
    }

    @SubscribeEvent
    public static void onImpact(ProjectileImpactEvent event) {
        if (event.getRayTraceResult() instanceof EntityHitResult hit && hit.getEntity() instanceof AlphaYeti yeti && !yeti.level().isClientSide()) {
            openToProjectiles(yeti);
        }
    }
}
