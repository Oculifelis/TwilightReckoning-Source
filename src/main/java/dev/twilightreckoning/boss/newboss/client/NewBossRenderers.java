package dev.twilightreckoning.boss.newboss.client;

import dev.twilightreckoning.TRConfig;
import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.boss.newboss.TRNewBosses;
import dev.twilightreckoning.client.gen.BogBruteLayer;
import dev.twilightreckoning.client.gen.KeeperLayer;
import dev.twilightreckoning.client.gen.ThornLayer;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Client registration of the new bosses' models and renderers, one renderer class per boss, for each boss that is on. */
public final class NewBossRenderers {
    public static final ModelLayerLocation KEEPER_LAYER = layer("keeper");
    public static final ModelLayerLocation THORN_LAYER = layer("thorn");
    public static final ModelLayerLocation BOG_BRUTE_LAYER = layer("bog_brute");

    private NewBossRenderers() {}

    private static ModelLayerLocation layer(String name) {
        return new ModelLayerLocation(Identifier.fromNamespaceAndPath(TwilightReckoning.MOD_ID, name), "main");
    }

    public static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        if (TRConfig.KEEPER.getAsBoolean()) {
            event.registerLayerDefinition(KEEPER_LAYER, KeeperLayer::create);
        }
        if (TRConfig.THORN.getAsBoolean()) {
            event.registerLayerDefinition(THORN_LAYER, ThornLayer::create);
        }
        if (TRConfig.BOG_BRUTE.getAsBoolean()) {
            event.registerLayerDefinition(BOG_BRUTE_LAYER, BogBruteLayer::create);
        }
    }

    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        if (TRNewBosses.KEEPER != null) {
            event.registerEntityRenderer(TRNewBosses.KEEPER, KeeperRenderer::new);
        }
        if (TRNewBosses.THORN != null) {
            event.registerEntityRenderer(TRNewBosses.THORN, ThornRenderer::new);
        }
        if (TRNewBosses.BOG_BRUTE != null) {
            event.registerEntityRenderer(TRNewBosses.BOG_BRUTE, BogBruteRenderer::new);
        }
    }
}
