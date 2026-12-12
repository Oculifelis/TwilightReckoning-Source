package dev.twilightreckoning;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Client side of the group switches. The switches are read when each event fires, after the common side has loaded
 * the config, and a group's client classes are only touched while it is on.
 */
@Mod(value = TwilightReckoning.MOD_ID, dist = Dist.CLIENT)
public final class TwilightReckoningClient {
    private static boolean barsHooked;

    public TwilightReckoningClient(IEventBus modBus) {
        modBus.addListener(EntityRenderersEvent.RegisterLayerDefinitions.class, TwilightReckoningClient::layers);
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class, TwilightReckoningClient::renderers);
        modBus.addListener(AddClientReloadListenersEvent.class, TwilightReckoningClient::reloadListeners);
    }

    private static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        if (TRConfig.DREAD.getAsBoolean()) {
            dev.twilightreckoning.boss.dread.client.DreadClient.layers(event);
        }
        if (TRConfig.anyNewBoss()) {
            dev.twilightreckoning.boss.newboss.client.NewBossRenderers.layers(event);
        }
    }

    private static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        if (TRConfig.DREAD.getAsBoolean()) {
            dev.twilightreckoning.boss.dread.client.DreadClient.renderers(event);
        }
        if (TRConfig.anyNewBoss()) {
            dev.twilightreckoning.boss.newboss.client.NewBossRenderers.renderers(event);
        }
    }

    private static void reloadListeners(AddClientReloadListenersEvent event) {
        if (TRConfig.BOSS_BARS.getAsBoolean()) {
            dev.twilightreckoning.client.BossBars.reloadListeners(event);
            if (barsHooked) {
                return;
            }
            barsHooked = true;
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, CustomizeGuiOverlayEvent.BossEventProgress.class,
                    e -> dev.twilightreckoning.client.BossBars.draw(e));
        }
    }
}
