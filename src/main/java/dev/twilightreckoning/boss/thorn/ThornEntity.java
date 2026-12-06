package dev.twilightreckoning.boss.thorn;

import dev.twilightreckoning.boss.BossTuning;
import dev.twilightreckoning.boss.newboss.NewBossEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * Thorn, the spirit of the Thornlands. It glides a little above the floor, never walks, and fights with brambles and
 * slashes; see {@link ThornFightGoal}.
 */
public final class ThornEntity extends NewBossEntity {
    public static final String NAME = "thorn";
    public static final int F_WALLS = 1;
    public static final int F_DANCE = 2;
    private static final int F_TUNED = 1 << 30;

    private ThornFightGoal fight;

    public ThornEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level, BossEvent.BossBarColor.RED);
        setNoGravity(true);
    }

    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 300.0)
                .add(Attributes.ARMOR, 6.0)
                .add(Attributes.ATTACK_DAMAGE, 6.0)
                .add(Attributes.FOLLOW_RANGE, 48.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.MOVEMENT_SPEED, 0.3);
    }

    @Override
    public String tuningName() {
        return NAME;
    }

    @Override
    protected void registerGoals() {
        fight = new ThornFightGoal(this);
        goalSelector.addGoal(1, fight);
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, false));
    }

    public ThornFightGoal fight() {
        return fight;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        if (!flag(F_TUNED)) {
            setFlag(F_TUNED, true);
            double hp = BossTuning.num(NAME, "max_health", 300);
            getAttribute(Attributes.MAX_HEALTH).setBaseValue(hp);
            setHealth((float) hp);
        }
        super.customServerAiStep(level);
    }

    @Override
    public boolean isPushable() {
        return false;
    }
}
