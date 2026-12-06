package dev.twilightreckoning.boss.dread.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/**
 * The castle colossus: cube geometry from {@code client/gen/DreadLayer} (written by tools/bossmodels/dread.py) with
 * procedural poses laid over the rest pose. Each attack's wind-up runs over the same ticks as its floor marks
 * (dread.json windups), so the swing lands when the mark fires.
 *
 * <p>Rig: root > hips > (leg_l, leg_r, torso > (crown, arm_l > fore_l > fist_l > chain_l, arm_r > ... chain_r)).
 * Model +x is the Dread's left; positive xRot tips a part forward.
 */
public class DreadModel extends EntityModel<DreadRenderState> {
    static final int NONE = 0, SLAM = 1, SWEEP_WARN = 2, SWEEP = 3, DROP = 4, PULSE = 5, ROAR = 6, RECOVER = 7;
    private static final float RECOVER_TICKS = 16.0F;
    private static final float PI = Mth.PI;

    private final ModelPart hips, torso, crown, legL, legR, armL, armR, foreL, foreR, chainL, chainR;

    public DreadModel(ModelPart root) {
        super(root);
        this.hips = root.getChild("root").getChild("hips");
        this.legL = this.hips.getChild("leg_l");
        this.legR = this.hips.getChild("leg_r");
        this.torso = this.hips.getChild("torso");
        this.crown = this.torso.getChild("crown");
        this.armL = this.torso.getChild("arm_l");
        this.armR = this.torso.getChild("arm_r");
        this.foreL = this.armL.getChild("fore_l");
        this.foreR = this.armR.getChild("fore_r");
        this.chainL = this.foreL.getChild("fist_l").getChild("chain_l");
        this.chainR = this.foreR.getChild("fist_r").getChild("chain_r");
    }

    private static float ramp(float t, float a, float b) {
        float k = Mth.clamp((t - a) / (b - a), 0.0F, 1.0F);
        return k * k * (3.0F - 2.0F * k);
    }

    private static float hold(float t, float a, float b, float c, float d) {
        return ramp(t, a, b) * (1.0F - ramp(t, c, d));
    }

    @Override
    public void setupAnim(DreadRenderState s) {
        super.setupAnim(s);
        float age = s.ageInTicks;

        // idle: slow breathing of the stack, the rune crown turning and bobbing, chains swaying
        this.torso.y += Mth.sin(age * 0.06F) * 0.3F;
        this.crown.zRot += age * 0.025F;
        this.crown.y += Mth.sin(age * 0.08F) * 0.8F;
        this.armL.zRot -= 0.04F + Mth.sin(age * 0.05F) * 0.02F;
        this.armR.zRot += 0.04F + Mth.sin(age * 0.05F) * 0.02F;
        this.chainL.zRot += Mth.sin(age * 0.07F) * 0.06F;
        this.chainR.zRot -= Mth.sin(age * 0.07F + 1.3F) * 0.06F;

        // the eye sits in the chest, so the whole upper stack turns toward its target
        this.torso.yRot += Mth.clamp(s.yRot, -40.0F, 40.0F) * Mth.DEG_TO_RAD * 0.35F;

        // heavy walk: short slow strides, the body dropping on each step and rolling side to side
        float sp = Math.min(1.0F, s.walkAnimationSpeed * 1.5F);
        float wp = s.walkAnimationPos * 0.45F;
        this.legL.xRot += Mth.cos(wp) * 0.55F * sp;
        this.legR.xRot -= Mth.cos(wp) * 0.55F * sp;
        this.armL.xRot -= Mth.cos(wp) * 0.25F * sp;
        this.armR.xRot += Mth.cos(wp) * 0.25F * sp;
        this.hips.y += Mth.abs(Mth.sin(wp)) * 1.2F * sp;
        this.torso.zRot += Mth.cos(wp) * 0.05F * sp;
        this.chainL.xRot += Mth.sin(wp) * 0.2F * sp;
        this.chainR.xRot -= Mth.sin(wp) * 0.2F * sp;

        if (s.anim == RECOVER) {
            float w = 1.0F - ramp(s.animTime, 0.0F, RECOVER_TICKS);
            pose(s.prevAnim, endOf(s.prevAnim), w, age, false);
        } else {
            pose(s.anim, s.animTime, 1.0F, age, true);
        }
    }

