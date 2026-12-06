package dev.twilightreckoning.boss.dread;

import dev.twilightreckoning.boss.AnimClock;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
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
 * comes from a marked attack. The move it is making is synced so the model can wind up each attack in step with its marks.
 */
public class DreadEntity extends PlateauBoss {
    private static final EntityDataAccessor<Byte> ANIM = SynchedEntityData.defineId(DreadEntity.class, EntityDataSerializers.BYTE);
    public final AnimClock animClock = new AnimClock();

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
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ANIM, (byte) 0);
    }

    /** The fight move now running, as the ordinal of the fight goal's move list. */
    public int anim() {
        return entityData.get(ANIM);
    }

    void setAnim(int anim) {
        if (anim() != anim) {
            entityData.set(ANIM, (byte) anim);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            animClock.tick(anim(), tickCount);
        }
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
