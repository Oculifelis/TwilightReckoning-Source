package dev.twilightreckoning.boss.newboss.client;

import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.boss.newboss.TRNewBosses;
import dev.twilightreckoning.client.gen.KeeperLayer;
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

    private NewBossRenderers() {}

    private static ModelLayerLocation layer(String name) {
        return new ModelLayerLocation(Identifier.fromNamespaceAndPath(TwilightReckoning.MOD_ID, name), "main");
    }

    @SubscribeEvent
    public static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(KEEPER_LAYER, KeeperLayer::create);
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(TRNewBosses.KEEPER, KeeperRenderer::new);
        event.registerEntityRenderer(TRNewBosses.THORN, ThornRenderer::new);
        event.registerEntityRenderer(TRNewBosses.BOG_BRUTE, BogBruteRenderer::new);
    }
}
