package dev.twilightreckoning.world;

import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.registry.TRStructures;
import java.lang.reflect.Field;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePieceAccessor;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import twilightforest.world.components.structures.TFMaze;
import twilightforest.world.components.structures.minotaurmaze.MazeRoomComponent;
import twilightforest.world.components.structures.minotaurmaze.MinotaurMazeComponent;

/**
 * One floor of the larger Labyrinth. Twilight Forest's maze floor with more cells, and on the lower floor the boss
 * room is opened out into a hall two cells wider on every side, dressed by {@link LabyrinthHallPiece}.
 */
public class LabyrinthMaze extends MinotaurMazeComponent {
    /** Cells per side. Twilight Forest uses 22. */
    public static final int SIZE = 32;
    /** Cells the boss hall reaches out from the boss room centre (Twilight Forest's rooms reach 1). */
    public static final int HALL_REACH = 2;

    private static final Field MAZE = field("maze");
    private static final Field ROOMS = field("rcoords");

    private final int floor;

    public LabyrinthMaze(int index, int x, int y, int z, int entranceX, int entranceZ, int floor, RandomSource random) {
        super(index, x, y, z, entranceX, entranceZ, floor, random);
        this.floor = floor;
        openHall();
    }

    public LabyrinthMaze(StructurePieceSerializationContext context, CompoundTag tag) {
        super(context, tag);
        this.floor = tag.getIntOr("mazeLevel", 0);
        openHall();
    }

    private static Field field(String name) {
        try {
            Field f = MinotaurMazeComponent.class.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException | RuntimeException e) {
            TwilightReckoning.LOG.error("Labyrinth: cannot reach maze field {}", name, e);
            return null;
        }
    }

    @Override
    public int getMazeSize() {
        return SIZE;
    }

    @Override
    public StructurePieceType getType() {
        return TRStructures.LABYRINTH_MAZE.get();
    }

    public int floor() {
        return floor;
    }

    public int[] rooms() {
        try {
            return ROOMS == null ? new int[0] : (int[]) ROOMS.get(this);
        } catch (ReflectiveOperationException e) {
            return new int[0];
        }
    }

    private TFMaze maze() {
        try {
            return MAZE == null ? null : (TFMaze) MAZE.get(this);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    /** Boss room cell, or null on the upper floor. */
    public int[] bossCell() {
        int[] r = rooms();
        return floor == 2 && r.length >= 4 ? new int[] {r[2], r[3]} : null;
    }

    /** Clears the walls of every cell within {@link #HALL_REACH} of the boss room, and opens a door on each side. */
    private void openHall() {
        int[] cell = bossCell();
        TFMaze maze = maze();
        if (cell == null || maze == null) {
            return;
        }
        int raw = maze.width * 2 + 1;
        int cx = cell[0] * 2 + 1;
        int cz = cell[1] * 2 + 1;
        int reach = HALL_REACH * 2;
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                int x = cx + dx;
                int z = cz + dz;
                if (x >= 1 && x <= raw - 2 && z >= 1 && z <= raw - 2) {
                    maze.putRaw(x, z, TFMaze.ROOM);
                }
            }
        }
        int door = reach + 1;
        for (int[] d : new int[][] {{door, 0}, {-door, 0}, {0, door}, {0, -door}}) {
            int x = cx + d[0];
            int z = cz + d[1];
            if (x >= 1 && x <= raw - 2 && z >= 1 && z <= raw - 2) {
                maze.putRaw(x, z, TFMaze.ROOM);
            }
        }
    }

    @Override
    public void addChildren(StructurePiece parent, StructurePieceAccessor list, RandomSource random) {
        int[] r = rooms();
        if (floor == 1 && r.length >= 4) {
            int x = boundingBox.minX() + (boundingBox.maxX() - boundingBox.minX()) / 2;
            int z = boundingBox.minZ() + (boundingBox.maxZ() - boundingBox.minZ()) / 2;
            LabyrinthMaze lower = new LabyrinthMaze(1, x, boundingBox.minY() - 10, z, r[2], r[3], 2, random);
            list.addPiece(lower);
            lower.addChildren(this, list, random);
        }
        int[] boss = bossCell();
        if (boss != null) {
            list.addPiece(new LabyrinthHallPiece(boundingBox.minX() + boss[0] * 5 - 4 - HALL_REACH * 5 + 5,
                boundingBox.minY(), boundingBox.minZ() + boss[1] * 5 - 4 - HALL_REACH * 5 + 5));
        }
        for (int i = 0; i < r.length / 2; i++) {
            MazeRoomComponent room = makeRoom(random, i, r[i * 2], r[i * 2 + 1]);
            list.addPiece(room);
            room.addChildren(this, list, random);
        }
        decorateDeadEndsCorridors(random, list);
    }
}
