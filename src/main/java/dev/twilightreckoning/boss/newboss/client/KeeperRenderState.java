package dev.twilightreckoning.boss.newboss.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

public class KeeperRenderState extends LivingEntityRenderState {
    /** The fight move now running (fight goal order: stalk, lunge mark, lunge, scream). */
    public int anim;
    /** The move before it, so the body eases out of that pose. */
    public int prevAnim;
    /** Ticks since the move began, with partial tick. */
    public float animTime;
    /** True while a player watches it: the body freezes and the eyes go dark. */
    public boolean still;
}
