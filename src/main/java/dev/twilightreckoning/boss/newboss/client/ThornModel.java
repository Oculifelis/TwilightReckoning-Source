package dev.twilightreckoning.boss.newboss.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;

/**
 * The heart-bound wraith: cube geometry from {@code client/gen/ThornLayer} (written by tools/bossmodels/thorn.py) with
 * procedural poses over the rest pose. Drawn translucent so the spirit flame planes keep their see-through alpha.
 *
 * <p>Rig: root > body > (heart > wrap, head > crowns, armL > foreL, armR > foreR, wispL, wispR, tail > tail2).
 * Model +x is Thorn's left; positive xRot tips a part forward.
 */
public class ThornModel extends EntityModel<ThornRenderState> {
    static final int GLIDE = 0, BRAMBLE = 1, SLASH_MARK = 2, SLASH = 3, WALL_MARK = 4, DANCE = 5;
    private static final float BLEND_TICKS = 8.0F;
    private static final float DANCE_LANE = 32.0F;

    private final ModelPart body, heart, head, armL, armR, foreL, foreR, wispL, wispR, tail, tail2;

    public ThornModel(ModelPart root) {
        super(root, RenderTypes::entityTranslucent);
        this.body = root.getChild("root").getChild("body");
        this.heart = this.body.getChild("heart");
        this.head = this.body.getChild("head");
        this.armL = this.body.getChild("armL");
        this.armR = this.body.getChild("armR");
        this.foreL = this.armL.getChild("foreL");
        this.foreR = this.armR.getChild("foreR");
        this.wispL = this.body.getChild("wispL");
        this.wispR = this.body.getChild("wispR");
        this.tail = this.body.getChild("tail");
        this.tail2 = this.tail.getChild("tail2");
    }

    private static float ramp(float t, float a, float b) {
        float k = Mth.clamp((t - a) / (b - a), 0.0F, 1.0F);
        return k * k * (3.0F - 2.0F * k);
    }

    @Override
    public void setupAnim(ThornRenderState s) {
        super.setupAnim(s);
        float age = s.ageInTicks;

        // floating: the body bobs, the heart beats, the flames flicker and the tail sways
        this.body.y += -2.0F + Mth.sin(age * 0.09F) * 1.2F;
        this.body.xRot += Mth.sin(age * 0.06F) * 0.03F;
        float beat = Math.max(0.0F, Mth.sin(age * 0.35F));
        float sc = 1.0F + 0.12F * beat * beat;
        this.heart.xScale = sc;
        this.heart.yScale = sc;
        this.heart.zScale = sc;
        this.tail.xRot += Mth.sin(age * 0.11F) * 0.08F;
        this.tail.zRot += Mth.sin(age * 0.08F + 0.7F) * 0.07F;
        this.tail2.xRot += Mth.sin(age * 0.11F - 0.9F) * 0.14F;
        this.tail2.zRot += Mth.sin(age * 0.08F - 0.4F) * 0.12F;
        float flick = 0.9F + 0.15F * Mth.sin(age * 0.5F);
        this.wispL.yScale = flick;
        this.wispR.yScale = 1.9F - flick;
        this.tail2.yScale = 0.95F + 0.08F * Mth.sin(age * 0.3F);
        this.head.yRot += Mth.clamp(s.yRot, -50.0F, 50.0F) * Mth.DEG_TO_RAD * 0.6F;
        this.head.xRot += Mth.clamp(s.xRot, -40.0F, 40.0F) * Mth.DEG_TO_RAD * 0.5F;
        this.armL.zRot -= Mth.sin(age * 0.07F) * 0.05F;
        this.armR.zRot += Mth.sin(age * 0.07F + 1.2F) * 0.05F;

        // gliding: the body leans into its travel, blades trailing and the tail streaming back
        float sp = Math.min(1.0F, s.walkAnimationSpeed * 1.5F);
        this.body.xRot += 0.25F * sp;
        this.armL.xRot += 0.35F * sp;
        this.armR.xRot += 0.35F * sp;
        this.tail.xRot += 0.35F * sp;

        float t = s.animTime;
        if (s.anim == GLIDE && s.prevAnim != GLIDE && t < BLEND_TICKS) {
            pose(s.prevAnim, endOf(s.prevAnim), 1.0F - ramp(t, 0.0F, BLEND_TICKS), age);
        } else {
            pose(s.anim, t, 1.0F, age);
        }
    }

