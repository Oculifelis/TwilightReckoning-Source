package dev.twilightreckoning.boss.keeper;

import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.boss.BossTuning;
import dev.twilightreckoning.boss.newboss.NewBossEntity;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.Vec3;

/**
 * The Keeper of the Hedge Maze. It stalks the maze and only moves while nobody looks at it; see {@link KeeperFightGoal}.
 * The keepsake from the maze chests, used on its altar (the spot it first stood on), ends the fight peacefully with its
 * own reward table instead of the death loot.
 */
public final class KeeperEntity extends NewBossEntity {
    public static final String NAME = "keeper";
    public static final int F_SCREAMED = 1;
    public static final int F_DARK = 2;
    public static final int F_PEACE = 4;
    private static final int F_TUNED = 1 << 30;
    public static final ResourceKey<LootTable> PEACE_LOOT = ResourceKey.create(Registries.LOOT_TABLE,
            Identifier.fromNamespaceAndPath(TwilightReckoning.MOD_ID, "gameplay/keeper_keepsake"));
    private static final EntityDataAccessor<Boolean> STILL = SynchedEntityData.defineId(KeeperEntity.class, EntityDataSerializers.BOOLEAN);

    private KeeperFightGoal fight;

    public KeeperEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level, BossEvent.BossBarColor.GREEN);
    }

    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 160.0)
                .add(Attributes.ARMOR, 4.0)
                .add(Attributes.ATTACK_DAMAGE, 6.0)
                .add(Attributes.FOLLOW_RANGE, 48.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.9)
                .add(Attributes.MOVEMENT_SPEED, 0.3);
    }

    @Override
    public String tuningName() {
        return NAME;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STILL, false);
    }

    /** True while someone looks at it: it stands frozen (the renderer stops its walk and dims its eyes). */
    public boolean isStill() {
        return entityData.get(STILL);
    }

    void setStill(boolean still) {
        if (isStill() != still) {
            entityData.set(STILL, still);
        }
    }

    @Override
    protected void registerGoals() {
        fight = new KeeperFightGoal(this);
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, fight);
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    public KeeperFightGoal fight() {
        return fight;
    }

    @Override
    protected boolean holdsUntouchable() {
        return fight != null && fight.isScreaming() && running(fight);
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        if (!flag(F_TUNED)) {
            setFlag(F_TUNED, true);
            double hp = BossTuning.num(NAME, "max_health", 160);
            getAttribute(Attributes.MAX_HEALTH).setBaseValue(hp);
            setHealth((float) hp);
        }
        super.customServerAiStep(level);
        if (tickCount % 20 == 0) {
            // The altar is where the Keeper first stood; a faint glow shows where the keepsake goes.
            Vec3 altar = home();
            level.sendParticles(ParticleTypes.ENCHANT, altar.x, altar.y + 0.4, altar.z, 6, 0.4, 0.2, 0.4, 0.2);
        }
    }

    /** The keepsake was laid on the altar: the maze goes back, the reward drops on the altar, the Keeper fades. */
    public void endPeacefully(ServerLevel level, Player by) {
        if (flag(F_PEACE) || !isAlive()) {
            return;
        }
        setFlag(F_PEACE, true);
        KeeperFightGoal.STATS.counts.merge("peace", 1, Integer::sum);
        if (fight != null) {
            fight.cleanup(level);
        }
        restoreBlocks(level);
        removeEffect(MobEffects.INVISIBILITY);
        Vec3 altar = home();
        snapTo(altar.x, altar.y, altar.z, getYRot(), getXRot());
        dropFromLootTable(level, level.damageSources().magic(), by != null, PEACE_LOOT);
        level.sendParticles(ParticleTypes.SOUL, altar.x, altar.y + 1.2, altar.z, 40, 0.5, 0.9, 0.5, 0.03);
        level.sendParticles(ParticleTypes.END_ROD, altar.x, altar.y + 1.2, altar.z, 20, 0.4, 0.8, 0.4, 0.05);
        TwilightReckoning.LOG.info("Keeper fight ended with the keepsake");
        discard();
    }
}
