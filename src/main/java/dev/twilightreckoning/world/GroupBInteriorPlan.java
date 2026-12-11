package dev.twilightreckoning.world;

import java.util.List;
import java.util.Map;

/** Written by tools/struct_b_rooms.py. For the Dark Tower, Hydra Lair, Knight Stronghold and Thorn Arena: how many
 *  loot chests each variant holds, and the places a walk from the first point must reach, as offsets from the
 *  structure centre (BlueprintPiece.centre()). */
public final class GroupBInteriorPlan {
    private GroupBInteriorPlan() {}

    public record Point(String name, int dx, int dy, int dz) {}

    public record Plan(int minChests, int maxChests, List<Point> points) {}

    public static final Map<String, Plan> PLANS = Map.ofEntries(
        Map.entry("darktower/a", new Plan(10, 14, List.of(new Point("door", 0, 3, 23), new Point("boss room", -12, 84, 0), new Point("storey 0 guard hall", 0, 3, 0), new Point("storey 1 barracks", 0, 12, 0), new Point("storey 2 store", 0, 21, 0), new Point("storey 3 library", 0, 30, 0), new Point("storey 4 lamp workshop", 0, 39, 0), new Point("storey 5 drying room", 0, 48, 0), new Point("storey 6 quarters", 0, 57, 0), new Point("storey 7 study", 0, 66, 0), new Point("storey 8 antechamber", 0, 75, 0), new Point("wing 0", 38, 38, -4), new Point("wing 1", -12, 29, 37), new Point("wing 2", -6, 47, -39)))),
        Map.entry("hydra/b", new Plan(3, 6, List.of(new Point("mouth", 0, 1, 50), new Point("nook 1", -21, 0, -13), new Point("nook 2", 23, 0, -10), new Point("nook 3", 2, 0, -24), new Point("nook 4", -21, 0, 13)))),
        Map.entry("stronghold/a", new Plan(6, 9, List.of(new Point("past the shield plug", 37, -31, 0), new Point("training room", 26, -31, -14), new Point("atrium", 27, -31, 3), new Point("gallery", 31, -24, 0), new Point("library", 2, -31, -8), new Point("barracks", 2, -31, 8), new Point("nook 1", -41, -31, 10), new Point("nook 2", -41, -31, -10)))),
        Map.entry("stronghold/b", new Plan(6, 9, List.of(new Point("past the shield plug", 37, -32, 0), new Point("training room", 26, -32, -14), new Point("atrium", 27, -32, 3), new Point("gallery", 31, -25, 0), new Point("library", 2, -32, -8), new Point("barracks", 2, -32, 8), new Point("nook 1", -45, -37, 11), new Point("nook 2", -45, -37, -11)))),
        Map.entry("stronghold/c", new Plan(6, 9, List.of(new Point("past the shield plug", 37, -31, 0), new Point("training room", 26, -31, -14), new Point("atrium", 27, -31, 3), new Point("gallery", 31, -24, 0), new Point("library", 2, -31, -8), new Point("barracks", 2, -31, 8), new Point("nook 1", -36, -31, 4), new Point("nook 2", -31, -31, -9)))),
        Map.entry("thorn/a", new Plan(3, 4, List.of(new Point("arena floor", 4, 0, 4), new Point("grave", -1, 0, -18), new Point("camp", 10, 0, 8), new Point("fallen trunk", -13, 0, 1)))));
}
