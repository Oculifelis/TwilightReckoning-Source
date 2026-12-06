package dev.twilightreckoning.client.gen;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** Written by tools/bossmodels/thorn.py from the same spec that paints the texture. Edit the spec, not this file. */
public final class ThornLayer {
    public static LayerDefinition create() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(), PartPose.ZERO);
        PartDefinition p_body = root.addOrReplaceChild("body", CubeListBuilder.create()
            .texOffs(0, 0).addBox(-1F, -11F, 2F, 2F, 19F, 2F, new CubeDeformation(0F))
            .texOffs(38, 32).addBox(-2F, 7F, -1F, 4F, 3F, 4F, new CubeDeformation(0F))
            .texOffs(50, 22).addBox(-5F, -12F, -2F, 10F, 3F, 5F, new CubeDeformation(0F))
            .texOffs(15, 47).addBox(1F, -6F, 2F, 4F, 1F, 1F, new CubeDeformation(0F))
            .texOffs(70, 32).addBox(5F, -6F, -3F, 1F, 1F, 5F, new CubeDeformation(0F))
            .texOffs(81, 47).addBox(2F, -6F, -4F, 3F, 1F, 1F, new CubeDeformation(0F))
            .texOffs(26, 47).addBox(-5F, -6F, 2F, 4F, 1F, 1F, new CubeDeformation(0F))
            .texOffs(83, 32).addBox(-6F, -6F, -3F, 1F, 1F, 5F, new CubeDeformation(0F))
            .texOffs(90, 47).addBox(-5F, -6F, -4F, 3F, 1F, 1F, new CubeDeformation(0F))
            .texOffs(9, 50).addBox(6F, -6F, -1F, 1F, 1F, 1F, new CubeDeformation(0F))
            .texOffs(14, 50).addBox(-7F, -6F, -1F, 1F, 1F, 1F, new CubeDeformation(0F))
            .texOffs(37, 47).addBox(1F, -2F, 2F, 4F, 1F, 1F, new CubeDeformation(0F))
            .texOffs(96, 32).addBox(5F, -2F, -3F, 1F, 1F, 5F, new CubeDeformation(0F))
            .texOffs(99, 47).addBox(2F, -2F, -4F, 3F, 1F, 1F, new CubeDeformation(0F))
            .texOffs(48, 47).addBox(-5F, -2F, 2F, 4F, 1F, 1F, new CubeDeformation(0F))
            .texOffs(109, 32).addBox(-6F, -2F, -3F, 1F, 1F, 5F, new CubeDeformation(0F))
            .texOffs(108, 47).addBox(-5F, -2F, -4F, 3F, 1F, 1F, new CubeDeformation(0F))
            .texOffs(19, 50).addBox(6F, -2F, -1F, 1F, 1F, 1F, new CubeDeformation(0F))
            .texOffs(24, 50).addBox(-7F, -2F, -1F, 1F, 1F, 1F, new CubeDeformation(0F))
            .texOffs(59, 47).addBox(1F, 2F, 2F, 4F, 1F, 1F, new CubeDeformation(0F))
            .texOffs(0, 40).addBox(5F, 2F, -3F, 1F, 1F, 5F, new CubeDeformation(0F))
            .texOffs(117, 47).addBox(2F, 2F, -4F, 3F, 1F, 1F, new CubeDeformation(0F))
            .texOffs(70, 47).addBox(-5F, 2F, 2F, 4F, 1F, 1F, new CubeDeformation(0F))
            .texOffs(13, 40).addBox(-6F, 2F, -3F, 1F, 1F, 5F, new CubeDeformation(0F))
            .texOffs(0, 50).addBox(-5F, 2F, -4F, 3F, 1F, 1F, new CubeDeformation(0F))
            .texOffs(29, 50).addBox(6F, 2F, -1F, 1F, 1F, 1F, new CubeDeformation(0F))
            .texOffs(34, 50).addBox(-7F, 2F, -1F, 1F, 1F, 1F, new CubeDeformation(0F)), PartPose.offset(0F, 0F, 0F));
        PartDefinition p_heart = p_body.addOrReplaceChild("heart", CubeListBuilder.create()
            .texOffs(81, 22).addBox(-2F, -2F, -2F, 4F, 4F, 4F, new CubeDeformation(0F)), PartPose.offset(0F, -2F, 0F));
        PartDefinition p_wrap = p_heart.addOrReplaceChild("wrap", CubeListBuilder.create()
            .texOffs(110, 40).addBox(-3F, -0.5F, -2.5F, 6F, 1F, 1F, new CubeDeformation(0F))
            .texOffs(55, 32).addBox(-0.5F, -3F, -2.5F, 1F, 6F, 1F, new CubeDeformation(0F))
            .texOffs(0, 47).addBox(-3F, -0.5F, 2F, 6F, 1F, 1F, new CubeDeformation(0F))
            .texOffs(60, 32).addBox(-0.5F, -3F, 2F, 1F, 6F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 0F, 0F, 0F, 0F, 0.7854F));
        PartDefinition p_head = p_body.addOrReplaceChild("head", CubeListBuilder.create()
            .texOffs(31, 0).addBox(-2.5F, -7F, -1F, 5F, 7F, 5F, new CubeDeformation(0F))
            .texOffs(70, 0).addBox(-3.5F, -9F, -3F, 7F, 9F, 2F, new CubeDeformation(0F)), PartPose.offset(0F, -12F, 0F));
        PartDefinition p_crownC = p_head.addOrReplaceChild("crownC", CubeListBuilder.create()
            .texOffs(65, 32).addBox(-0.5F, -6F, -0.5F, 1F, 6F, 1F, new CubeDeformation(0F))
            .texOffs(39, 50).addBox(-0.5F, -7F, -0.5F, 1F, 1F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, -9F, -1F, -0.3F, 0F, 0F));
        PartDefinition p_crownL = p_head.addOrReplaceChild("crownL", CubeListBuilder.create()
            .texOffs(54, 40).addBox(-0.5F, -5F, -0.5F, 1F, 5F, 1F, new CubeDeformation(0F))
            .texOffs(44, 50).addBox(-0.5F, -6F, -0.5F, 1F, 1F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(2F, -8.5F, -1.5F, -0.1F, 0F, -0.5F));
        PartDefinition p_crownR = p_head.addOrReplaceChild("crownR", CubeListBuilder.create()
            .texOffs(59, 40).addBox(-0.5F, -5F, -0.5F, 1F, 5F, 1F, new CubeDeformation(0F))
            .texOffs(49, 50).addBox(-0.5F, -6F, -0.5F, 1F, 1F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(-2F, -8.5F, -1.5F, -0.1F, 0F, 0.5F));
        PartDefinition p_armL = p_body.addOrReplaceChild("armL", CubeListBuilder.create()
            .texOffs(52, 0).addBox(-1F, -1F, -1F, 2F, 10F, 2F, new CubeDeformation(0F))
            .texOffs(54, 50).addBox(1F, 3F, -0.5F, 1F, 1F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(5.5F, -10.5F, 0.5F, 0F, 0F, -0.3F));
        PartDefinition p_foreL = p_armL.addOrReplaceChild("foreL", CubeListBuilder.create()
            .texOffs(64, 40).addBox(-1F, 0F, -1F, 2F, 3F, 2F, new CubeDeformation(0F))
            .texOffs(9, 0).addBox(-1.5F, 3F, -1F, 3F, 14F, 2F, new CubeDeformation(0F))
            .texOffs(73, 40).addBox(-1F, 17F, -1F, 2F, 3F, 2F, new CubeDeformation(0F))
            .texOffs(100, 40).addBox(-0.5F, 20F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F))
            .texOffs(59, 50).addBox(1.5F, 6F, -0.5F, 1F, 1F, 1F, new CubeDeformation(0F))
            .texOffs(64, 50).addBox(1.5F, 11F, -0.5F, 1F, 1F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 9F, 0F, -0.55F, 0F, 0.3F));
        PartDefinition p_wispL = p_body.addOrReplaceChild("wispL", CubeListBuilder.create(), PartPose.offset(4.5F, -12F, 0.5F));
        PartDefinition p_wispL_p0 = p_wispL.addOrReplaceChild("wispL_p0", CubeListBuilder.create()
            .texOffs(26, 40).addBox(-1.5F, -6F, 0F, 3F, 6F, 0F, new CubeDeformation(0F)), PartPose.offset(0F, 0F, 0F));
        PartDefinition p_wispL_p1 = p_wispL.addOrReplaceChild("wispL_p1", CubeListBuilder.create()
            .texOffs(33, 40).addBox(-1.5F, -6F, 0F, 3F, 6F, 0F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 0F, 0F, 0F, 1.5708F, 0F));
        PartDefinition p_armR = p_body.addOrReplaceChild("armR", CubeListBuilder.create()
            .texOffs(61, 0).addBox(-1F, -1F, -1F, 2F, 10F, 2F, new CubeDeformation(0F))
            .texOffs(69, 50).addBox(-2F, 3F, -0.5F, 1F, 1F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(-5.5F, -10.5F, 0.5F, 0F, 0F, 0.3F));
        PartDefinition p_foreR = p_armR.addOrReplaceChild("foreR", CubeListBuilder.create()
            .texOffs(82, 40).addBox(-1F, 0F, -1F, 2F, 3F, 2F, new CubeDeformation(0F))
            .texOffs(20, 0).addBox(-1.5F, 3F, -1F, 3F, 14F, 2F, new CubeDeformation(0F))
            .texOffs(91, 40).addBox(-1F, 17F, -1F, 2F, 3F, 2F, new CubeDeformation(0F))
            .texOffs(105, 40).addBox(-0.5F, 20F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F))
            .texOffs(74, 50).addBox(-2.5F, 6F, -0.5F, 1F, 1F, 1F, new CubeDeformation(0F))
            .texOffs(79, 50).addBox(-2.5F, 11F, -0.5F, 1F, 1F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 9F, 0F, -0.55F, 0F, -0.3F));
        PartDefinition p_wispR = p_body.addOrReplaceChild("wispR", CubeListBuilder.create(), PartPose.offset(-4.5F, -12F, 0.5F));
        PartDefinition p_wispR_p0 = p_wispR.addOrReplaceChild("wispR_p0", CubeListBuilder.create()
            .texOffs(40, 40).addBox(-1.5F, -6F, 0F, 3F, 6F, 0F, new CubeDeformation(0F)), PartPose.offset(0F, 0F, 0F));
        PartDefinition p_wispR_p1 = p_wispR.addOrReplaceChild("wispR_p1", CubeListBuilder.create()
            .texOffs(47, 40).addBox(-1.5F, -6F, 0F, 3F, 6F, 0F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 0F, 0F, 0F, 1.5708F, 0F));
        PartDefinition p_tail = p_body.addOrReplaceChild("tail", CubeListBuilder.create(), PartPose.offset(0F, 9F, 0.5F));
        PartDefinition p_tail_p0 = p_tail.addOrReplaceChild("tail_p0", CubeListBuilder.create()
            .texOffs(89, 0).addBox(-6F, 0F, 0F, 12F, 9F, 0F, new CubeDeformation(0F)), PartPose.offset(0F, 0F, 0F));
        PartDefinition p_tail_p1 = p_tail.addOrReplaceChild("tail_p1", CubeListBuilder.create()
            .texOffs(0, 22).addBox(-6F, 0F, 0F, 12F, 9F, 0F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 0F, 0F, 0F, 1.0472F, 0F));
        PartDefinition p_tail_p2 = p_tail.addOrReplaceChild("tail_p2", CubeListBuilder.create()
            .texOffs(25, 22).addBox(-6F, 0F, 0F, 12F, 9F, 0F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 0F, 0F, 0F, 2.0944F, 0F));
        PartDefinition p_tail2 = p_tail.addOrReplaceChild("tail2", CubeListBuilder.create(), PartPose.offsetAndRotation(0F, 9F, 0F, 0.08F, 0F, 0F));
        PartDefinition p_tail2_p0 = p_tail2.addOrReplaceChild("tail2_p0", CubeListBuilder.create()
            .texOffs(98, 22).addBox(-4.5F, 0F, 0F, 9F, 7F, 0F, new CubeDeformation(0F)), PartPose.offset(0F, 0F, 0F));
        PartDefinition p_tail2_p1 = p_tail2.addOrReplaceChild("tail2_p1", CubeListBuilder.create()
            .texOffs(0, 32).addBox(-4.5F, 0F, 0F, 9F, 7F, 0F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 0F, 0F, 0F, 1.0472F, 0F));
        PartDefinition p_tail2_p2 = p_tail2.addOrReplaceChild("tail2_p2", CubeListBuilder.create()
            .texOffs(19, 32).addBox(-4.5F, 0F, 0F, 9F, 7F, 0F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 0F, 0F, 0F, 2.0944F, 0F));
        return LayerDefinition.create(mesh, 128, 64);
    }

    private ThornLayer() {
    }
}
