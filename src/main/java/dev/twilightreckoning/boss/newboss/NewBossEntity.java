package dev.twilightreckoning.boss.newboss;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import dev.twilightreckoning.boss.AnimClock;
import dev.twilightreckoning.boss.lich.LichRework;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Shared base of the new Twilight Reckoning bosses (Keeper, Thorn, bog brute). It holds what every one of them needs:
 * a boss bar, a home spot the fight is centred on, no despawning, and a list of blocks the fight changed (hedges that
 * grew, thorn walls, snuffed lanterns) that is put back when the fight ends and kept in the save until then.
 * The move the fight is making is synced as a number so each boss model can pose its wind-ups in step with the marks.
 */
public abstract class NewBossEntity extends Monster {
    /** A block the fight changed: what was there before and what the fight put there. */
    public record Changed(BlockPos pos, BlockState before, BlockState placed) {
        public static final Codec<Changed> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.fieldOf("pos").forGetter(Changed::pos),
                BlockState.CODEC.fieldOf("before").forGetter(Changed::before),
                BlockState.CODEC.fieldOf("placed").forGetter(Changed::placed)).apply(i, Changed::new));
    }

    private static final EntityDataAccessor<Byte> ANIM = SynchedEntityData.defineId(NewBossEntity.class, EntityDataSerializers.BYTE);
    /** Client side: when the synced move last changed. */
    public final AnimClock animClock = new AnimClock();
    protected final ServerBossEvent bossBar;
    private final List<Changed> changed = new ArrayList<>();
    @Nullable
    private Vec3 home;
    /** Fight flags kept across saves (phase reached, one-shot events done). */
    private int flags;

    protected NewBossEntity(EntityType<? extends Monster> type, Level level, BossEvent.BossBarColor color) {
        super(type, level);
        this.bossBar = new ServerBossEvent(Mth.createInsecureUUID(this.random), this.getDisplayName(), color, BossEvent.BossBarOverlay.PROGRESS);
        this.setPersistenceRequired();
        this.xpReward = 120;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ANIM, (byte) 0);
    }

    /** The fight move now running, as the ordinal of the boss's fight goal move list. */
    public int anim() {
        return entityData.get(ANIM);
    }

    public void setAnim(int anim) {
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

    /** Tuning file name, data/&lt;ns&gt;/boss_tuning/&lt;name&gt;.json. */
    public abstract String tuningName();

    public Vec3 home() {
        if (home == null) {
            home = position();
        }
        return home;
    }

    public void setHome(Vec3 pos) {
        home = pos;
    }

    public boolean flag(int bit) {
        return (flags & bit) != 0;
    }

    public void setFlag(int bit, boolean on) {
        flags = on ? flags | bit : flags & ~bit;
    }

    /** Changes a block for the fight and remembers what was there. The first change of a spot keeps the original. */
    public void changeBlock(ServerLevel level, BlockPos pos, BlockState to) {
        BlockState before = level.getBlockState(pos);
        BlockPos key = pos.immutable();
        Changed old = null;
        for (Changed c : changed) {
            if (c.pos().equals(key)) {
                old = c;
                break;
            }
        }
        if (old != null) {
            changed.remove(old);
            if (!old.before().equals(to)) {
                changed.add(new Changed(key, old.before(), to));
            }
        } else {
            changed.add(new Changed(key, before, to));
        }
        level.setBlock(pos, to, 3);
    }

    public boolean isChanged(BlockPos pos) {
        for (Changed c : changed) {
            if (c.pos().equals(pos)) {
                return true;
            }
        }
        return false;
    }

    public int changedCount() {
        return changed.size();
    }

    /**
     * Puts every changed block back. A spot is only put back while it still holds what the fight placed there,
     * so a block a player broke or built over in the meantime is left alone.
     */
    public void restoreBlocks(ServerLevel level) {
        for (int i = changed.size() - 1; i >= 0; i--) {
            Changed c = changed.get(i);
            BlockState now = level.getBlockState(c.pos());
            if (now.equals(c.placed()) || (now.isAir() && c.placed().isAir())) {
                level.setBlock(c.pos(), c.before(), 3);
            }
        }
        changed.clear();
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        home();
        bossBar.setProgress(getHealth() / getMaxHealth());
        if (entityTags().contains(LichRework.TAG_UNTOUCHABLE) && !holdsUntouchable()) {
            // Left over from an act that never finished (the goal was stopped, or the world reloaded mid-act).
            removeTag(LichRework.TAG_UNTOUCHABLE);
        }
    }

    /** True while the running fight goal is in an act that makes the boss untouchable. Anything else clears the tag. */
    protected boolean holdsUntouchable() {
        return false;
    }

    /** True if the goal is currently running in this boss's goal selector. */
    protected boolean running(@Nullable Goal goal) {
        return goal != null && goalSelector.getAvailableGoals().stream().anyMatch(w -> w.getGoal() == goal && w.isRunning());
    }

    @Override
    public boolean removeWhenFarAway(double distSqr) {
        return false;
    }

    @Override
    public boolean causeFallDamage(double fallDistance, float damageModifier, DamageSource damageSource) {
        return false;
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        bossBar.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bossBar.removePlayer(player);
    }

    @Override
    public void setCustomName(@Nullable Component name) {
        super.setCustomName(name);
        if (bossBar != null) {
            bossBar.setName(getDisplayName());
        }
    }

    /** Killed or discarded: the fight is over, so the arena goes back to how it was. Unloading keeps the list. */
    @Override
    public void onRemoval(RemovalReason reason) {
        super.onRemoval(reason);
        if (reason.shouldDestroy()) {
            bossBar.removeAllPlayers();
            if (level() instanceof ServerLevel level) {
                restoreBlocks(level);
            }
        }
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        Vec3 h = home();
        out.putDouble("tr_home_x", h.x);
        out.putDouble("tr_home_y", h.y);
        out.putDouble("tr_home_z", h.z);
        out.putInt("tr_flags", flags);
        if (!changed.isEmpty()) {
            out.store("tr_changed", Changed.CODEC.listOf(), List.copyOf(changed));
        }
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        double y = in.getDoubleOr("tr_home_y", Double.NaN);
        if (!Double.isNaN(y)) {
            home = new Vec3(in.getDoubleOr("tr_home_x", getX()), y, in.getDoubleOr("tr_home_z", getZ()));
        }
        flags = in.getIntOr("tr_flags", 0);
        // Acts do not survive a reload, so neither does the untouchable tag an act set.
        removeTag(LichRework.TAG_UNTOUCHABLE);
        changed.clear();
        in.read("tr_changed", Changed.CODEC.listOf()).ifPresent(changed::addAll);
        if (hasCustomName()) {
            bossBar.setName(getDisplayName());
        }
    }
}
