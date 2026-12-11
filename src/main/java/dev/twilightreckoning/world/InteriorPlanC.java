package dev.twilightreckoning.world;

import java.util.List;
import java.util.Map;

/** Written by tools/struct_final.py from the Yeti Cave, Aurora Palace and Sunken Bog Ruin blockouts.
 *  Offsets from the piece centre; the first point is where the walk starts. */
public final class InteriorPlanC {
    private InteriorPlanC() {}

    public record Point(String name, int dx, int dy, int dz) {}

    public record Plan(int chests, List<Point> points) {}

    public static final Map<String, Plan> PLANS = Map.of(
        "aurora/a", new Plan(12, List.of(
                new Point("plinth_front", 0, 5, 16),
                new Point("guard_hall", 0, 5, 6),
                new Point("library", 4, 14, 4),
                new Point("queen_chamber", 4, 23, 4),
                new Point("vault", 0, 32, 4),
                new Point("east_wing", 27, 5, 1),
                new Point("west_wing", -25, 5, 3),
                new Point("gate_west", -9, 5, 24),
                new Point("gate_east", 9, 5, 24),
                new Point("north_tower_top", -4, 46, -29),
                new Point("throne_hall", 6, 46, 6))),
        "bog/a", new Plan(5, List.of(
                new Point("south_gate", 0, 4, 17),
                new Point("court", 5, 4, 5),
                new Point("well", -18, 4, 18),
                new Point("crypt", 18, 4, -18),
                new Point("hermit", 18, 4, 18),
                new Point("bone_heap", -18, 4, -18))),
        "yeti/c", new Plan(7, List.of(
                new Point("south_tunnel", 0, 2, 40),
                new Point("cave_floor", 5, 2, 0),
                new Point("camp", 26, 2, 15),
                new Point("larder", -26, 2, 15),
                new Point("hoard", 0, 2, -30))));
}
