package dev.twilightreckoning;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Group switches, read once at startup from {@code config/twilightreckoning-common.toml}. A group that is off registers
 * nothing: its entities, events, renderers and built-in data pack are left out. Changes need a restart, and a server
 * and its players should use the same file.
 */
public final class TRConfig {
    public static final String FILE = "twilightreckoning-common.toml";

    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue BOSS_REWORKS;
    public static final ModConfigSpec.BooleanValue DREAD;
    public static final ModConfigSpec.BooleanValue KEEPER;
    public static final ModConfigSpec.BooleanValue THORN;
    public static final ModConfigSpec.BooleanValue BOG_BRUTE;
    public static final ModConfigSpec.BooleanValue BOSS_BAGS;
    public static final ModConfigSpec.BooleanValue BOSS_BARS;
    public static final ModConfigSpec.BooleanValue REBUILT_STRUCTURES;
    public static final ModConfigSpec.BooleanValue THORN_ARENA;
    public static final ModConfigSpec.BooleanValue SUNKEN_BOG_RUIN;

    static {
        B.comment("Twilight Reckoning content groups. Every group is on by default.",
                "A group that is off is not registered at all. Changes need a restart.",
                "Use the same settings on the server and on every player's game.").push("bosses");
        BOSS_REWORKS = B.comment("New fights for the eight Twilight Forest bosses: Naga, Lich, Minoshroom, Hydra,",
                "Knight Phantoms, Ur-Ghast, Alpha Yeti and Snow Queen. Off keeps Twilight Forest's own fights.")
                .define("bossReworks", true);
        DREAD = B.comment("The Dread, the new boss of the Final Castle.").define("dread", true);
        KEEPER = B.comment("The Keeper, the new boss of the Hedge Maze.").define("keeper", true);
        THORN = B.comment("Thorn, the new boss of the Thorn Arena.").define("thorn", true);
        BOG_BRUTE = B.comment("The Bog Brute, the new boss of the Sunken Bog Ruin.").define("bogBrute", true);
        B.pop();

        B.comment("Extras on top of the boss fights.").push("extras");
        BOSS_BAGS = B.comment("Boss bags (through Fundamentum) dropped by every boss above.",
                "Which bosses drop one and what a bag holds is set by data packs.").define("bossBags", true);
        BOSS_BARS = B.comment("Animated health bars for the bosses. Only read by the game client.",
                "Resource packs define the bars.").define("bossBars", true);
        B.pop();

        B.comment("World generation. Turning a structure group off affects only new chunks made after the change.").push("structures");
        REBUILT_STRUCTURES = B.comment("The rebuilt Twilight Forest boss structures: Naga Courtyard, Lich Tower (with its rooms),",
                "Labyrinth, Hydra Lair, Hedge Maze, Knight Stronghold, Dark Tower, Yeti Cave and Aurora Palace.",
                "Off keeps Twilight Forest's own structures.").define("rebuiltStructures", true);
        THORN_ARENA = B.comment("The Thorn Arena, home of Thorn.").define("thornArena", true);
        SUNKEN_BOG_RUIN = B.comment("The Sunken Bog Ruin, home of the Bog Brute.").define("sunkenBogRuin", true);
        B.pop();
    }

    public static final ModConfigSpec SPEC = B.build();

    private TRConfig() {}

    public static boolean anyNewBoss() {
        return KEEPER.getAsBoolean() || THORN.getAsBoolean() || BOG_BRUTE.getAsBoolean();
    }

    public static boolean anyStructure() {
        return REBUILT_STRUCTURES.getAsBoolean() || THORN_ARENA.getAsBoolean() || SUNKEN_BOG_RUIN.getAsBoolean();
    }
}
