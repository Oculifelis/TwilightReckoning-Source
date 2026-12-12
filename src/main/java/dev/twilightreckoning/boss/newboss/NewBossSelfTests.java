package dev.twilightreckoning.boss.newboss;

import net.neoforged.neoforge.common.NeoForge;

/** Picks the headless check of a new boss from TR_SELFTEST. */
public final class NewBossSelfTests {
    private NewBossSelfTests() {}

    /** Registers the check named by the property; false when it names none of the new bosses. */
    public static boolean register(String name) {
        Object test = name.startsWith("real_fight") ? dev.twilightreckoning.boss.RealFightSelfTest.of(name) : switch (name) {
            case "kill" -> KillSelfTest.class;
            case "keeper" -> dev.twilightreckoning.boss.keeper.KeeperSelfTest.class;
            case "thorn" -> dev.twilightreckoning.boss.thorn.ThornSelfTest.class;
            case "bog_brute" -> dev.twilightreckoning.boss.bogbrute.BogBruteSelfTest.class;
            case "dread_spawn" -> dev.twilightreckoning.boss.dread.DreadSpawnSelfTest.class;
            case "structgen" -> dev.twilightreckoning.world.StructGenSelfTest.class;
            case "config" -> dev.twilightreckoning.ConfigSelfTest.class;
            case "keeper_spawn" -> dev.twilightreckoning.boss.keeper.KeeperSpawnSelfTest.class;
            case "thorn_spawn" -> new ArenaSpawnSelfTest("THORNSPAWN", dev.twilightreckoning.boss.thorn.ThornEntity.NAME, "thorn_arena",
                    "twilightforest:thornlands", "twilightforest:brown_thorns", 3000, 12000, 0.95);
            case "bog_brute_spawn" -> new ArenaSpawnSelfTest("BOGBRUTESPAWN", dev.twilightreckoning.boss.bogbrute.BogBruteEntity.NAME,
                    "sunken_bog_ruin", "twilightforest:fire_swamp", "twilightforest:fire_jet", 4, 4, 0.9);
            default -> null;
        };
        if (test == null) {
            return false;
        }
        NeoForge.EVENT_BUS.register(test);
        return true;
    }
}
