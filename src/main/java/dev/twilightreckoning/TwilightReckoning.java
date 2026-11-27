package dev.twilightreckoning;

import com.mojang.logging.LogUtils;
import dev.twilightreckoning.registry.TRStructures;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

@Mod(TwilightReckoning.MOD_ID)
public final class TwilightReckoning {
    public static final String MOD_ID = "twilightreckoning";
    public static final Logger LOG = LogUtils.getLogger();

    public TwilightReckoning(IEventBus modBus) {
        TRStructures.register(modBus);
        boolean fundamentum = ModList.get().isLoaded("fundamentum");
        LOG.info("Twilight Reckoning loaded (Fundamentum extras {})", fundamentum ? "on" : "off");
    }
}
