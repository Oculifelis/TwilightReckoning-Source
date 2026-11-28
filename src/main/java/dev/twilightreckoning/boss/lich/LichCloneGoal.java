package dev.twilightreckoning.boss.lich;

import java.util.EnumSet;
import net.minecraft.world.entity.ai.goal.Goal;
import twilightforest.entity.boss.Lich;

/** A shadow clone does nothing by itself. The real Lich drives its fake volleys and moves it. */
public final class LichCloneGoal extends Goal {
    private final Lich clone;

    public LichCloneGoal(Lich clone) {
        this.clone = clone;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return true;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        if (clone.tickCount % 10 != 0) {
            return;
        }
        Lich master = clone.getMaster();
        if (master == null || !master.isAlive() || !master.entityTags().contains(LichRework.TAG_P2)) {
            clone.discard();
            return;
        }
        if (master.getTarget() != null) {
            clone.setTarget(master.getTarget());
            clone.getLookControl().setLookAt(master.getTarget());
        }
    }
}
