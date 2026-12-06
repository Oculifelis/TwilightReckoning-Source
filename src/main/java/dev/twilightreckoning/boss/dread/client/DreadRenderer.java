package dev.twilightreckoning.boss.dread.client;

import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.boss.dread.DreadEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.LivingEntityEmissiveLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/** The castle colossus, with its runes, rune crown and eye drawn again unlit so they glow in the dark castle. */
public class DreadRenderer extends MobRenderer<DreadEntity, DreadRenderState, DreadModel> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(TwilightReckoning.MOD_ID, "textures/entity/dread.png");
    private static final Identifier GLOW = Identifier.fromNamespaceAndPath(TwilightReckoning.MOD_ID, "textures/entity/dread_glow.png");

    public DreadRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new DreadModel(ctx.bakeLayer(DreadClient.LAYER)), 1.8F);
        this.addLayer(new LivingEntityEmissiveLayer<>(this, s -> GLOW, (s, age) -> s.glow,
            new DreadModel(ctx.bakeLayer(DreadClient.LAYER)), RenderTypes::eyes, false));
    }

    @Override
    public Identifier getTextureLocation(DreadRenderState s) {
        return TEXTURE;
    }

    @Override
    public DreadRenderState createRenderState() {
        return new DreadRenderState();
    }

    @Override
    public void extractRenderState(DreadEntity e, DreadRenderState s, float pt) {
        super.extractRenderState(e, s, pt);
        s.anim = e.animClock.current();
        s.prevAnim = e.animClock.previous();
        s.animTime = e.animClock.time(e.tickCount, pt);
        float glow = 0.7F + 0.12F * Mth.sin(s.ageInTicks * 0.1F);
        switch (s.anim) {
            // the runes brighten as each marked attack comes due
            case DreadModel.SLAM -> glow += 0.3F * Mth.clamp(s.animTime / 26.0F, 0.0F, 1.0F);
            case DreadModel.SWEEP_WARN, DreadModel.SWEEP, DreadModel.ROAR -> glow = 1.0F;
            case DreadModel.DROP -> glow += 0.3F * Mth.clamp(s.animTime / 40.0F, 0.0F, 1.0F);
            case DreadModel.PULSE -> glow = 0.6F + 0.4F * Mth.abs(Mth.sin(s.animTime * 0.25F));
            default -> {
            }
        }
        if (s.deathTime > 0.0F) {
            glow *= Mth.clamp(1.0F - s.deathTime / 20.0F, 0.0F, 1.0F);
        }
        s.glow = Mth.clamp(glow, 0.0F, 1.0F);
    }
}
