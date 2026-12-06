package dev.twilightreckoning.boss.newboss.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.twilightreckoning.boss.thorn.ThornEntity;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.monster.vex.VexModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.VexRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;

/**
 * Stand-in look for Thorn until its own model is picked: a large, always-lit vex. Swap this one class for the real
 * model.
 */
public class ThornRenderer extends MobRenderer<ThornEntity, VexRenderState, VexModel> {
    private static final Identifier TEXTURE = Identifier.withDefaultNamespace("textures/entity/illager/vex.png");
    private static final float SCALE = 2.6F;

    public ThornRenderer(EntityRendererProvider.Context context) {
        super(context, new VexModel(context.bakeLayer(ModelLayers.VEX)), 0.3F * SCALE);
    }

    @Override
    protected int getBlockLightLevel(ThornEntity entity, BlockPos pos) {
        return 15;
    }

    @Override
    protected void scale(VexRenderState state, PoseStack poseStack) {
        poseStack.scale(SCALE, SCALE, SCALE);
    }

    @Override
    public Identifier getTextureLocation(VexRenderState state) {
        return TEXTURE;
    }

    @Override
    public VexRenderState createRenderState() {
        return new VexRenderState();
    }
}