    /** The tick a move's pose ends on, so the recovery starts from where the move left the body. */
    private static float endOf(int anim) {
        return switch (anim) {
            case SLAM -> 26.0F;
            case SWEEP -> 30.0F;
            case DROP -> 40.0F;
            case PULSE -> 44.0F;
            case ROAR -> 40.0F;
            default -> 0.0F;
        };
    }

    private void pose(int anim, float t, float w, float age, boolean live) {
        switch (anim) {
            case SLAM -> {
                // both fists rise overhead, then come down in front where the ring is marked
                float up = ramp(t, 0.0F, 18.0F);
                float down = ramp(t, 22.0F, 26.0F);
                float arm = -2.7F * up * (1.0F - down) - 0.9F * down;
                this.armL.xRot += arm * w;
                this.armR.xRot += arm * w;
                this.foreL.xRot -= 0.4F * up * (1.0F - down) * w;
                this.foreR.xRot -= 0.4F * up * (1.0F - down) * w;
                this.armL.zRot += 0.25F * up * w;
                this.armR.zRot -= 0.25F * up * w;
                this.torso.xRot += (-0.18F * up * (1.0F - down) + 0.35F * down) * w;
                this.hips.y += 1.5F * down * w;
            }
            case SWEEP_WARN -> {
                // the right arm swings out and the upper body turns until the chain points behind it
                float o = ramp(t, 0.0F, 20.0F);
                sweepArm(o * w);
                this.torso.yRot += PI * 0.5F * o * w;
                this.chainR.zRot += 0.5F * o * w;
            }
            case SWEEP -> {
                // one full turn over the sweep, the chain flung straight out
                float k = Mth.clamp(t / 30.0F, 0.0F, 1.0F);
                sweepArm(w);
                this.torso.yRot += (PI * 0.5F + PI * 2.0F * k) * w;
                this.chainR.zRot += 0.9F * w;
            }
            case DROP -> {
                // fists raised and trembling while the squares are marked, then driven into the floor
                float up = ramp(t, 0.0F, 14.0F);
                float down = ramp(t, 34.0F, 40.0F);
                float arm = -1.9F * up * (1.0F - down) - 0.6F * down;
                this.armL.xRot += arm * w;
                this.armR.xRot += arm * w;
                this.foreL.xRot -= 0.5F * up * (1.0F - down) * w;
                this.foreR.xRot -= 0.5F * up * (1.0F - down) * w;
                this.torso.xRot += (-0.1F * up * (1.0F - down) + 0.4F * down) * w;
                this.hips.y += 1.2F * down * w;
                if (live) {
                    float shake = ramp(t, 10.0F, 34.0F) * (1.0F - down);
                    this.torso.zRot += Mth.sin(age * 2.1F) * 0.03F * shake;
                }
            }
            case PULSE -> {
                // arms open wide and the body leans back as the crown spins up, then a snap forward on the pulse
                float o = ramp(t, 0.0F, 16.0F);
                float snap = ramp(t, 40.0F, 44.0F);
                this.armL.zRot -= 1.2F * o * w;
                this.armR.zRot += 1.2F * o * w;
                this.armL.xRot -= 0.3F * o * w;
                this.armR.xRot -= 0.3F * o * w;
                this.torso.xRot += (-0.22F * o * (1.0F - snap) + 0.12F * snap) * w;
                if (live) {
                    float spin = ramp(t, 0.0F, 44.0F);
                    this.crown.zRot += spin * spin * 6.0F;
                    this.crown.y -= 3.0F * o;
                }
            }
            case ROAR -> {
                // reared back with arms raised, shaking, the crown lifted
                float o = hold(t, 0.0F, 8.0F, 32.0F, 40.0F);
                this.torso.xRot -= 0.32F * o * w;
                this.armL.xRot -= 1.2F * o * w;
                this.armR.xRot -= 1.2F * o * w;
                this.armL.zRot -= 0.9F * o * w;
                this.armR.zRot += 0.9F * o * w;
                if (live) {
                    this.torso.zRot += Mth.sin(age * 3.0F) * 0.04F * o;
                    this.crown.y -= 3.0F * o;
                    this.crown.zRot += t * 0.08F;
                }
            }
            default -> {
            }
        }
    }

    private void sweepArm(float w) {
        this.armR.zRot += 1.45F * w;
        this.foreR.zRot += 0.15F * w;
        this.legL.zRot -= 0.12F * w;
        this.legR.zRot += 0.12F * w;
        this.torso.xRot -= 0.05F * w;
    }
}
