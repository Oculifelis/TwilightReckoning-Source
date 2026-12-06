package dev.twilightreckoning.boss.dread.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

public class DreadRenderState extends LivingEntityRenderState {
    /** The fight move now running (fight goal order: none, slam, sweep warn, sweep, drop, pulse, roar, recover). */
    public int anim;
    /** The move before it, so the recovery can ease out of the right pose. */
    public int prevAnim;
    /** Ticks since the move began, with partial tick. */
    public float animTime;
    /** 0..1 brightness of the runes, crown and eye. */
    public float glow;
}
