package dev.twilightreckoning.boss.newboss.client;

import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.boss.bogbrute.BogBruteEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.LivingEntityEmissiveLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

/** The patchwork glutton. Only its two small sickly eyes are on the glow sheet. */
public class BogBruteRenderer extends MobRenderer<BogBruteEntity, BogBruteRenderState, BogBruteModel> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(TwilightReckoning.MOD_ID, "textures/entity/bog_brute.png");
    private static final Identifier GLOW = Identifier.fromNamespaceAndPath(TwilightReckoning.MOD_ID, "textures/entity/bog_brute_glow.png");

    public BogBruteRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new BogBruteModel(ctx.bakeLayer(NewBossRenderers.BOG_BRUTE_LAYER)), 1.2F);
        this.addLayer(new LivingEntityEmissiveLayer<>(this, s -> GLOW, (s, age) -> 1.0F,
            new BogBruteModel(ctx.bakeLayer(NewBossRenderers.BOG_BRUTE_LAYER)), RenderTypes::eyes, false));
    }

    @Override
    public Identifier getTextureLocation(BogBruteRenderState s) {
        return TEXTURE;
    }

    @Override
    public BogBruteRenderState createRenderState() {
        return new BogBruteRenderState();
    }

    @Override
    public void extractRenderState(BogBruteEntity e, BogBruteRenderState s, float pt) {
        super.extractRenderState(e, s, pt);
        s.anim = e.animClock.current();
        s.prevAnim = e.animClock.previous();
        s.animTime = e.animClock.time(e.tickCount, pt);
    }
}
