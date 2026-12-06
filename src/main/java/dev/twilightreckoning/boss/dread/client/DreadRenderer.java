package dev.twilightreckoning.boss.dread.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.twilightreckoning.boss.dread.DreadEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;
import twilightforest.client.model.TFModelLayers;
import twilightforest.client.model.entity.AdherentModel;
import twilightforest.client.renderer.entity.AdherentRenderer;

/**
 * Stand-in look for the Dread: Twilight Forest's robed adherent, scaled up. The real look replaces this one class
 * (and its registration in {@link DreadClient}); nothing else depends on it.
 */
public class DreadRenderer extends HumanoidMobRenderer<DreadEntity, HumanoidRenderState, AdherentModel> {
    private static final float SCALE = 1.7f;

    public DreadRenderer(EntityRendererProvider.Context context) {
        super(context, new AdherentModel(context.bakeLayer(TFModelLayers.ADHERENT)), 0.9f);
    }

    @Override
    public HumanoidRenderState createRenderState() {
        return new HumanoidRenderState();
    }

    @Override
    protected void scale(HumanoidRenderState state, PoseStack stack) {
        stack.scale(SCALE, SCALE, SCALE);
    }

    @Override
    public Identifier getTextureLocation(HumanoidRenderState state) {
        return AdherentRenderer.TEXTURE;
    }
}
