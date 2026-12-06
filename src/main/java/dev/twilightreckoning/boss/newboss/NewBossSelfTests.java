package dev.twilightreckoning.boss.newboss;

import net.neoforged.neoforge.common.NeoForge;

/** Picks the headless check of a new boss from TR_SELFTEST. */
public final class NewBossSelfTests {
    private NewBossSelfTests() {}

    /** Registers the check named by the property; false when it names none of the new bosses. */
    public static boolean register(String name) {
        Class<?> test = switch (name) {
            case "keeper" -> dev.twilightreckoning.boss.keeper.KeeperSelfTest.class;
            case "thorn" -> dev.twilightreckoning.boss.thorn.ThornSelfTest.class;
            case "bog_brute" -> dev.twilightreckoning.boss.bogbrute.BogBruteSelfTest.class;
            case "dread_spawn" -> dev.twilightreckoning.boss.dread.DreadSpawnSelfTest.class;
            case "keeper_spawn" -> dev.twilightreckoning.boss.keeper.KeeperSpawnSelfTest.class;
            default -> null;
        };
        if (test == null) {
            return false;
        }
        NeoForge.EVENT_BUS.register(test);
        return true;
    }
}
