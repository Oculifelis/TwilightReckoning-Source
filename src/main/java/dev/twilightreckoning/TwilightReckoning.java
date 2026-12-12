package dev.twilightreckoning;

import com.mojang.logging.LogUtils;
import dev.twilightreckoning.boss.BossTuning;
import dev.twilightreckoning.registry.TRStructures;
import dev.twilightreckoning.world.PaletteManager;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

@Mod(TwilightReckoning.MOD_ID)
public final class TwilightReckoning {
    public static final String MOD_ID = "twilightreckoning";
    public static final Logger LOG = LogUtils.getLogger();

    public TwilightReckoning(IEventBus modBus, ModContainer container) {
        // A startup config is read the moment it is registered, so the switches below are already set.
        container.registerConfig(ModConfig.Type.STARTUP, TRConfig.SPEC, TRConfig.FILE);
        boolean reworks = TRConfig.BOSS_REWORKS.getAsBoolean();
        boolean dread = TRConfig.DREAD.getAsBoolean();
        boolean structures = TRConfig.anyStructure();

        // Same order as before the switches, so listeners of one event still run in the same order.
        if (structures) {
            TRStructures.register(modBus, TRConfig.THORN_ARENA.getAsBoolean());
        }
        // Boss tuning data is shared by every boss group; structure palettes by every structure group.
        NeoForge.EVENT_BUS.addListener(TwilightReckoning::onReload);
        if (reworks) {
            NeoForge.EVENT_BUS.register(dev.twilightreckoning.boss.BossReworks.class);
        }
        NeoForge.EVENT_BUS.register(dev.twilightreckoning.boss.Telegraph.class);
        dev.twilightreckoning.boss.WarnDust.register(modBus);
        if (reworks) {
            NeoForge.EVENT_BUS.register(dev.twilightreckoning.boss.hydra.HydraRework.class);
            NeoForge.EVENT_BUS.register(dev.twilightreckoning.boss.snowqueen.SnowQueenRework.class);
            NeoForge.EVENT_BUS.register(dev.twilightreckoning.boss.alphayeti.AlphaYetiRework.class);
        }
        if (dread) {
            dev.twilightreckoning.registry.TREntities.register(modBus);
            NeoForge.EVENT_BUS.register(dev.twilightreckoning.boss.dread.DreadRework.class);
        }
        if (TRConfig.anyNewBoss()) {
            dev.twilightreckoning.boss.newboss.TRNewBosses.register(modBus);
        }
        modBus.addListener(TwilightReckoning::addPacks);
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
                NeoForge.EVENT_BUS.register(dev.twilightreckoning.boss.RealFightSelfTest.of("real_fight:lich"));
            }
        }
        if (TRConfig.BOSS_BAGS.getAsBoolean()) {
            dev.twilightreckoning.compat.FundamentumBags.register();
        }
        if (dread) {
            NeoForge.EVENT_BUS.register(dev.twilightreckoning.boss.dread.DreadSpawner.class);
        }
        if (reworks) {
            NeoForge.EVENT_BUS.register(dev.twilightreckoning.boss.naga.NagaRework.class);
        }
        if (TRConfig.KEEPER.getAsBoolean()) {
            NeoForge.EVENT_BUS.register(dev.twilightreckoning.boss.newboss.NewBossEvents.class);
        }
        if (TRConfig.anyNewBoss()) {
            NeoForge.EVENT_BUS.register(dev.twilightreckoning.boss.newboss.StructureBossSpawns.class);
        }
        LOG.info("Twilight Reckoning loaded (boss reworks {}, dread {}, keeper {}, thorn {}, bog brute {}, boss bags {}, "
                + "rebuilt structures {}, thorn arena {}, sunken bog ruin {})", reworks, dread, TRConfig.KEEPER.getAsBoolean(),
                TRConfig.THORN.getAsBoolean(), TRConfig.BOG_BRUTE.getAsBoolean(), TRConfig.BOSS_BAGS.getAsBoolean(),
                TRConfig.REBUILT_STRUCTURES.getAsBoolean(), TRConfig.THORN_ARENA.getAsBoolean(), TRConfig.SUNKEN_BOG_RUIN.getAsBoolean());
    }

    private static void onReload(AddServerReloadListenersEvent event) {
        event.addListener(BossTuning.ID, new BossTuning());
        if (TRConfig.anyStructure()) {
            event.addListener(PaletteManager.ID, new PaletteManager());
        }
    }

    /**
     * Data that only belongs to one group sits in its own built-in pack under {@code packs/}, added only while that
     * group is on: structure overrides, worldgen entries, boss bag entries and the tag the Lich fight replaces.
     */
    private static void addPacks(AddPackFindersEvent event) {
        boolean rebuilt = TRConfig.REBUILT_STRUCTURES.getAsBoolean();
        boolean thornArena = TRConfig.THORN_ARENA.getAsBoolean();
        addPack(event, "boss_reworks", TRConfig.BOSS_REWORKS.getAsBoolean());
        addPack(event, "dread", TRConfig.DREAD.getAsBoolean());
        addPack(event, "boss_bags", TRConfig.BOSS_BAGS.getAsBoolean());
        addPack(event, "rebuilt_structures", rebuilt);
        addPack(event, "structure_paths", rebuilt || thornArena);
        addPack(event, "thorn_arena", thornArena);
        addPack(event, "sunken_bog_ruin", TRConfig.SUNKEN_BOG_RUIN.getAsBoolean());
    }

    private static void addPack(AddPackFindersEvent event, String name, boolean on) {
        if (on) {
            event.addPackFinders(Identifier.fromNamespaceAndPath(MOD_ID, "packs/" + name), PackType.SERVER_DATA,
                    Component.literal("Twilight Reckoning: " + name), PackSource.BUILT_IN, true, Pack.Position.TOP);
        }
    }
}
