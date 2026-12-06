package dev.twilightreckoning.boss.newboss.client;

import dev.twilightreckoning.boss.keeper.KeeperEntity;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.monster.creaking.CreakingModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.LivingEntityEmissiveLayer;
import net.minecraft.client.renderer.entity.state.CreakingRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

/**
 * Stand-in look for the Keeper until its own model is picked: the creaking body and glowing eyes. The eyes glow while
 * it moves and go dark while it is watched. Swap this one class for the real model.
 */
public class KeeperRenderer extends MobRenderer<KeeperEntity, CreakingRenderState, CreakingModel> {
    private static final Identifier TEXTURE = Identifier.withDefaultNamespace("textures/entity/creaking/creaking.png");
    private static final Identifier EYES = Identifier.withDefaultNamespace("textures/entity/creaking/creaking_eyes.png");

    public KeeperRenderer(EntityRendererProvider.Context context) {
        super(context, new CreakingModel(context.bakeLayer(ModelLayers.CREAKING)), 0.6F);
        this.addLayer(new LivingEntityEmissiveLayer<>(this, state -> EYES, (state, age) -> state.eyesGlowing ? 1.0F : 0.0F,
                new CreakingModel(context.bakeLayer(ModelLayers.CREAKING_EYES)), RenderTypes::eyes, true));
    }

    @Override
    public Identifier getTextureLocation(CreakingRenderState state) {
        return TEXTURE;
    }

    @Override
    public CreakingRenderState createRenderState() {
        return new CreakingRenderState();
    }

    @Override
    public void extractRenderState(KeeperEntity entity, CreakingRenderState state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.eyesGlowing = !entity.isStill();
        state.canMove = !entity.isStill();
    }
}
