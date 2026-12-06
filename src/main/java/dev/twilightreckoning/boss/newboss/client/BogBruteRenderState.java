package dev.twilightreckoning.boss.newboss.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

public class BogBruteRenderState extends LivingEntityRenderState {
    /** The fight move now running (fight goal order: walk, slam mark, stomp mark, call mark, burst mark, sweep mark). */
    public int anim;
    /** The move before it, so the body eases out of that pose. */
    public int prevAnim;
    /** Ticks since the move began, with partial tick. */
    public float animTime;
}
