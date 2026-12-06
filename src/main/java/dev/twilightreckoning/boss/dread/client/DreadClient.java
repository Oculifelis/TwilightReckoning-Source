package dev.twilightreckoning.boss.dread.client;

import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.registry.TREntities;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Client registration for the Dread's look. */
@EventBusSubscriber(modid = TwilightReckoning.MOD_ID, value = Dist.CLIENT)
public final class DreadClient {
    private DreadClient() {}

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(TREntities.DREAD.get(), DreadRenderer::new);
    }
}
