package dev.twilightreckoning.boss.newboss.client;

import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.boss.newboss.TRNewBosses;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Client registration of the new bosses' stand-in renderers, one class per boss. */
@EventBusSubscriber(modid = TwilightReckoning.MOD_ID, value = Dist.CLIENT)
public final class NewBossRenderers {
    private NewBossRenderers() {}

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(TRNewBosses.KEEPER, KeeperRenderer::new);
        event.registerEntityRenderer(TRNewBosses.THORN, ThornRenderer::new);
        event.registerEntityRenderer(TRNewBosses.BOG_BRUTE, BogBruteRenderer::new);
    }
}
