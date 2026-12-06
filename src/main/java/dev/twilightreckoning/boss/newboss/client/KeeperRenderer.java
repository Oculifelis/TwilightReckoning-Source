package dev.twilightreckoning.boss.newboss.client;

import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.boss.keeper.KeeperEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.LivingEntityEmissiveLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

/**
 * The hedge-grown Creaking. Only the amber eyes are on the glow sheet, drawn on a layer that shows even when the body
 * is hidden, so in the Expert dark phase the eyes are all a player sees. The eyes glow while it moves and go dark
 * while it is watched.
 */
public class KeeperRenderer extends MobRenderer<KeeperEntity, KeeperRenderState, KeeperModel> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(TwilightReckoning.MOD_ID, "textures/entity/keeper.png");
    private static final Identifier GLOW = Identifier.fromNamespaceAndPath(TwilightReckoning.MOD_ID, "textures/entity/keeper_glow.png");

    public KeeperRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new KeeperModel(ctx.bakeLayer(NewBossRenderers.KEEPER_LAYER)), 0.7F);
        this.addLayer(new LivingEntityEmissiveLayer<>(this, s -> GLOW, (s, age) -> s.still ? 0.0F : 1.0F,
            new KeeperModel(ctx.bakeLayer(NewBossRenderers.KEEPER_LAYER)), RenderTypes::eyes, true));
    }

    @Override
    public Identifier getTextureLocation(KeeperRenderState s) {
        return TEXTURE;
    }

    @Override
    public KeeperRenderState createRenderState() {
        return new KeeperRenderState();
    }

    @Override
    public void extractRenderState(KeeperEntity e, KeeperRenderState s, float pt) {
        super.extractRenderState(e, s, pt);
        s.anim = e.animClock.current();
        s.prevAnim = e.animClock.previous();
        s.animTime = e.animClock.time(e.tickCount, pt);
        s.still = e.isStill();
    }
}
