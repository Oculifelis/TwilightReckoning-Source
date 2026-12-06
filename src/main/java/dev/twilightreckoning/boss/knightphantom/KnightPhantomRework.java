package dev.twilightreckoning.boss.knightphantom;

import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.boss.BossRework;
import net.minecraft.resources.Identifier;
import twilightforest.entity.ai.goal.PhantomAttackStartGoal;
import twilightforest.entity.ai.goal.PhantomThrowWeaponGoal;
import twilightforest.entity.ai.goal.PhantomUpdateFormationAndMoveGoal;
import twilightforest.entity.ai.goal.PhantomWatchAndAttackGoal;
import twilightforest.entity.boss.KnightPhantom;

/**
 * Replaces the Knight Phantoms' formation, contact and throw goals with one squad fight: marked lance charges,
 * axe volleys and pick quakes, a phalanx sweep with one open slot, and an Expert last oath with echo charges.
 * TF's entity, numbering, boss bar, loot hand-off and spawner stay as they are.
 */
public final class KnightPhantomRework implements BossRework<KnightPhantom> {
    public static final String NAME = "knight_phantom";
    public static final String TAG_UNTOUCHABLE = "tr_untouchable";
    public static final String TAG_OATH = "tr_knight_oath";
    public static final String TAG_SQUAD = "tr_knight_squad_";

    @Override
    public Identifier target() {
        return Identifier.fromNamespaceAndPath("twilightforest", "knight_phantom");
    }

    @Override
    public String tuningName() {
        return NAME;
    }

    @Override
    public void apply(KnightPhantom boss) {
        if (boss.goalSelector.getAvailableGoals().stream().anyMatch(w -> w.getGoal() instanceof KnightPhantomFightGoal)) {
            return;
        }
        boss.goalSelector.removeAllGoals(g -> g instanceof PhantomWatchAndAttackGoal || g instanceof PhantomUpdateFormationAndMoveGoal
                || g instanceof PhantomAttackStartGoal || g instanceof PhantomThrowWeaponGoal);
        boss.goalSelector.addGoal(1, new KnightPhantomFightGoal(boss));
        TwilightReckoning.LOG.info("Knight Phantom fight rework applied");
    }
}
