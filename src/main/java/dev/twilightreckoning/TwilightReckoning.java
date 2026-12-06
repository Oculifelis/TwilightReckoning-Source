package dev.twilightreckoning;

import com.mojang.logging.LogUtils;
import dev.twilightreckoning.boss.BossReworks;
import dev.twilightreckoning.boss.lich.LichSelfTest;
import dev.twilightreckoning.registry.TRStructures;
import net.neoforged.neoforge.common.NeoForge;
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
        NeoForge.EVENT_BUS.register(BossReworks.class);
        NeoForge.EVENT_BUS.register(dev.twilightreckoning.boss.hydra.HydraRework.class);
        NeoForge.EVENT_BUS.register(dev.twilightreckoning.boss.snowqueen.SnowQueenRework.class);
        dev.twilightreckoning.registry.TREntities.register(modBus);
        NeoForge.EVENT_BUS.register(dev.twilightreckoning.boss.dread.DreadRework.class);
        if (System.getProperty("twilightreckoning.selftest") != null) {
            if ("naga".equals(System.getProperty("twilightreckoning.selftest"))) {
                NeoForge.EVENT_BUS.register(dev.twilightreckoning.boss.naga.NagaSelfTest.class);
            } else if ("minoshroom".equals(System.getProperty("twilightreckoning.selftest"))) {
                NeoForge.EVENT_BUS.register(dev.twilightreckoning.boss.minoshroom.MinoshroomSelfTest.class);
            } else if ("hydra".equals(System.getProperty("twilightreckoning.selftest"))) {
                NeoForge.EVENT_BUS.register(dev.twilightreckoning.boss.hydra.HydraSelfTest.class);
            } else if ("knight_phantom".equals(System.getProperty("twilightreckoning.selftest"))) {
                NeoForge.EVENT_BUS.register(dev.twilightreckoning.boss.knightphantom.KnightPhantomSelfTest.class);
            } else if ("ur_ghast".equals(System.getProperty("twilightreckoning.selftest"))) {
                NeoForge.EVENT_BUS.register(dev.twilightreckoning.boss.urghast.UrGhastSelfTest.class);
            } else if ("alpha_yeti".equals(System.getProperty("twilightreckoning.selftest"))) {
                NeoForge.EVENT_BUS.register(dev.twilightreckoning.boss.alphayeti.AlphaYetiSelfTest.class);
            } else if ("lootbag".equals(System.getProperty("twilightreckoning.selftest"))) {
                NeoForge.EVENT_BUS.register(dev.twilightreckoning.compat.LootBagSelfTest.class);
            } else if ("snow_queen".equals(System.getProperty("twilightreckoning.selftest"))) {
                NeoForge.EVENT_BUS.register(dev.twilightreckoning.boss.snowqueen.SnowQueenSelfTest.class);
            } else if ("dread".equals(System.getProperty("twilightreckoning.selftest"))) {
                NeoForge.EVENT_BUS.register(dev.twilightreckoning.boss.dread.DreadSelfTest.class);
            } else if (dev.twilightreckoning.boss.newboss.NewBossSelfTests.register(System.getProperty("twilightreckoning.selftest"))) {
                LOG.info("New boss self-test registered");
            } else {
                NeoForge.EVENT_BUS.register(LichSelfTest.class);
            }
        }
        boolean fundamentum = ModList.get().isLoaded("fundamentum");
        if (fundamentum) {
            // Kept behind the check: the class names Fundamentum types, which are missing without it.
            dev.twilightreckoning.compat.FundamentumBags.register();
        }
        LOG.info("Twilight Reckoning loaded (Fundamentum extras {})", fundamentum ? "on" : "off");
    }
}
