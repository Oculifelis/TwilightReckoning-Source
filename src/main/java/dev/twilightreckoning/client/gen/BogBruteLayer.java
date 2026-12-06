package dev.twilightreckoning.client.gen;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** Written by tools/bossmodels/bog_brute.py from the same spec that paints the texture. Edit the spec, not this file. */
public final class BogBruteLayer {
    public static LayerDefinition create() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(), PartPose.ZERO);
        PartDefinition p_legL = root.addOrReplaceChild("legL", CubeListBuilder.create()
            .texOffs(180, 111).addBox(-4.5F, 0F, -5.5F, 9F, 12F, 11F, new CubeDeformation(0F)), PartPose.offset(6.5F, 12F, 0F));
        PartDefinition p_legR = root.addOrReplaceChild("legR", CubeListBuilder.create()
            .texOffs(0, 137).addBox(-4.5F, 0F, -5.5F, 9F, 12F, 11F, new CubeDeformation(0F)), PartPose.offset(-6.5F, 12F, 0F));
        PartDefinition p_body = root.addOrReplaceChild("body", CubeListBuilder.create()
            .texOffs(0, 82).addBox(-17F, -36F, -9F, 34F, 8F, 20F, new CubeDeformation(0F)), PartPose.offset(0F, 12F, 0F));
        PartDefinition p_belly = p_body.addOrReplaceChild("belly", CubeListBuilder.create()
            .texOffs(125, 49).addBox(-17F, 10F, -13F, 34F, 6F, 26F, new CubeDeformation(0F))
            .texOffs(0, 0).addBox(-20F, -8F, -15F, 40F, 18F, 30F, new CubeDeformation(0F))
            .texOffs(0, 49).addBox(-18F, -14F, -13F, 36F, 6F, 26F, new CubeDeformation(0F)), PartPose.offset(0F, -14F, -1F));
        PartDefinition p_head = p_body.addOrReplaceChild("head", CubeListBuilder.create()
            .texOffs(92, 137).addBox(-5F, -7F, -6F, 10F, 9F, 10F, new CubeDeformation(0F)), PartPose.offset(0F, -36F, -3F));
        PartDefinition p_armL = p_body.addOrReplaceChild("armL", CubeListBuilder.create()
            .texOffs(109, 82).addBox(-7F, -5F, -7F, 14F, 11F, 14F, new CubeDeformation(0F))
            .texOffs(0, 111).addBox(-3F, 6F, -6F, 10F, 13F, 12F, new CubeDeformation(0F))
            .texOffs(220, 137).addBox(-4F, -5F, -7.05F, 2F, 8F, 0F, new CubeDeformation(0F))
            .texOffs(210, 137).addBox(3F, -5F, -7.05F, 2F, 11F, 0F, new CubeDeformation(0F)), PartPose.offset(23F, -32F, 0F));
        PartDefinition p_foreL = p_armL.addOrReplaceChild("foreL", CubeListBuilder.create()
            .texOffs(45, 111).addBox(-5F, 0F, -6F, 10F, 13F, 12F, new CubeDeformation(0F)), PartPose.offset(2F, 19F, 0F));
        PartDefinition p_handL = p_foreL.addOrReplaceChild("handL", CubeListBuilder.create()
            .texOffs(41, 137).addBox(-6F, 0F, -6F, 12F, 9F, 13F, new CubeDeformation(0F)), PartPose.offset(0F, 13F, -1F));
        PartDefinition p_armR = p_body.addOrReplaceChild("armR", CubeListBuilder.create()
            .texOffs(166, 82).addBox(-7F, -5F, -7F, 14F, 11F, 14F, new CubeDeformation(0F))
            .texOffs(90, 111).addBox(-7F, 6F, -6F, 10F, 13F, 12F, new CubeDeformation(0F))
            .texOffs(225, 137).addBox(-4F, -5F, -7.05F, 2F, 8F, 0F, new CubeDeformation(0F))
            .texOffs(215, 137).addBox(3F, -5F, -7.05F, 2F, 11F, 0F, new CubeDeformation(0F)), PartPose.offset(-23F, -32F, 0F));
        PartDefinition p_foreR = p_armR.addOrReplaceChild("foreR", CubeListBuilder.create()
            .texOffs(135, 111).addBox(-5F, 0F, -6F, 10F, 13F, 12F, new CubeDeformation(0F)), PartPose.offset(-2F, 19F, 0F));
        PartDefinition p_handR = p_foreR.addOrReplaceChild("handR", CubeListBuilder.create()
            .texOffs(133, 137).addBox(-4F, 0F, -5F, 8F, 7F, 10F, new CubeDeformation(0F))
            .texOffs(183, 137).addBox(-1.5F, 3F, -15F, 3F, 3F, 10F, new CubeDeformation(0F))
            .texOffs(170, 137).addBox(-1.5F, -6F, -18F, 3F, 12F, 3F, new CubeDeformation(0F))
            .texOffs(230, 137).addBox(-1F, -8F, -16F, 2F, 2F, 2F, new CubeDeformation(0F))
            .texOffs(239, 137).addBox(-1F, -9F, -14F, 2F, 2F, 2F, new CubeDeformation(0F)), PartPose.offset(0F, 13F, -1F));
        return LayerDefinition.create(mesh, 256, 256);
    }

    private BogBruteLayer() {
    }
}
