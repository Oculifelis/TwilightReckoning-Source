package dev.twilightreckoning.world;

import java.util.List;

/** Piece offsets of the Lich Tower templates from the structure centre and ground. Written by tools/export_nbt.py. */
public final class LichTowerLayout {
    public enum Kind { BODY, YARD, GATE, CROWN }

    public record Tile(String name, int dx, int dy, int dz, Kind kind) {
        public int spawnIndex() {
            return kind == Kind.YARD || kind == Kind.GATE ? 0 : 1;
        }
    }

    public static final List<Tile> SHARED = List.of(
        new Tile("body/t_0_0_0", -17, -8, -20, Kind.BODY),
        new Tile("body/t_0_0_1", -13, -8, 11, Kind.BODY),
        new Tile("body/t_0_1_0", -17, 40, -20, Kind.BODY),
        new Tile("body/t_0_1_1", -13, 40, 11, Kind.BODY),
        new Tile("body/t_0_2_0", -21, 88, -21, Kind.BODY),
        new Tile("body/t_0_2_1", -14, 88, 11, Kind.BODY),
        new Tile("body/t_1_0_0", 11, -8, -13, Kind.BODY),
        new Tile("body/t_1_0_1", 11, -8, 11, Kind.BODY),
        new Tile("body/t_1_1_0", 11, 40, -13, Kind.BODY),
        new Tile("body/t_1_1_1", 11, 40, 11, Kind.BODY),
        new Tile("body/t_1_2_0", 11, 88, -14, Kind.BODY),
        new Tile("body/t_1_2_1", 11, 88, 11, Kind.BODY),
        new Tile("yard/t_0_0_0", -33, -6, -33, Kind.YARD),
        new Tile("yard/t_0_0_1", -33, -6, -1, Kind.YARD),
        new Tile("yard/t_0_0_2", -13, -6, 31, Kind.YARD),
        new Tile("yard/t_1_0_0", -1, -6, -33, Kind.YARD),
        new Tile("yard/t_1_0_1", -1, -6, -1, Kind.YARD),
        new Tile("yard/t_1_0_2", -1, -6, 31, Kind.YARD),
        new Tile("yard/t_2_0_0", 31, -6, -13, Kind.YARD),
        new Tile("yard/t_2_0_1", 31, -6, -1, Kind.YARD),
        new Tile("crown", -21, 107, -21, Kind.CROWN)
    );

    public static Tile gate(String id) {
        return switch (id) {
        case "g1" -> new Tile("gate/g1", -12, -4, 16, Kind.GATE);
        case "g2" -> new Tile("gate/g2", -12, -4, 16, Kind.GATE);
        case "g3" -> new Tile("gate/g3", -13, -4, 16, Kind.GATE);
            default -> throw new IllegalArgumentException("unknown gate " + id);
        };
    }

    private LichTowerLayout() {
    }
}
