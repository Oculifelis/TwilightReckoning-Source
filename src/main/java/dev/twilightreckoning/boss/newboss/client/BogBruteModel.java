package dev.twilightreckoning.boss.newboss.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/**
 * The patchwork glutton: cube geometry from {@code client/gen/BogBruteLayer} (written by tools/bossmodels/bog_brute.py)
 * with procedural poses over the rest pose.
 *
 * <p>Rig: root > (legL, legR, body > (belly, head, armL > foreL > handL, armR > foreR > handR)). The meat hook is in
 * handR. Model +x is the brute's left; positive xRot tips a part forward.
 */
public class BogBruteModel extends EntityModel<BogBruteRenderState> {
    static final int WALK = 0, SLAM_MARK = 1, STOMP_MARK = 2, CALL_MARK = 3, BURST_MARK = 4, SWEEP_MARK = 5;
    private static final float BLEND_TICKS = 8.0F;

    private final ModelPart body, belly, head, legL, legR, armL, armR, foreL, foreR;

    public BogBruteModel(ModelPart root) {
        super(root);
        ModelPart r = root.getChild("root");
        this.body = r.getChild("body");
        this.legL = r.getChild("legL");
        this.legR = r.getChild("legR");
        this.belly = this.body.getChild("belly");
        this.head = this.body.getChild("head");
        this.armL = this.body.getChild("armL");
        this.armR = this.body.getChild("armR");
        this.foreL = this.armL.getChild("foreL");
        this.foreR = this.armR.getChild("foreR");
    }

    private static float ramp(float t, float a, float b) {
        float k = Mth.clamp((t - a) / (b - a), 0.0F, 1.0F);
        return k * k * (3.0F - 2.0F * k);
    }

    @Override
    public void setupAnim(BogBruteRenderState s) {
        super.setupAnim(s);
        float age = s.ageInTicks;

        // idle: slow heaving breath in the belly, arms hanging and swaying a little
        float breath = Mth.sin(age * 0.08F);
        float bs = 1.0F + 0.02F * breath;
        this.belly.xScale = bs;
        this.belly.zScale = bs;
        this.body.y += 0.4F * breath;
        this.armL.zRot -= 0.04F + 0.02F * breath;
        this.armR.zRot += 0.04F + 0.02F * breath;
        this.head.yRot += Mth.clamp(s.yRot, -35.0F, 35.0F) * Mth.DEG_TO_RAD * 0.7F;
        this.head.xRot += Mth.clamp(s.xRot, -25.0F, 25.0F) * Mth.DEG_TO_RAD * 0.6F;

        // heavy walk: short leg swings, the whole body rolling over onto each stepping leg, arms swinging
        float pos = s.walkAnimationPos * 0.45F;
        float sp = Math.min(1.0F, s.walkAnimationSpeed);
        float swing = Mth.cos(pos);
        this.legL.xRot += 0.5F * swing * sp;
        this.legR.xRot -= 0.5F * swing * sp;
        this.body.zRot += 0.07F * swing * sp;
        this.body.y += Math.abs(Mth.sin(pos)) * 1.2F * sp;
        this.belly.zRot -= 0.04F * swing * sp;
        this.armL.xRot -= 0.35F * swing * sp;
        this.armR.xRot += 0.35F * swing * sp;

        float t = s.animTime;
        if (s.anim == WALK && s.prevAnim != WALK && t < BLEND_TICKS) {
            pose(s.prevAnim, endOf(s.prevAnim), 1.0F - ramp(t, 0.0F, BLEND_TICKS), age);
        } else {
            pose(s.anim, t, 1.0F, age);
        }
    }

    private static float endOf(int anim) {
        return switch (anim) {
            case SLAM_MARK -> 36.0F;
            case STOMP_MARK -> 28.0F;
            case CALL_MARK -> 40.0F;
            case BURST_MARK -> 40.0F;
            case SWEEP_MARK -> 36.0F;
            default -> 0.0F;
        };
    }

    private void pose(int anim, float t, float w, float age) {
        switch (anim) {
            case SLAM_MARK -> {
                // left fist hauled up overhead along the marked line, then brought down to crack it
                float up = ramp(t, 0.0F, 18.0F);
                float down = ramp(t, 24.0F, 27.0F);
                float raise = up * (1.0F - down);
                this.armL.xRot += (-2.8F * raise + 0.5F * down) * w;
                this.armL.zRot += 0.2F * raise * w;
                this.foreL.xRot -= 0.3F * raise * w;
                this.body.xRot += (-0.15F * raise + 0.35F * down) * w;
                this.head.xRot -= 0.2F * raise * w;
            }
            case STOMP_MARK -> {
                // the right leg lifted high while the ring is marked, then slammed down
                float up = ramp(t, 0.0F, 14.0F);
                float down = ramp(t, 18.0F, 21.0F);
                float lift = up * (1.0F - down);
                this.legR.xRot -= 1.1F * lift * w;
                this.body.zRot -= 0.12F * lift * w;
                this.body.xRot -= 0.08F * lift * w;
                this.armL.zRot -= 0.5F * lift * w;
                this.armR.zRot += 0.5F * lift * w;
                this.body.y += 1.5F * down * (1.0F - ramp(t, 22.0F, 28.0F)) * w;
            }
            case CALL_MARK -> {
                // both arms thrown up, head back, roaring the helpers out of the bog
                float o = ramp(t, 0.0F, 12.0F) * w;
                this.armL.xRot -= 2.4F * o;
                this.armR.xRot -= 2.4F * o;
                this.armL.zRot -= 0.5F * o;
                this.armR.zRot += 0.5F * o;
                this.foreL.xRot -= 0.4F * o;
                this.foreR.xRot -= 0.4F * o;
                this.head.xRot -= 0.5F * o;
                this.body.xRot -= 0.12F * o;
                this.body.zRot += Mth.sin(age * 1.8F) * 0.02F * o;
            }
            case BURST_MARK -> {
                // the belly swells and churns while both hands clutch it, then it bursts and slackens
                float swell = ramp(t, 0.0F, 30.0F) * (1.0F - ramp(t, 30.0F, 34.0F));
                float sc = 1.0F + 0.18F * swell * w + 0.03F * Mth.sin(age * 1.4F) * swell * w;
                this.belly.xScale *= sc;
                this.belly.yScale *= sc;
                this.belly.zScale *= sc;
                float grab = ramp(t, 0.0F, 10.0F) * w;
                this.armL.xRot -= 0.9F * grab;
                this.armR.xRot -= 0.9F * grab;
                this.armL.zRot -= 0.25F * grab;
                this.armR.zRot += 0.25F * grab;
                this.foreL.xRot -= 0.7F * grab;
                this.foreR.xRot -= 0.7F * grab;
                this.head.xRot -= 0.3F * swell * w;
            }
            case SWEEP_MARK -> {
                // the hook arm drawn wide out to the right and back, the body wound up, then swung across the sector
                float wind = ramp(t, 0.0F, 18.0F);
                float cut = ramp(t, 24.0F, 28.0F);
                this.body.yRot += (-0.55F * wind * (1.0F - cut) + 0.6F * cut) * w;
                this.armR.zRot += (1.3F * wind * (1.0F - cut) + 0.2F * cut) * w;
                this.armR.xRot += (-0.4F * wind * (1.0F - cut) - 1.3F * cut) * w;
                this.armR.yRot += 0.6F * cut * w;
                this.foreR.xRot -= 0.3F * wind * w;
                this.armL.zRot -= 0.3F * wind * w;
            }
            default -> {
            }
        }
    }
}
