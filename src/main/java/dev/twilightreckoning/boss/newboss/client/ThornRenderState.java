package dev.twilightreckoning.boss.newboss.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

public class ThornRenderState extends LivingEntityRenderState {
    /** The fight move now running (fight goal order: glide, bramble, slash mark, slash, wall mark, dance). */
    public int anim;
    /** The move before it, so the body eases out of that pose. */
    public int prevAnim;
    /** Ticks since the move began, with partial tick. */
    public float animTime;
    /** 0..1 brightness of the heart, eye slits and flame cores. */
    public float glow;
}
