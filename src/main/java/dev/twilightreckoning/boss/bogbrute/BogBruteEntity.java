package dev.twilightreckoning.boss.bogbrute;

import dev.twilightreckoning.boss.BossTuning;
import dev.twilightreckoning.boss.newboss.NewBossEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * The bog brute of the Fire Swamp ruin: a stitched giant that wades out of the bog. See {@link BogBruteFightGoal}.
 */
public final class BogBruteEntity extends NewBossEntity {
    public static final String NAME = "bog_brute";
    public static final String TAG_HELPER = "tr_bog_helper";
    public static final int F_BURST = 1;
    public static final int F_TORN = 2;
    private static final int F_TUNED = 1 << 30;

    private BogBruteFightGoal fight;

    public BogBruteEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level, BossEvent.BossBarColor.YELLOW);
    }

    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 260.0)
                .add(Attributes.ARMOR, 8.0)
                .add(Attributes.ATTACK_DAMAGE, 8.0)
                .add(Attributes.FOLLOW_RANGE, 48.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.STEP_HEIGHT, 1.1)
                .add(Attributes.MOVEMENT_SPEED, 0.24);
    }

    @Override
    public String tuningName() {
        return NAME;
    }

    @Override
    protected void registerGoals() {
        fight = new BogBruteFightGoal(this);
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, fight);
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, false));
    }

    public BogBruteFightGoal fight() {
        return fight;
    }

    @Override
    protected boolean holdsUntouchable() {
        return fight != null && fight.isBursting() && running(fight);
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        if (!flag(F_TUNED)) {
            setFlag(F_TUNED, true);
            double hp = BossTuning.num(NAME, "max_health", 260);
            getAttribute(Attributes.MAX_HEALTH).setBaseValue(hp);
            setHealth((float) hp);
        }
        super.customServerAiStep(level);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    /** The fight is over: the helpers sink back into the bog. */
    @Override
    public void onRemoval(Entity.RemovalReason reason) {
        if (reason.shouldDestroy() && level() instanceof ServerLevel level && fight != null) {
            fight.clearHelpers(level);
        }
        super.onRemoval(reason);
    }
}
