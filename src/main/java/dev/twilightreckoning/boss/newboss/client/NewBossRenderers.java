package dev.twilightreckoning.boss.newboss.client;

import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.boss.newboss.TRNewBosses;
import dev.twilightreckoning.client.gen.BogBruteLayer;
import dev.twilightreckoning.client.gen.KeeperLayer;
import dev.twilightreckoning.client.gen.ThornLayer;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Client registration of the new bosses' models and renderers, one renderer class per boss. */
@EventBusSubscriber(modid = TwilightReckoning.MOD_ID, value = Dist.CLIENT)
public final class NewBossRenderers {
    public static final ModelLayerLocation KEEPER_LAYER = layer("keeper");
    public static final ModelLayerLocation THORN_LAYER = layer("thorn");
    public static final ModelLayerLocation BOG_BRUTE_LAYER = layer("bog_brute");

    private NewBossRenderers() {}

    private static ModelLayerLocation layer(String name) {
        return new ModelLayerLocation(Identifier.fromNamespaceAndPath(TwilightReckoning.MOD_ID, name), "main");
    }

    @SubscribeEvent
    public static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(KEEPER_LAYER, KeeperLayer::create);
        event.registerLayerDefinition(THORN_LAYER, ThornLayer::create);
        event.registerLayerDefinition(BOG_BRUTE_LAYER, BogBruteLayer::create);
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(TRNewBosses.KEEPER, KeeperRenderer::new);
        event.registerEntityRenderer(TRNewBosses.THORN, ThornRenderer::new);
        event.registerEntityRenderer(TRNewBosses.BOG_BRUTE, BogBruteRenderer::new);
    }
}