    private static float endOf(int anim) {
        return switch (anim) {
            case BRAMBLE -> 30.0F;
            case SLASH_MARK -> 20.0F;
            case SLASH -> 12.0F;
            case WALL_MARK -> 50.0F;
            case DANCE -> 31.0F;
            default -> 0.0F;
        };
    }

    private void pose(int anim, float t, float w, float age) {
        switch (anim) {
            case BRAMBLE -> {
                // both blades raised overhead while the patches sprout, then driven down as they spike
                float up = ramp(t, 0.0F, 16.0F);
                float down = ramp(t, 26.0F, 30.0F);
                float arm = (-2.6F * up * (1.0F - down) + 0.4F * down) * w;
                this.armL.xRot += arm;
                this.armR.xRot += arm;
                this.armL.zRot -= 0.35F * up * (1.0F - down) * w;
                this.armR.zRot += 0.35F * up * (1.0F - down) * w;
                this.foreL.xRot -= 0.3F * up * w;
                this.foreR.xRot -= 0.3F * up * w;
                this.body.xRot += (-0.2F * up * (1.0F - down) + 0.35F * down) * w;
            }
            case SLASH_MARK -> {
                // turned side-on, the right blade drawn back across the body along the marked lane
                float o = ramp(t, 0.0F, 14.0F) * w;
                this.body.yRot += 0.5F * o;
                this.body.xRot += 0.15F * o;
                this.armR.xRot -= 0.4F * o;
                this.armR.zRot += 1.3F * o;
                this.foreR.xRot -= 0.9F * o;
                this.armL.xRot += 0.5F * o;
                this.armL.zRot -= 0.5F * o;
                this.head.zRot += Mth.sin(age * 2.0F) * 0.03F * o;
            }
            case SLASH -> {
                // the dash: the drawn blade whips across to the other side, body leaning hard into the lane
                float k = ramp(t, 0.0F, 4.0F);
                this.body.yRot += (0.5F - 0.9F * k) * w;
                this.body.xRot += 0.4F * w;
                this.armR.xRot -= (0.4F + 0.9F * k) * w;
                this.armR.zRot += (1.3F - 1.9F * k) * w;
                this.foreR.xRot -= 0.9F * (1.0F - k) * w;
                this.armL.xRot += 0.6F * w;
                this.tail.xRot += 0.6F * w;
                this.tail2.xRot += 0.3F * w;
            }
            case WALL_MARK -> {
                // rising with arms flung wide and the head thrown back while the walls are marked out
                float o = ramp(t, 0.0F, 18.0F) * w;
                this.body.y -= 3.0F * o;
                this.head.xRot -= 0.3F * o;
                this.armL.xRot -= 0.2F * o;
                this.armR.xRot -= 0.2F * o;
                this.armL.zRot -= 1.35F * o;
                this.armR.zRot += 1.35F * o;
                this.foreL.xRot -= 0.4F * o;
                this.foreR.xRot -= 0.4F * o;
                this.foreL.zRot -= 0.3F * o;
                this.foreR.zRot += 0.3F * o;
                float shake = ramp(t, 30.0F, 50.0F) * o;
                this.body.zRot += Mth.sin(age * 2.6F) * 0.03F * shake;
            }
            case DANCE -> {
                // each lane: blades crossed and coiled over the marked line, then one spinning cut when it fires
                float lt = t % DANCE_LANE;
                float coil = ramp(lt, 0.0F, 12.0F) * (1.0F - ramp(lt, 24.0F, 26.0F));
                float cut = ramp(lt, 24.0F, 28.0F);
                this.armL.xRot += (-1.1F * coil - 0.3F * cut) * w;
                this.armR.xRot += (-1.1F * coil - 0.3F * cut) * w;
                this.armL.zRot += (0.6F * coil - 1.3F * cut) * w;
                this.armR.zRot += (-0.6F * coil + 1.3F * cut) * w;
                this.body.yRot += Mth.TWO_PI * cut * w;
                this.body.xRot += 0.2F * coil * w;
            }
            default -> {
            }
        }
    }
}
