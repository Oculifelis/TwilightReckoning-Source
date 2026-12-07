package dev.twilightreckoning.world;

import dev.twilightreckoning.registry.TRStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CarvedPumpkinBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import twilightforest.init.TFBlocks;

/**
 * The ring of the Labyrinth boss hall around Twilight Forest's Minoshroom room. Covers the cells that
 * {@link LabyrinthMaze} opened up: a mosaic floor with a border, worn tiles, and lit pillars. The Minoshroom room
 * itself (spawner and treasure) stays Twilight Forest's own piece in the middle.
 */
public final class LabyrinthHallPiece extends StructurePiece {
    public static final String PALETTE = "labyrinth";
    /** Side length including the outer wall lines. */
    public static final int SPAN = 16 + 10 * (LabyrinthMaze.HALL_REACH - 1);
    /** Start and end of the inner Minoshroom room, in hall coordinates. */
    public static final int INNER_MIN = 5 * (LabyrinthMaze.HALL_REACH - 1);
    public static final int INNER_MAX = INNER_MIN + 15;
    private static final int[] PILLARS = {2, 8, SPAN - 9, SPAN - 3};

    public LabyrinthHallPiece(int x, int y, int z) {
        super(TRStructures.LABYRINTH_HALL.get(), 3, new BoundingBox(x, y, z, x + SPAN - 1, y + 5, z + SPAN - 1));
        setOrientation(null);
    }

    public LabyrinthHallPiece(CompoundTag tag) {
        super(TRStructures.LABYRINTH_HALL.get(), tag);
        setOrientation(null);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
    }

    public static boolean inRing(int i, int k) {
        boolean inner = i >= INNER_MIN && i <= INNER_MAX && k >= INNER_MIN && k <= INNER_MAX;
        return !inner && i > 0 && i < SPAN - 1 && k > 0 && k < SPAN - 1;
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
                            BoundingBox chunkBox, ChunkPos chunk, BlockPos pivot) {
        int ox = boundingBox.minX();
        int oy = boundingBox.minY();
        int oz = boundingBox.minZ();
        BlockState air = Blocks.AIR.defaultBlockState();
        for (int i = 0; i < SPAN; i++) {
            for (int k = 0; k < SPAN; k++) {
                if (!inRing(i, k)) {
                    continue;
                }
                int h = Math.floorMod((ox + i) * 73428767 ^ (oz + k) * 912931, 97);
                BlockState floor;
                if (i == 1 || k == 1 || i == SPAN - 2 || k == SPAN - 2) {
                    floor = TFBlocks.MAZESTONE_BORDER.get().defaultBlockState();
                } else if (h < 9) {
                    floor = TFBlocks.CRACKED_MAZESTONE.get().defaultBlockState();
                } else if (h < 19) {
                    floor = TFBlocks.MOSSY_MAZESTONE.get().defaultBlockState();
                } else {
                    floor = TFBlocks.MAZESTONE_MOSAIC.get().defaultBlockState();
                }
                put(level, chunkBox, ox + i, oy, oz + k, floor);
                for (int y = 1; y <= 4; y++) {
                    put(level, chunkBox, ox + i, oy + y, oz + k, air);
                }
            }
        }
        for (int a : PILLARS) {
            for (int b : PILLARS) {
                if (inRing(a, b) && (a == PILLARS[0] || a == PILLARS[3] || b == PILLARS[0] || b == PILLARS[3])) {
                    pillar(level, chunkBox, ox + a, oy, oz + b, facing(a, b));
                }
            }
        }
        for (int[] c : new int[][] {{1, 1}, {1, SPAN - 2}, {SPAN - 2, 1}, {SPAN - 2, SPAN - 2}}) {
            put(level, chunkBox, ox + c[0], oy + 4, oz + c[1], Blocks.COBWEB.defaultBlockState());
        }
    }

    private static Direction facing(int a, int b) {
        int mid = SPAN / 2;
        int dx = mid - a;
        int dz = mid - b;
        if (Math.abs(dx) >= Math.abs(dz)) {
            return dx > 0 ? Direction.EAST : Direction.WEST;
        }
        return dz > 0 ? Direction.SOUTH : Direction.NORTH;
    }

    private void pillar(WorldGenLevel level, BoundingBox cb, int x, int y, int z, Direction face) {
        put(level, cb, x, y + 1, z, TFBlocks.CUT_MAZESTONE.get().defaultBlockState());
        put(level, cb, x, y + 2, z, TFBlocks.DECORATIVE_MAZESTONE.get().defaultBlockState());
        put(level, cb, x, y + 3, z, Blocks.JACK_O_LANTERN.defaultBlockState().setValue(CarvedPumpkinBlock.FACING, face));
        put(level, cb, x, y + 4, z, TFBlocks.MAZESTONE_BRICK.get().defaultBlockState());
    }

    private void put(WorldGenLevel level, BoundingBox cb, int x, int y, int z, BlockState state) {
        BlockPos pos = new BlockPos(x, y, z);
        if (cb.isInside(pos)) {
            level.setBlock(pos, PaletteManager.swap(PALETTE, state, pos), 2);
        }
    }
}
