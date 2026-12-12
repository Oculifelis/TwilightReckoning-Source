package dev.twilightreckoning.boss.dread.client;

import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.client.gen.DreadLayer;
import dev.twilightreckoning.registry.TREntities;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Client registration for the Dread's look. */
public final class DreadClient {
    public static final ModelLayerLocation LAYER =
        new ModelLayerLocation(Identifier.fromNamespaceAndPath(TwilightReckoning.MOD_ID, "dread"), "main");

    private DreadClient() {}

    public static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(LAYER, DreadLayer::create);
    }

    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(TREntities.DREAD.get(), DreadRenderer::new);
    }
}
