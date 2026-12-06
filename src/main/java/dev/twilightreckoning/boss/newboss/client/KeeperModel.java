package dev.twilightreckoning.boss.newboss.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/**
 * The hedge-grown Creaking: cube geometry from {@code client/gen/KeeperLayer} (written by tools/bossmodels/keeper.py)
 * with procedural poses over the rest pose. It moves only while unseen, so while watched every motion stops dead in
 * whatever pose it held, like the Creaking.
 *
 * <p>Rig: root > (thighL > shinL, thighR > shinR, torso > (head > branch chains, armL > foreL, armR > foreR)).
 * Model +x is the Keeper's left; positive xRot tips a part forward.
 */
public class KeeperModel extends EntityModel<KeeperRenderState> {
    static final int STALK = 0, LUNGE_MARK = 1, LUNGE = 2, SCREAM = 3;
    private static final float BLEND_TICKS = 8.0F;

    private final ModelPart thighL, thighR, shinL, shinR, torso, head, armL, armR, foreL, foreR;
    private final ModelPart[] branches;

    public KeeperModel(ModelPart root) {
        super(root);
        ModelPart r = root.getChild("root");
        this.thighL = r.getChild("thighL");
        this.thighR = r.getChild("thighR");
        this.shinL = this.thighL.getChild("shinL");
        this.shinR = this.thighR.getChild("shinR");
        this.torso = r.getChild("torso");
        this.head = this.torso.getChild("head");
        this.armL = this.torso.getChild("armL");
        this.armR = this.torso.getChild("armR");
        this.foreL = this.armL.getChild("foreL");
        this.foreR = this.armR.getChild("foreR");
        this.branches = new ModelPart[] {
            this.head.getChild("branchL0"), this.head.getChild("branchR0"),
            this.head.getChild("boughL0"), this.head.getChild("boughR0")
        };
    }

    private static float ramp(float t, float a, float b) {
        float k = Mth.clamp((t - a) / (b - a), 0.0F, 1.0F);
        return k * k * (3.0F - 2.0F * k);
    }

    @Override
    public void setupAnim(KeeperRenderState s) {
        super.setupAnim(s);
        // while watched the clock that drives every sway is held, so the body stops where it was
        float age = s.still ? 0.0F : s.ageInTicks;

        if (!s.still) {
            // idle: a slow creak of the trunk, the head ticking, the branches swaying out of step
            this.torso.zRot += Mth.sin(age * 0.05F) * 0.03F;
            this.head.zRot += Mth.sin(age * 0.07F + 0.6F) * 0.05F;
            this.head.yRot += Mth.clamp(s.yRot, -50.0F, 50.0F) * Mth.DEG_TO_RAD * 0.6F;
            this.head.xRot += Mth.clamp(s.xRot, -40.0F, 40.0F) * Mth.DEG_TO_RAD * 0.5F;
            for (int i = 0; i < this.branches.length; i++) {
                this.branches[i].zRot += Mth.sin(age * 0.06F + i * 1.7F) * 0.06F;
                this.branches[i].xRot += Mth.sin(age * 0.045F + i * 0.9F) * 0.04F;
            }
            this.armL.zRot -= Mth.sin(age * 0.05F) * 0.03F;
            this.armR.zRot += Mth.sin(age * 0.05F + 1.1F) * 0.03F;

            // jerky stalk: long strides, the arms hanging and dragging behind the step
            float sp = Math.min(1.0F, s.walkAnimationSpeed * 1.5F);
            float wp = s.walkAnimationPos * 0.6F;
            this.thighL.xRot += Mth.cos(wp) * 0.7F * sp;
            this.thighR.xRot -= Mth.cos(wp) * 0.7F * sp;
            this.shinL.xRot += Math.max(0.0F, -Mth.sin(wp)) * 0.6F * sp;
            this.shinR.xRot += Math.max(0.0F, Mth.sin(wp)) * 0.6F * sp;
            this.armL.xRot -= Mth.cos(wp) * 0.35F * sp;
            this.armR.xRot += Mth.cos(wp) * 0.35F * sp;
            this.torso.xRot += 0.12F * sp;
            this.torso.zRot += Mth.cos(wp) * 0.06F * sp;
        }

        float t = s.animTime;
        if (s.anim == STALK && s.prevAnim != STALK && t < BLEND_TICKS) {
            pose(s.prevAnim, endOf(s.prevAnim), 1.0F - ramp(t, 0.0F, BLEND_TICKS), age, false);
        } else {
            pose(s.anim, t, 1.0F, age, !s.still);
        }
    }

    private static float endOf(int anim) {
        return switch (anim) {
            case LUNGE_MARK -> 18.0F;
            case LUNGE -> 20.0F;
            case SCREAM -> 40.0F;
            default -> 0.0F;
        };
    }

    private void pose(int anim, float t, float w, float age, boolean live) {
        switch (anim) {
            case LUNGE_MARK -> {
                // crouched low, arms drawn back, head down toward the marked line
                float o = ramp(t, 0.0F, 12.0F) * w;
                this.torso.xRot += 0.45F * o;
                this.head.xRot -= 0.25F * o;
                this.armL.xRot += 0.6F * o;
                this.armR.xRot += 0.6F * o;
                this.armL.zRot += 0.35F * o;
                this.armR.zRot -= 0.35F * o;
                this.thighL.xRot -= 0.5F * o;
                this.thighR.xRot += 0.4F * o;
                this.shinL.xRot += 0.5F * o;
                if (live) {
                    this.torso.zRot += Mth.sin(age * 2.4F) * 0.02F * o;
                }
            }
            case LUNGE -> {
                // thrown forward along the line, both root hands reaching
                float o = ramp(t, 0.0F, 3.0F) * w;
                this.torso.xRot += 0.55F * o;
                this.head.xRot -= 0.35F * o;
                this.armL.xRot -= 1.3F * o;
                this.armR.xRot -= 1.3F * o;
                this.armL.zRot -= 0.25F * o;
                this.armR.zRot += 0.25F * o;
                this.foreL.xRot -= 0.5F * o;
                this.foreR.xRot -= 0.5F * o;
                this.thighL.xRot -= 0.5F * o;
                this.thighR.xRot += 0.4F * o;
            }
            case SCREAM -> {
                // head thrown back and arms flung wide, shaking harder as the ring comes due
                float o = ramp(t, 0.0F, 10.0F) * w;
                this.torso.xRot -= 0.25F * o;
                this.head.xRot -= 0.45F * o;
                this.armL.xRot -= 0.4F * o;
                this.armR.xRot -= 0.4F * o;
                this.armL.zRot -= 1.1F * o;
                this.armR.zRot += 1.1F * o;
                for (ModelPart b : this.branches) {
                    b.zRot *= 1.0F + 0.5F * o;
                }
                if (live) {
                    float shake = ramp(t, 10.0F, 40.0F) * o;
                    this.head.zRot += Mth.sin(age * 3.1F) * 0.08F * shake;
                    this.torso.zRot += Mth.sin(age * 2.3F) * 0.03F * shake;
                }
            }
            default -> {
            }
        }
    }
}
