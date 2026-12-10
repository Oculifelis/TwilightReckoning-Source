package dev.twilightreckoning.world;

import java.util.List;
import java.util.Map;

/** Written by tools/struct_final.py from the Lich Tower blockout. Offsets from the boss spawner;
 *  the first point is where the walk starts, just outside the front door. */
public final class LichWalkPlan {
    private LichWalkPlan() {}

    public record Point(String name, int dx, int dy, int dz) {}

    public static final Map<String, List<Point>> POINTS = Map.of(
        "lich/a", List.of(
            new Point("door", 0, -72, 13),
            new Point("entrance", 0, -72, 11),
            new Point("storey_1", 0, -66, -6),
            new Point("storey_2", 0, -58, -6),
            new Point("storey_3", 0, -50, -6),
            new Point("storey_4", 0, -42, -6),
            new Point("storey_5", 0, -34, -6),
            new Point("storey_6", 0, -26, -6),
            new Point("storey_7", 0, -18, -6),
            new Point("storey_8", 0, -10, -6),
            new Point("room_0", 18, -58, -5),
            new Point("room_1", -18, -50, 5),
            new Point("room_2", -5, -42, -17),
            new Point("room_3", 7, -50, 18),
            new Point("room_4", 19, -34, 6),
            new Point("room_5", -17, -26, -6),
            new Point("room_6", 6, -18, -18),
            new Point("room_7", -7, -26, 17),
            new Point("room_8", 17, -18, -6),
            new Point("room_9", 2, -10, 16),
            new Point("room_10", 33, -42, -12),
            new Point("boss_room", 6, -1, 0)),
        "lich/b", List.of(
            new Point("door", 0, -62, 12),
            new Point("entrance", 0, -62, 10),
            new Point("storey_1", 0, -56, -6),
            new Point("storey_2", 0, -48, -6),
            new Point("storey_3", 0, -40, -6),
            new Point("storey_4", 0, -32, -6),
            new Point("storey_5", 0, -24, -6),
            new Point("storey_6", 0, -16, -6),
            new Point("storey_7", 0, -8, -6),
            new Point("room_0", 17, -48, 0),
            new Point("room_1", -16, -40, 0),
            new Point("room_2", 0, -32, -17),
            new Point("room_3", 3, -32, 17),
            new Point("room_4", 16, -24, 2),
            new Point("boss_room", 6, -1, 0)),
        "lich/c", List.of(
            new Point("door", 0, -58, 12),
            new Point("entrance", 0, -58, 10),
            new Point("storey_1", 0, -52, -6),
            new Point("storey_2", 0, -44, -6),
            new Point("storey_3", 0, -36, -6),
            new Point("storey_4", 0, -28, -6),
            new Point("storey_5", 0, -20, -6),
            new Point("storey_6", 0, -12, -6),
            new Point("room_0", -7, -36, -19),
            new Point("room_1", 7, -36, -19),
            new Point("room_2", 19, -36, -7),
            new Point("room_3", 19, -36, 7),
            new Point("room_4", 7, -36, 19),
            new Point("room_5", -19, -36, -7),
            new Point("room_6", -19, -36, 7),
            new Point("room_7", -7, -20, -20),
            new Point("room_8", 7, -20, -20),
            new Point("room_9", 20, -20, -7),
            new Point("room_10", 20, -20, 7),
            new Point("room_11", -7, -20, 20),
            new Point("room_12", 7, -20, 20),
            new Point("room_13", -20, -20, -7),
            new Point("room_14", -20, -20, 7),
            new Point("boss_room", 6, -1, 0)));
}
