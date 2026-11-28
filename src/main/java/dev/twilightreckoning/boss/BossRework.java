package dev.twilightreckoning.boss;

import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Mob;

/** One rework per Twilight Forest boss: swaps TF's goals for ours when the boss joins a level. */
public interface BossRework<T extends Mob> {
    /** Registry id of the Twilight Forest entity type this rework changes. */
    Identifier target();

    /** Name of the tuning file, data/&lt;ns&gt;/boss_tuning/&lt;name&gt;.json. */
    String tuningName();

    void apply(T boss);
}
