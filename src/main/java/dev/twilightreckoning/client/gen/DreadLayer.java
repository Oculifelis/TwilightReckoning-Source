package dev.twilightreckoning.client.gen;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** Written by tools/bossmodels/dread.py from the same spec that paints the texture. Edit the spec, not this file. */
public final class DreadLayer {
    public static LayerDefinition create() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(), PartPose.ZERO);
        PartDefinition p_hips = root.addOrReplaceChild("hips", CubeListBuilder.create()
            .texOffs(107, 88).addBox(-11F, -6F, -7F, 22F, 6F, 14F, new CubeDeformation(0F)), PartPose.offset(0F, 4F, 0F));
        PartDefinition p_leg_l = p_hips.addOrReplaceChild("leg_l", CubeListBuilder.create()
            .texOffs(53, 130).addBox(-5F, 0F, -6.5F, 10F, 2F, 13F, new CubeDeformation(0F))
            .texOffs(214, 0).addBox(-4.5F, 2F, -6F, 9F, 18F, 12F, new CubeDeformation(0F)), PartPose.offset(7.5F, 0F, 0F));
        PartDefinition p_leg_r = p_hips.addOrReplaceChild("leg_r", CubeListBuilder.create()
            .texOffs(100, 130).addBox(-5F, 0F, -6.5F, 10F, 2F, 13F, new CubeDeformation(0F))
            .texOffs(0, 31).addBox(-4.5F, 2F, -6F, 9F, 18F, 12F, new CubeDeformation(0F)), PartPose.offset(-7.5F, 0F, 0F));
        PartDefinition p_torso = p_hips.addOrReplaceChild("torso", CubeListBuilder.create()
            .texOffs(151, 31).addBox(-13F, -10F, -8F, 26F, 10F, 16F, new CubeDeformation(0F))
            .texOffs(0, 110).addBox(-14F, -10F, -8.5F, 28F, 2F, 17F, new CubeDeformation(0F))
            .texOffs(113, 0).addBox(-16F, -22F, -9F, 32F, 12F, 18F, new CubeDeformation(0F))
            .texOffs(0, 88).addBox(-17F, -22F, -9.5F, 34F, 2F, 19F, new CubeDeformation(0F))
            .texOffs(0, 0).addBox(-18F, -32F, -10F, 36F, 10F, 20F, new CubeDeformation(0F))
            .texOffs(91, 110).addBox(-10F, -36F, -7F, 20F, 4F, 14F, new CubeDeformation(0F))
            .texOffs(147, 130).addBox(-8F, -24F, -11F, 16F, 12F, 2F, new CubeDeformation(0F))
            .texOffs(68, 149).addBox(-5F, -21F, -11.5F, 10F, 6F, 1F, new CubeDeformation(0F)), PartPose.offset(0F, -6F, 0F));
        PartDefinition p_crown = p_torso.addOrReplaceChild("crown", CubeListBuilder.create()
            .texOffs(0, 149).addBox(-2F, -15.5F, -2F, 4F, 5F, 4F, new CubeDeformation(0F))
            .texOffs(184, 130).addBox(-14F, 1F, -2F, 4F, 6F, 4F, new CubeDeformation(0F))
            .texOffs(17, 149).addBox(-10F, 8.5F, -2F, 4F, 5F, 4F, new CubeDeformation(0F))
            .texOffs(201, 130).addBox(-2F, 10F, -2F, 4F, 6F, 4F, new CubeDeformation(0F))
            .texOffs(34, 149).addBox(6F, 8.5F, -2F, 4F, 5F, 4F, new CubeDeformation(0F))
            .texOffs(218, 130).addBox(10F, 1F, -2F, 4F, 6F, 4F, new CubeDeformation(0F))
            .texOffs(51, 149).addBox(10F, -6.5F, -2F, 4F, 5F, 4F, new CubeDeformation(0F))
            .texOffs(235, 130).addBox(6F, -14F, -2F, 4F, 6F, 4F, new CubeDeformation(0F)), PartPose.offset(0F, -55F, -2F));
        PartDefinition p_arm_l = p_torso.addOrReplaceChild("arm_l", CubeListBuilder.create()
            .texOffs(124, 62).addBox(-5F, -5F, -6F, 10F, 10F, 12F, new CubeDeformation(0F)), PartPose.offset(24F, -27F, 0F));
        PartDefinition p_fore_l = p_arm_l.addOrReplaceChild("fore_l", CubeListBuilder.create()
            .texOffs(61, 31).addBox(-5F, 0F, -6F, 10F, 15F, 12F, new CubeDeformation(0F)), PartPose.offset(1F, 8F, 0F));
        PartDefinition p_fist_l = p_fore_l.addOrReplaceChild("fist_l", CubeListBuilder.create()
            .texOffs(160, 110).addBox(-6F, 0F, -7F, 12F, 4F, 14F, new CubeDeformation(0F))
            .texOffs(0, 62).addBox(-6F, 5F, -7F, 12F, 11F, 14F, new CubeDeformation(0F)), PartPose.offset(0F, 17F, 0F));
        PartDefinition p_chain_l = p_fist_l.addOrReplaceChild("chain_l", CubeListBuilder.create()
            .texOffs(106, 62).addBox(-2F, 0F, 0F, 4F, 24F, 0F, new CubeDeformation(0F))
            .texOffs(43, 31).addBox(0F, 0F, -2F, 0F, 24F, 4F, new CubeDeformation(0F)), PartPose.offsetAndRotation(3F, 3.5F, -4F, -0.18F, 0F, -0.32F));
        PartDefinition p_arm_r = p_torso.addOrReplaceChild("arm_r", CubeListBuilder.create()
            .texOffs(169, 62).addBox(-5F, -5F, -6F, 10F, 10F, 12F, new CubeDeformation(0F)), PartPose.offset(-24F, -27F, 0F));
        PartDefinition p_fore_r = p_arm_r.addOrReplaceChild("fore_r", CubeListBuilder.create()
            .texOffs(106, 31).addBox(-5F, 0F, -6F, 10F, 15F, 12F, new CubeDeformation(0F)), PartPose.offset(-1F, 8F, 0F));
        PartDefinition p_fist_r = p_fore_r.addOrReplaceChild("fist_r", CubeListBuilder.create()
            .texOffs(0, 130).addBox(-6F, 0F, -7F, 12F, 4F, 14F, new CubeDeformation(0F))
            .texOffs(53, 62).addBox(-6F, 5F, -7F, 12F, 11F, 14F, new CubeDeformation(0F)), PartPose.offset(0F, 17F, 0F));
        PartDefinition p_chain_r = p_fist_r.addOrReplaceChild("chain_r", CubeListBuilder.create()
            .texOffs(115, 62).addBox(-2F, 0F, 0F, 4F, 24F, 0F, new CubeDeformation(0F))
            .texOffs(52, 31).addBox(0F, 0F, -2F, 0F, 24F, 4F, new CubeDeformation(0F)), PartPose.offsetAndRotation(-3F, 3.5F, -4F, -0.18F, 0F, 0.32F));
        return LayerDefinition.create(mesh, 256, 256);
    }

    private DreadLayer() {
    }
}
