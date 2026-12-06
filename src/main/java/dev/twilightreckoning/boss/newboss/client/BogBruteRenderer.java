package dev.twilightreckoning.boss.newboss.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.twilightreckoning.boss.bogbrute.BogBruteEntity;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.monster.zombie.DrownedModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;
import net.minecraft.resources.Identifier;

/**
 * Stand-in look for the bog brute until its own model is picked: a drowned grown to giant size. Swap this one class
 * for the real model.
 */
public class BogBruteRenderer extends MobRenderer<BogBruteEntity, ZombieRenderState, DrownedModel> {
    private static final Identifier TEXTURE = Identifier.withDefaultNamespace("textures/entity/zombie/drowned.png");
    private static final float SCALE = 1.8F;

    public BogBruteRenderer(EntityRendererProvider.Context context) {
        super(context, new DrownedModel(context.bakeLayer(ModelLayers.DROWNED)), 0.5F * SCALE);
    }

    @Override
    protected void scale(ZombieRenderState state, PoseStack poseStack) {
        poseStack.scale(SCALE, SCALE, SCALE);
    }

    @Override
    public Identifier getTextureLocation(ZombieRenderState state) {
        return TEXTURE;
    }

    @Override
    public ZombieRenderState createRenderState() {
        return new ZombieRenderState();
    }

    @Override
    public void extractRenderState(BogBruteEntity entity, ZombieRenderState state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        HumanoidMobRenderer.extractHumanoidRenderState(entity, state, partialTicks, this.itemModelResolver);
        state.isAggressive = entity.isAggressive();
    }
}
