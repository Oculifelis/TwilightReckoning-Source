package dev.twilightreckoning.boss.newboss.client;

import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.boss.thorn.ThornEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.LivingEntityEmissiveLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * The heart-bound wraith, always lit. The heart, the mask's eye slits and the spirit flame cores are drawn again unlit
 * from the glow sheet, beating with the heart and flaring as each marked attack comes due.
 */
public class ThornRenderer extends MobRenderer<ThornEntity, ThornRenderState, ThornModel> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(TwilightReckoning.MOD_ID, "textures/entity/thorn.png");
    private static final Identifier GLOW = Identifier.fromNamespaceAndPath(TwilightReckoning.MOD_ID, "textures/entity/thorn_glow.png");

    public ThornRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new ThornModel(ctx.bakeLayer(NewBossRenderers.THORN_LAYER)), 0.7F);
        this.addLayer(new LivingEntityEmissiveLayer<>(this, s -> GLOW, (s, age) -> s.glow,
            new ThornModel(ctx.bakeLayer(NewBossRenderers.THORN_LAYER)), RenderTypes::eyes, false));
    }

    @Override
    protected int getBlockLightLevel(ThornEntity entity, BlockPos pos) {
        return 15;
    }

    @Override
    public Identifier getTextureLocation(ThornRenderState s) {
        return TEXTURE;
    }

    @Override
    public ThornRenderState createRenderState() {
        return new ThornRenderState();
    }

    @Override
    public void extractRenderState(ThornEntity e, ThornRenderState s, float pt) {
        super.extractRenderState(e, s, pt);
        s.anim = e.animClock.current();
        s.prevAnim = e.animClock.previous();
        s.animTime = e.animClock.time(e.tickCount, pt);
        float beat = Math.max(0.0F, Mth.sin(s.ageInTicks * 0.35F));
        float glow = 0.65F + 0.25F * beat * beat;
        switch (s.anim) {
            case ThornModel.BRAMBLE -> glow += 0.3F * Mth.clamp(s.animTime / 30.0F, 0.0F, 1.0F);
            case ThornModel.SLASH_MARK -> glow += 0.3F * Mth.clamp(s.animTime / 20.0F, 0.0F, 1.0F);
            case ThornModel.SLASH, ThornModel.DANCE -> glow = 1.0F;
            case ThornModel.WALL_MARK -> glow += 0.3F * Mth.clamp(s.animTime / 50.0F, 0.0F, 1.0F);
            default -> {
            }
        }
        if (s.deathTime > 0.0F) {
            glow *= Mth.clamp(1.0F - s.deathTime / 20.0F, 0.0F, 1.0F);
        }
        s.glow = Mth.clamp(glow, 0.0F, 1.0F);
    }
}
