package dev.twilightreckoning.client.gen;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** Written by tools/bossmodels/keeper.py from the same spec that paints the texture. Edit the spec, not this file. */
public final class KeeperLayer {
    public static LayerDefinition create() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(), PartPose.ZERO);
        PartDefinition p_thighL = root.addOrReplaceChild("thighL", CubeListBuilder.create()
            .texOffs(112, 0).addBox(-1.5F, -0.5F, -1.5F, 3F, 8F, 3F, new CubeDeformation(0F)), PartPose.offset(2F, 8F, 0.5F));
        PartDefinition p_shinL = p_thighL.addOrReplaceChild("shinL", CubeListBuilder.create()
            .texOffs(110, 38).addBox(-1.5F, -1F, -2F, 3F, 2F, 3F, new CubeDeformation(0F))
            .texOffs(39, 17).addBox(-1.5F, 0F, -1.5F, 3F, 7F, 3F, new CubeDeformation(0F))
            .texOffs(60, 29).addBox(0.5F, -1.5F, -2.5F, 3F, 3F, 3F, new CubeDeformation(0F)), PartPose.offset(0F, 7.5F, 0F));
        PartDefinition p_footL = p_shinL.addOrReplaceChild("footL", CubeListBuilder.create()
            .texOffs(29, 38).addBox(-2F, 0.5F, -2.5F, 4F, 1F, 4F, new CubeDeformation(0F)), PartPose.offset(0F, 7F, 0F));
        PartDefinition p_toeL0_0 = p_footL.addOrReplaceChild("toeL0_0", CubeListBuilder.create()
            .texOffs(0, 56).addBox(-1F, 0F, -0.5F, 2F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(-0.9F, 1F, -2F, -1.5708F, -0.5F, 0F));
        PartDefinition p_toeL0_1 = p_toeL0_0.addOrReplaceChild("toeL0_1", CubeListBuilder.create()
            .texOffs(63, 56).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 1.7F, 0F, 0F, 0.25F, 0F));
        PartDefinition p_toeL1_0 = p_footL.addOrReplaceChild("toeL1_0", CubeListBuilder.create()
            .texOffs(7, 56).addBox(-1F, 0F, -0.5F, 2F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 1F, -2F, -1.5708F, 0.05F, 0F));
        PartDefinition p_toeL1_1 = p_toeL1_0.addOrReplaceChild("toeL1_1", CubeListBuilder.create()
            .texOffs(68, 56).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 1.7F, 0F, 0F, -0.25F, 0F));
        PartDefinition p_toeL2_0 = p_footL.addOrReplaceChild("toeL2_0", CubeListBuilder.create()
            .texOffs(14, 56).addBox(-1F, 0F, -0.5F, 2F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0.9F, 1F, -2F, -1.5708F, 0.55F, 0F));
        PartDefinition p_toeL2_1 = p_toeL2_0.addOrReplaceChild("toeL2_1", CubeListBuilder.create()
            .texOffs(73, 56).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 1.7F, 0F, 0F, 0.25F, 0F));
        PartDefinition p_toeL3_0 = p_footL.addOrReplaceChild("toeL3_0", CubeListBuilder.create()
            .texOffs(21, 56).addBox(-1F, 0F, -0.5F, 2F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0.5F, 1F, 1.2F, 1.5708F, 0.3F, 0F));
        PartDefinition p_toeL3_1 = p_toeL3_0.addOrReplaceChild("toeL3_1", CubeListBuilder.create()
            .texOffs(78, 56).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 1.7F, 0F, 0F, -0.25F, 0F));
        PartDefinition p_thighR = root.addOrReplaceChild("thighR", CubeListBuilder.create()
            .texOffs(0, 17).addBox(-1.5F, -0.5F, -1.5F, 3F, 8F, 3F, new CubeDeformation(0F)), PartPose.offset(-2F, 8F, 0.5F));
        PartDefinition p_shinR = p_thighR.addOrReplaceChild("shinR", CubeListBuilder.create()
            .texOffs(0, 45).addBox(-1.5F, -1F, -2F, 3F, 2F, 3F, new CubeDeformation(0F))
            .texOffs(52, 17).addBox(-1.5F, 0F, -1.5F, 3F, 7F, 3F, new CubeDeformation(0F))
            .texOffs(73, 29).addBox(-3.5F, -1.5F, -2.5F, 3F, 3F, 3F, new CubeDeformation(0F)), PartPose.offset(0F, 7.5F, 0F));
        PartDefinition p_footR = p_shinR.addOrReplaceChild("footR", CubeListBuilder.create()
            .texOffs(46, 38).addBox(-2F, 0.5F, -2.5F, 4F, 1F, 4F, new CubeDeformation(0F)), PartPose.offset(0F, 7F, 0F));
        PartDefinition p_toeR0_0 = p_footR.addOrReplaceChild("toeR0_0", CubeListBuilder.create()
            .texOffs(28, 56).addBox(-1F, 0F, -0.5F, 2F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0.9F, 1F, -2F, -1.5708F, 0.5F, 0F));
        PartDefinition p_toeR0_1 = p_toeR0_0.addOrReplaceChild("toeR0_1", CubeListBuilder.create()
            .texOffs(83, 56).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 1.7F, 0F, 0F, -0.25F, 0F));
        PartDefinition p_toeR1_0 = p_footR.addOrReplaceChild("toeR1_0", CubeListBuilder.create()
            .texOffs(35, 56).addBox(-1F, 0F, -0.5F, 2F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 1F, -2F, -1.5708F, -0.05F, 0F));
        PartDefinition p_toeR1_1 = p_toeR1_0.addOrReplaceChild("toeR1_1", CubeListBuilder.create()
            .texOffs(88, 56).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 1.7F, 0F, 0F, 0.25F, 0F));
        PartDefinition p_toeR2_0 = p_footR.addOrReplaceChild("toeR2_0", CubeListBuilder.create()
            .texOffs(42, 56).addBox(-1F, 0F, -0.5F, 2F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(-0.9F, 1F, -2F, -1.5708F, -0.55F, 0F));
        PartDefinition p_toeR2_1 = p_toeR2_0.addOrReplaceChild("toeR2_1", CubeListBuilder.create()
            .texOffs(93, 56).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 1.7F, 0F, 0F, -0.25F, 0F));
        PartDefinition p_toeR3_0 = p_footR.addOrReplaceChild("toeR3_0", CubeListBuilder.create()
            .texOffs(49, 56).addBox(-1F, 0F, -0.5F, 2F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(-0.5F, 1F, 1.2F, 1.5708F, -0.3F, 0F));
        PartDefinition p_toeR3_1 = p_toeR3_0.addOrReplaceChild("toeR3_1", CubeListBuilder.create()
            .texOffs(98, 56).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 1.7F, 0F, 0F, 0.25F, 0F));
        PartDefinition p_torso = root.addOrReplaceChild("torso", CubeListBuilder.create()
            .texOffs(71, 17).addBox(-3.5F, -2F, -3F, 7F, 2F, 6F, new CubeDeformation(0F))
            .texOffs(86, 0).addBox(-3F, -7F, -2.5F, 6F, 7F, 5F, new CubeDeformation(0F))
            .texOffs(51, 0).addBox(-6F, -14F, -2.5F, 12F, 7F, 5F, new CubeDeformation(0F))
            .texOffs(34, 29).addBox(-5F, -13.5F, 2.5F, 10F, 6F, 1F, new CubeDeformation(0F))
            .texOffs(56, 56).addBox(-1F, -10.5F, -3.5F, 2F, 2F, 1F, new CubeDeformation(0F))
            .texOffs(86, 29).addBox(2.5F, -2.5F, -2F, 3F, 3F, 3F, new CubeDeformation(0F))
            .texOffs(99, 29).addBox(-5.5F, -2.5F, -2F, 3F, 3F, 3F, new CubeDeformation(0F))
            .texOffs(112, 29).addBox(-2F, -12F, 3F, 4F, 4F, 2F, new CubeDeformation(0F)), PartPose.offset(0F, 8F, 0F));
        PartDefinition p_head = p_torso.addOrReplaceChild("head", CubeListBuilder.create()
            .texOffs(0, 0).addBox(-3F, -10F, -3F, 6F, 10F, 6F, new CubeDeformation(0F))
            .texOffs(98, 17).addBox(-3F, -12F, -3F, 6F, 2F, 6F, new CubeDeformation(0F))
            .texOffs(63, 38).addBox(-2F, -13F, -2F, 4F, 1F, 4F, new CubeDeformation(0F))
            .texOffs(20, 64).addBox(-3F, -8F, -4F, 6F, 1F, 1F, new CubeDeformation(0F))
            .texOffs(109, 0).addBox(-0.5F, -7F, -4.05F, 1F, 12F, 0F, new CubeDeformation(0F))
            .texOffs(65, 17).addBox(-3.5F, -7F, -4.05F, 1F, 10F, 0F, new CubeDeformation(0F))
            .texOffs(68, 17).addBox(2.5F, -7F, -4.05F, 1F, 9F, 0F, new CubeDeformation(0F))
            .texOffs(57, 29).addBox(-2.5F, -3F, -4.05F, 1F, 7F, 0F, new CubeDeformation(0F))
            .texOffs(26, 38).addBox(1.5F, -3F, -4.05F, 1F, 6F, 0F, new CubeDeformation(0F)), PartPose.offset(0F, -14F, 0F));
        PartDefinition p_branchL0 = p_head.addOrReplaceChild("branchL0", CubeListBuilder.create()
            .texOffs(39, 45).addBox(-1F, 0F, -1F, 2F, 3F, 2F, new CubeDeformation(0F)), PartPose.offsetAndRotation(2.4F, -9F, 0F, 0F, 0F, -2.0416F));
        PartDefinition p_branchL1 = p_branchL0.addOrReplaceChild("branchL1", CubeListBuilder.create()
            .texOffs(0, 51).addBox(-1F, 0F, -0.5F, 2F, 3F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 2.7F, 0F, 0F, 0F, -0.2F));
        PartDefinition p_branchL2 = p_branchL1.addOrReplaceChild("branchL2", CubeListBuilder.create()
            .texOffs(14, 51).addBox(-0.5F, 0F, -0.5F, 1F, 3F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 2.7F, 0F, 0F, 0F, -0.24F));
        PartDefinition p_branchL3 = p_branchL2.addOrReplaceChild("branchL3", CubeListBuilder.create()
            .texOffs(103, 56).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 2.7F, 0F, 0F, 0F, -0.2F));
        PartDefinition p_branchL4 = p_branchL3.addOrReplaceChild("branchL4", CubeListBuilder.create()
            .texOffs(108, 56).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F))
            .texOffs(0, 38).addBox(-1.5F, 0.5F, -1.5F, 3F, 3F, 3F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 1.7F, 0F, 0F, 0F, -0.18F));
        PartDefinition p_twigLA0 = p_branchL1.addOrReplaceChild("twigLA0", CubeListBuilder.create()
            .texOffs(19, 51).addBox(-0.5F, 0F, -0.5F, 1F, 3F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 2F, 0F, 0F, 0F, 0.8F));
        PartDefinition p_twigLA1 = p_twigLA0.addOrReplaceChild("twigLA1", CubeListBuilder.create()
            .texOffs(113, 56).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F))
            .texOffs(89, 45).addBox(-1F, 1F, -1F, 2F, 2F, 2F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 2.7F, 0F, 0F, 0F, -0.3F));
        PartDefinition p_twigLB0 = p_branchL3.addOrReplaceChild("twigLB0", CubeListBuilder.create()
            .texOffs(118, 56).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 1.2F, 0F, 0F, 0F, -0.8F));
        PartDefinition p_twigLB1 = p_twigLB0.addOrReplaceChild("twigLB1", CubeListBuilder.create()
            .texOffs(123, 56).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 1.7F, 0F, 0F, 0F, 0.3F));
        PartDefinition p_boughL0 = p_head.addOrReplaceChild("boughL0", CubeListBuilder.create()
            .texOffs(75, 45).addBox(-1F, 0F, -0.5F, 2F, 4F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(2.4F, -4F, 0F, 0F, 0F, -1.2916F));
        PartDefinition p_boughL1 = p_boughL0.addOrReplaceChild("boughL1", CubeListBuilder.create()
            .texOffs(24, 51).addBox(-0.5F, 0F, -0.5F, 1F, 3F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 3.7F, 0F, 0F, 0F, -0.35F));
        PartDefinition p_boughL2 = p_boughL1.addOrReplaceChild("boughL2", CubeListBuilder.create()
            .texOffs(29, 51).addBox(-0.5F, 0F, -0.5F, 1F, 3F, 1F, new CubeDeformation(0F))
            .texOffs(98, 45).addBox(-1F, 1.5F, -1F, 2F, 2F, 2F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 2.7F, 0F, 0F, 0F, -0.4F));
        PartDefinition p_twigLC0 = p_boughL0.addOrReplaceChild("twigLC0", CubeListBuilder.create()
            .texOffs(0, 60).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 2.5F, 0F, 0F, 0F, 0.9F));
        PartDefinition p_twigLC1 = p_twigLC0.addOrReplaceChild("twigLC1", CubeListBuilder.create()
            .texOffs(5, 60).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 1.7F, 0F, 0F, 0F, 0.2F));
        PartDefinition p_mossLA0 = p_boughL0.addOrReplaceChild("mossLA0", CubeListBuilder.create()
            .texOffs(34, 51).addBox(-0.5F, 0F, -0.5F, 1F, 3F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 3.2F, 0.6F, 0F, 0F, 1.3416F));
        PartDefinition p_mossLA1 = p_mossLA0.addOrReplaceChild("mossLA1", CubeListBuilder.create()
            .texOffs(10, 60).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 2.7F, 0F, 0F, 0F, -0.06F));
        PartDefinition p_mossLA2 = p_mossLA1.addOrReplaceChild("mossLA2", CubeListBuilder.create()
            .texOffs(15, 60).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 1.7F, 0F, 0F, 0F, 0.08F));
        PartDefinition p_mossLB0 = p_boughL1.addOrReplaceChild("mossLB0", CubeListBuilder.create()
            .texOffs(39, 51).addBox(-0.5F, 0F, -0.5F, 1F, 3F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 2.4F, -0.6F, 0F, 0F, 1.5916F));
        PartDefinition p_mossLB1 = p_mossLB0.addOrReplaceChild("mossLB1", CubeListBuilder.create()
            .texOffs(20, 60).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 2.7F, 0F, 0F, 0F, 0.07F));
        PartDefinition p_branchR0 = p_head.addOrReplaceChild("branchR0", CubeListBuilder.create()
            .texOffs(48, 45).addBox(-1F, 0F, -1F, 2F, 3F, 2F, new CubeDeformation(0F)), PartPose.offsetAndRotation(-2.4F, -9F, 0F, 0F, 0F, 2.0416F));
        PartDefinition p_branchR1 = p_branchR0.addOrReplaceChild("branchR1", CubeListBuilder.create()
            .texOffs(7, 51).addBox(-1F, 0F, -0.5F, 2F, 3F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 2.7F, 0F, 0F, 0F, 0.2F));
        PartDefinition p_branchR2 = p_branchR1.addOrReplaceChild("branchR2", CubeListBuilder.create()
            .texOffs(44, 51).addBox(-0.5F, 0F, -0.5F, 1F, 3F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 2.7F, 0F, 0F, 0F, 0.24F));
        PartDefinition p_branchR3 = p_branchR2.addOrReplaceChild("branchR3", CubeListBuilder.create()
            .texOffs(25, 60).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 2.7F, 0F, 0F, 0F, 0.2F));
        PartDefinition p_branchR4 = p_branchR3.addOrReplaceChild("branchR4", CubeListBuilder.create()
            .texOffs(30, 60).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F))
            .texOffs(13, 38).addBox(-1.5F, 0.5F, -1.5F, 3F, 3F, 3F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 1.7F, 0F, 0F, 0F, 0.18F));
        PartDefinition p_twigRA0 = p_branchR1.addOrReplaceChild("twigRA0", CubeListBuilder.create()
            .texOffs(49, 51).addBox(-0.5F, 0F, -0.5F, 1F, 3F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 2F, 0F, 0F, 0F, -0.8F));
        PartDefinition p_twigRA1 = p_twigRA0.addOrReplaceChild("twigRA1", CubeListBuilder.create()
            .texOffs(35, 60).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F))
            .texOffs(107, 45).addBox(-1F, 1F, -1F, 2F, 2F, 2F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 2.7F, 0F, 0F, 0F, 0.3F));
        PartDefinition p_twigRB0 = p_branchR3.addOrReplaceChild("twigRB0", CubeListBuilder.create()
            .texOffs(40, 60).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 1.2F, 0F, 0F, 0F, 0.8F));
        PartDefinition p_twigRB1 = p_twigRB0.addOrReplaceChild("twigRB1", CubeListBuilder.create()
            .texOffs(45, 60).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 1.7F, 0F, 0F, 0F, -0.3F));
        PartDefinition p_boughR0 = p_head.addOrReplaceChild("boughR0", CubeListBuilder.create()
            .texOffs(82, 45).addBox(-1F, 0F, -0.5F, 2F, 4F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(-2.4F, -4F, 0F, 0F, 0F, 1.2916F));
        PartDefinition p_boughR1 = p_boughR0.addOrReplaceChild("boughR1", CubeListBuilder.create()
            .texOffs(54, 51).addBox(-0.5F, 0F, -0.5F, 1F, 3F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 3.7F, 0F, 0F, 0F, 0.35F));
        PartDefinition p_boughR2 = p_boughR1.addOrReplaceChild("boughR2", CubeListBuilder.create()
            .texOffs(59, 51).addBox(-0.5F, 0F, -0.5F, 1F, 3F, 1F, new CubeDeformation(0F))
            .texOffs(116, 45).addBox(-1F, 1.5F, -1F, 2F, 2F, 2F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 2.7F, 0F, 0F, 0F, 0.4F));
        PartDefinition p_twigRC0 = p_boughR0.addOrReplaceChild("twigRC0", CubeListBuilder.create()
            .texOffs(50, 60).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 2.5F, 0F, 0F, 0F, -0.9F));
        PartDefinition p_twigRC1 = p_twigRC0.addOrReplaceChild("twigRC1", CubeListBuilder.create()
            .texOffs(55, 60).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 1.7F, 0F, 0F, 0F, -0.2F));
        PartDefinition p_mossRA0 = p_boughR0.addOrReplaceChild("mossRA0", CubeListBuilder.create()
            .texOffs(64, 51).addBox(-0.5F, 0F, -0.5F, 1F, 3F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 3.2F, 0.6F, 0F, 0F, -1.3416F));
        PartDefinition p_mossRA1 = p_mossRA0.addOrReplaceChild("mossRA1", CubeListBuilder.create()
            .texOffs(60, 60).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 2.7F, 0F, 0F, 0F, 0.06F));
        PartDefinition p_mossRA2 = p_mossRA1.addOrReplaceChild("mossRA2", CubeListBuilder.create()
            .texOffs(65, 60).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 1.7F, 0F, 0F, 0F, -0.08F));
        PartDefinition p_mossRB0 = p_boughR1.addOrReplaceChild("mossRB0", CubeListBuilder.create()
            .texOffs(69, 51).addBox(-0.5F, 0F, -0.5F, 1F, 3F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 2.4F, -0.6F, 0F, 0F, -1.5916F));
        PartDefinition p_mossRB1 = p_mossRB0.addOrReplaceChild("mossRB1", CubeListBuilder.create()
            .texOffs(70, 60).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 2.7F, 0F, 0F, 0F, -0.07F));
        PartDefinition p_armL = p_torso.addOrReplaceChild("armL", CubeListBuilder.create()
            .texOffs(25, 0).addBox(-1.5F, -1.5F, -1.5F, 3F, 10F, 3F, new CubeDeformation(0F))
            .texOffs(0, 29).addBox(-1.5F, -3.5F, -2F, 4F, 4F, 4F, new CubeDeformation(0F)), PartPose.offsetAndRotation(7.5F, -12.5F, 0.5F, 0F, 0F, -0.06F));
        PartDefinition p_spurL0 = p_armL.addOrReplaceChild("spurL0", CubeListBuilder.create()
            .texOffs(57, 45).addBox(-1F, 0F, -1F, 2F, 3F, 2F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0.3F, -1.2F, 0F, 0F, 0F, -2.8416F));
        PartDefinition p_spurL1 = p_spurL0.addOrReplaceChild("spurL1", CubeListBuilder.create()
            .texOffs(75, 60).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 2.7F, 0F, 0F, 0F, 0.3F));
        PartDefinition p_foreL = p_armL.addOrReplaceChild("foreL", CubeListBuilder.create()
            .texOffs(80, 38).addBox(-2F, -0.5F, -1.5F, 4F, 2F, 3F, new CubeDeformation(0F))
            .texOffs(13, 17).addBox(-1.5F, 1F, -1.5F, 3F, 8F, 3F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 8.5F, 0F, -0.05F, 0F, 0F));
        PartDefinition p_armmossL0 = p_foreL.addOrReplaceChild("armmossL0", CubeListBuilder.create()
            .texOffs(74, 51).addBox(-0.5F, 0F, -0.5F, 1F, 3F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(2F, 1.6F, 0.3F, 0.05F, 0F, 0.06F));
        PartDefinition p_armmossL1 = p_armmossL0.addOrReplaceChild("armmossL1", CubeListBuilder.create()
            .texOffs(80, 60).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 2.7F, 0F, 0.04F, 0F, 0F));
        PartDefinition p_armmossL2 = p_armmossL1.addOrReplaceChild("armmossL2", CubeListBuilder.create()
            .texOffs(85, 60).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 1.7F, 0F, -0.05F, 0F, 0F));
        PartDefinition p_handL = p_foreL.addOrReplaceChild("handL", CubeListBuilder.create()
            .texOffs(13, 45).addBox(-1.5F, 0F, -1.5F, 3F, 2F, 3F, new CubeDeformation(0F)), PartPose.offset(0F, 9F, 0F));
        PartDefinition p_fingerL0_0 = p_handL.addOrReplaceChild("fingerL0_0", CubeListBuilder.create()
            .texOffs(79, 51).addBox(-0.5F, 0F, -0.5F, 1F, 3F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(-1F, 1.6F, -0.5F, -0.12F, 0F, 0.2F));
        PartDefinition p_fingerL0_1 = p_fingerL0_0.addOrReplaceChild("fingerL0_1", CubeListBuilder.create()
            .texOffs(90, 60).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 2.7F, 0F, -0.22F, 0F, 0F));
        PartDefinition p_fingerL1_0 = p_handL.addOrReplaceChild("fingerL1_0", CubeListBuilder.create()
            .texOffs(84, 51).addBox(-0.5F, 0F, -0.5F, 1F, 3F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 1.6F, -0.5F, -0.12F, 0F, 0F));
        PartDefinition p_fingerL1_1 = p_fingerL1_0.addOrReplaceChild("fingerL1_1", CubeListBuilder.create()
            .texOffs(95, 60).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 2.7F, 0F, -0.22F, 0F, 0F));
        PartDefinition p_fingerL2_0 = p_handL.addOrReplaceChild("fingerL2_0", CubeListBuilder.create()
            .texOffs(89, 51).addBox(-0.5F, 0F, -0.5F, 1F, 3F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(1F, 1.6F, -0.5F, -0.12F, 0F, -0.2F));
        PartDefinition p_fingerL2_1 = p_fingerL2_0.addOrReplaceChild("fingerL2_1", CubeListBuilder.create()
            .texOffs(100, 60).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 2.7F, 0F, -0.22F, 0F, 0F));
        PartDefinition p_fingerL3_0 = p_handL.addOrReplaceChild("fingerL3_0", CubeListBuilder.create()
            .texOffs(94, 51).addBox(-0.5F, 0F, -0.5F, 1F, 3F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 1.6F, 1F, 0.35F, 0F, 0F));
        PartDefinition p_fingerL3_1 = p_fingerL3_0.addOrReplaceChild("fingerL3_1", CubeListBuilder.create()
            .texOffs(105, 60).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 2.7F, 0F, 0.22F, 0F, 0F));
        PartDefinition p_armR = p_torso.addOrReplaceChild("armR", CubeListBuilder.create()
            .texOffs(38, 0).addBox(-1.5F, -1.5F, -1.5F, 3F, 10F, 3F, new CubeDeformation(0F))
            .texOffs(17, 29).addBox(-2.5F, -3.5F, -2F, 4F, 4F, 4F, new CubeDeformation(0F)), PartPose.offsetAndRotation(-7.5F, -12.5F, 0.5F, 0F, 0F, 0.06F));
        PartDefinition p_spurR0 = p_armR.addOrReplaceChild("spurR0", CubeListBuilder.create()
            .texOffs(66, 45).addBox(-1F, 0F, -1F, 2F, 3F, 2F, new CubeDeformation(0F)), PartPose.offsetAndRotation(-0.3F, -1.2F, 0F, 0F, 0F, 2.8416F));
        PartDefinition p_spurR1 = p_spurR0.addOrReplaceChild("spurR1", CubeListBuilder.create()
            .texOffs(110, 60).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 2.7F, 0F, 0F, 0F, -0.3F));
        PartDefinition p_foreR = p_armR.addOrReplaceChild("foreR", CubeListBuilder.create()
            .texOffs(95, 38).addBox(-2F, -0.5F, -1.5F, 4F, 2F, 3F, new CubeDeformation(0F))
            .texOffs(26, 17).addBox(-1.5F, 1F, -1.5F, 3F, 8F, 3F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 8.5F, 0F, -0.05F, 0F, 0F));
        PartDefinition p_armmossR0 = p_foreR.addOrReplaceChild("armmossR0", CubeListBuilder.create()
            .texOffs(99, 51).addBox(-0.5F, 0F, -0.5F, 1F, 3F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(-2F, 1.6F, 0.3F, 0.05F, 0F, -0.06F));
        PartDefinition p_armmossR1 = p_armmossR0.addOrReplaceChild("armmossR1", CubeListBuilder.create()
            .texOffs(115, 60).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 2.7F, 0F, 0.04F, 0F, 0F));
        PartDefinition p_armmossR2 = p_armmossR1.addOrReplaceChild("armmossR2", CubeListBuilder.create()
            .texOffs(120, 60).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 1.7F, 0F, -0.05F, 0F, 0F));
        PartDefinition p_handR = p_foreR.addOrReplaceChild("handR", CubeListBuilder.create()
            .texOffs(26, 45).addBox(-1.5F, 0F, -1.5F, 3F, 2F, 3F, new CubeDeformation(0F)), PartPose.offset(0F, 9F, 0F));
        PartDefinition p_fingerR0_0 = p_handR.addOrReplaceChild("fingerR0_0", CubeListBuilder.create()
            .texOffs(104, 51).addBox(-0.5F, 0F, -0.5F, 1F, 3F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(-1F, 1.6F, -0.5F, -0.12F, 0F, 0.2F));
        PartDefinition p_fingerR0_1 = p_fingerR0_0.addOrReplaceChild("fingerR0_1", CubeListBuilder.create()
            .texOffs(0, 64).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 2.7F, 0F, -0.22F, 0F, 0F));
        PartDefinition p_fingerR1_0 = p_handR.addOrReplaceChild("fingerR1_0", CubeListBuilder.create()
            .texOffs(109, 51).addBox(-0.5F, 0F, -0.5F, 1F, 3F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 1.6F, -0.5F, -0.12F, 0F, 0F));
        PartDefinition p_fingerR1_1 = p_fingerR1_0.addOrReplaceChild("fingerR1_1", CubeListBuilder.create()
            .texOffs(5, 64).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 2.7F, 0F, -0.22F, 0F, 0F));
        PartDefinition p_fingerR2_0 = p_handR.addOrReplaceChild("fingerR2_0", CubeListBuilder.create()
            .texOffs(114, 51).addBox(-0.5F, 0F, -0.5F, 1F, 3F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(1F, 1.6F, -0.5F, -0.12F, 0F, -0.2F));
        PartDefinition p_fingerR2_1 = p_fingerR2_0.addOrReplaceChild("fingerR2_1", CubeListBuilder.create()
            .texOffs(10, 64).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 2.7F, 0F, -0.22F, 0F, 0F));
        PartDefinition p_fingerR3_0 = p_handR.addOrReplaceChild("fingerR3_0", CubeListBuilder.create()
            .texOffs(119, 51).addBox(-0.5F, 0F, -0.5F, 1F, 3F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 1.6F, 1F, 0.35F, 0F, 0F));
        PartDefinition p_fingerR3_1 = p_fingerR3_0.addOrReplaceChild("fingerR3_1", CubeListBuilder.create()
            .texOffs(15, 64).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)), PartPose.offsetAndRotation(0F, 2.7F, 0F, 0.22F, 0F, 0F));
        return LayerDefinition.create(mesh, 128, 128);
    }

    private KeeperLayer() {
    }
}
