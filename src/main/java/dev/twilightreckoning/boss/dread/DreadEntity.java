package dev.twilightreckoning.boss.dread;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import twilightforest.entity.boss.PlateauBoss;

/**
 * The Dread, boss of the Final Castle. Built on Twilight Forest's Final Castle boss base (home in the castle, boss bar,
 * death chest, castle spawner), with its whole fight in {@link DreadFightGoal}. It has no melee of its own: every hit
 * comes from a marked attack. The look is a stand-in until one is picked; see {@code DreadRenderer}.
 */
public class DreadEntity extends PlateauBoss {
    public DreadEntity(EntityType<? extends DreadEntity> type, Level level) {
        super(type, level);
        this.xpReward = 300;
    }

    public static AttributeSupplier.Builder attributes() {
        return PlateauBoss.registerAttributes()
                .add(Attributes.MAX_HEALTH, 450)
                .add(Attributes.ARMOR, 10)
                .add(Attributes.ATTACK_DAMAGE, 8)
                .add(Attributes.MOVEMENT_SPEED, 0.26)
                .add(Attributes.FOLLOW_RANGE, 48)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new DreadFightGoal(this));
        this.addRestrictionGoals(this, this.goalSelector);
        this.goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 24.0f));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, false));
    }

    @Override
    public int getBossBarColor() {
        return 0x4B2E83;
    }

    /** Pushing would move the chained boss off its anchors' centre. */
    @Override
    public boolean isPushable() {
        return false;
    }
}
