package dev.twilightreckoning;

import java.util.Collection;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Headless check that each config group is registered exactly when its switch is on. Only registered with
 * TR_SELFTEST=config. Logs "CONFIGCHECK" lines, then stops the server.
 */
public final class ConfigSelfTest {
    private static int ticks;
    private static int passes;
    private static int fails;
    private static boolean done;

    private ConfigSelfTest() {}

    private static void check(String what, boolean expected, boolean actual) {
        boolean ok = expected == actual;
        if (ok) {
            passes++;
        } else {
            fails++;
        }
        TwilightReckoning.LOG.info("CONFIGCHECK {} {} expected={} actual={}", ok ? "PASS" : "FAIL", what, expected, actual);
    }

    private static Identifier tr(String path) {
        return Identifier.fromNamespaceAndPath(TwilightReckoning.MOD_ID, path);
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        if (done || ++ticks < 40) {
            return;
        }
        done = true;
        MinecraftServer server = event.getServer();
        try {
            run(server);
        } catch (RuntimeException e) {
            fails++;
            TwilightReckoning.LOG.error("CONFIGCHECK FAIL exception", e);
        }
        TwilightReckoning.LOG.info("CONFIGCHECK END passes={} fails={}", passes, fails);
        server.halt(false);
    }

    private static void run(MinecraftServer server) {
        boolean reworks = TRConfig.BOSS_REWORKS.getAsBoolean();
        boolean rebuilt = TRConfig.REBUILT_STRUCTURES.getAsBoolean();
        boolean thornArena = TRConfig.THORN_ARENA.getAsBoolean();
        boolean bogRuin = TRConfig.SUNKEN_BOG_RUIN.getAsBoolean();
        boolean bags = TRConfig.BOSS_BAGS.getAsBoolean();

        check("entity dread", TRConfig.DREAD.getAsBoolean(), BuiltInRegistries.ENTITY_TYPE.containsKey(tr("dread")));
        check("entity keeper", TRConfig.KEEPER.getAsBoolean(), BuiltInRegistries.ENTITY_TYPE.containsKey(tr("keeper")));
        check("entity thorn", TRConfig.THORN.getAsBoolean(), BuiltInRegistries.ENTITY_TYPE.containsKey(tr("thorn")));
        check("entity bog_brute", TRConfig.BOG_BRUTE.getAsBoolean(), BuiltInRegistries.ENTITY_TYPE.containsKey(tr("bog_brute")));
        check("particle warn_dust (shared)", true, BuiltInRegistries.PARTICLE_TYPE.containsKey(tr("warn_dust")));

        boolean anyStructure = TRConfig.anyStructure();
        for (String type : new String[] {"blueprint", "lich_tower", "hedge_maze", "labyrinth"}) {
            check("structure_type " + type, anyStructure, BuiltInRegistries.STRUCTURE_TYPE.containsKey(tr(type)));
        }
        check("structure_processor palette", anyStructure, BuiltInRegistries.STRUCTURE_PROCESSOR.containsKey(tr("palette")));
        check("feature thorns", thornArena, BuiltInRegistries.FEATURE.containsKey(tr("thorns")));

        Collection<String> packs = server.getPackRepository().getSelectedIds();
        TwilightReckoning.LOG.info("CONFIGCHECK packs {}", packs);
        check("pack boss_reworks", reworks, hasPack(packs, "boss_reworks"));
        check("pack dread", TRConfig.DREAD.getAsBoolean(), hasPack(packs, "dread"));
        check("pack boss_bags", bags, hasPack(packs, "boss_bags"));
        check("pack rebuilt_structures", rebuilt, hasPack(packs, "rebuilt_structures"));
        check("pack structure_paths", rebuilt || thornArena, hasPack(packs, "structure_paths"));
        check("pack thorn_arena", thornArena, hasPack(packs, "thorn_arena"));
        check("pack sunken_bog_ruin", bogRuin, hasPack(packs, "sunken_bog_ruin"));

        Registry<Structure> structures = server.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        Structure lichTower = structures.getValue(Identifier.fromNamespaceAndPath("twilightforest", "lich_tower"));
        Identifier lichType = lichTower == null ? null : BuiltInRegistries.STRUCTURE_TYPE.getKey(lichTower.type());
        TwilightReckoning.LOG.info("CONFIGCHECK twilightforest:lich_tower type {}", lichType);
        check("lich_tower is rebuilt", rebuilt, lichType != null && TwilightReckoning.MOD_ID.equals(lichType.getNamespace()));
        check("structure thorn_arena", thornArena, structures.containsKey(tr("thorn_arena")));
        check("structure sunken_bog_ruin", bogRuin, structures.containsKey(tr("sunken_bog_ruin")));

        EntityType<?> naga = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.fromNamespaceAndPath("twilightforest", "naga"));
        check("boss bag for naga", bags, com.fundamentum.bossbag.BossBags.def(naga) != null);

        TagKey<EntityType<?>> deflects = TagKey.create(Registries.ENTITY_TYPE,
                Identifier.fromNamespaceAndPath("twilightforest", "lich_deflects_phase_2"));
        int size = BuiltInRegistries.ENTITY_TYPE.get(deflects).map(HolderSet::size).orElse(0);
        TwilightReckoning.LOG.info("CONFIGCHECK lich_deflects_phase_2 size {}", size);
        check("lich_deflects_phase_2 emptied", reworks, size == 0);
    }

    private static boolean hasPack(Collection<String> packs, String name) {
        return packs.stream().anyMatch(id -> id.contains(TwilightReckoning.MOD_ID) && id.endsWith("packs/" + name));
    }
}
