package dev.twilightreckoning.world;

import dev.twilightreckoning.registry.TRStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import twilightforest.init.TFBlocks;
import twilightforest.init.TFEntities;
import twilightforest.loot.TFLootTables;

/**
 * The whole Hedge Maze as one piece. Each chunk builds its share from the same {@link HedgeMazeLayout}, worked out
 * from the world seed and the maze centre. Blocks go through the "hedge" structure palette.
 */
public final class HedgeMazePiece extends StructurePiece {
    public static final String PALETTE = "hedge";
    private static final int HEDGE_H = 5;

    private final int cx;
    private final int cy;
    private final int cz;
    private final int cells;
    private HedgeMazeLayout layout;
    private long layoutSeed;

    public HedgeMazePiece(int x, int y, int z, int cells) {
        super(TRStructures.HEDGE_MAZE_PIECE.get(), 0, box(x, y, z, cells));
        this.cx = x;
        this.cy = y;
        this.cz = z;
        this.cells = cells;
        setOrientation(null);
    }

    public HedgeMazePiece(CompoundTag tag) {
        super(TRStructures.HEDGE_MAZE_PIECE.get(), tag);
        this.cx = tag.getIntOr("cx", 0);
        this.cy = tag.getIntOr("cy", 0);
        this.cz = tag.getIntOr("cz", 0);
        this.cells = tag.getIntOr("cells", 19);
        setOrientation(null);
    }

    private static BoundingBox box(int x, int y, int z, int cells) {
        int wh = (cells * HedgeMazeLayout.PITCH + 1) / 2 + 4 + 1;
        return new BoundingBox(x - wh, y - 4, z - wh, x + wh, y + 10, z + wh);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putInt("cx", cx);
        tag.putInt("cy", cy);
        tag.putInt("cz", cz);
        tag.putInt("cells", cells);
    }

    public BlockPos centre() {
        return new BlockPos(cx, cy, cz);
    }

    /** The plan of this maze in a world with the given seed. */
    public HedgeMazeLayout layout(long worldSeed) {
        long seed = HedgeMazeLayout.seed(worldSeed, cx, cz);
        if (layout == null || layoutSeed != seed) {
            layout = HedgeMazeLayout.of(seed, cells);
            layoutSeed = seed;
        }
        return layout;
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
                            BoundingBox chunkBox, ChunkPos chunk, BlockPos pivot) {
        HedgeMazeLayout l = layout(level.getSeed());
        int g = cy;
        int ox = cx - l.wh;
        int oz = cz - l.wh;
        for (int i = 0; i < l.size; i++) {
            int x = ox + i;
            if (x < chunkBox.minX() || x > chunkBox.maxX()) {
                continue;
            }
            for (int k = 0; k < l.size; k++) {
                int z = oz + k;
                if (z < chunkBox.minZ() || z > chunkBox.maxZ()) {
                    continue;
                }
                column(level, chunkBox, random, l, i, k, x, g, z);
            }
        }
        for (int t = 0; t < l.gazebos.size(); t++) {
            int[] gz = l.gazebos.get(t);
            gazebo(level, chunkBox, ox + gz[0], g, oz + gz[1]);
            furnish(level, chunkBox, t, ox + gz[0], g, oz + gz[1], gz[2], gz[3]);
        }
        for (int[] d : new int[][] {{0, 1}, {0, -1}, {1, 0}, {-1, 0}}) {
            int gx = cx + d[0] * l.wh;
            int gzz = cz + d[1] * l.wh;
            for (int t = -3; t <= 3; t++) {
                put(level, chunkBox, gx + (d[1] != 0 ? t : 0), g + 6, gzz + (d[0] != 0 ? t : 0), Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
            }
            put(level, chunkBox, gx, g + 5, gzz, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        }
    }

    private void column(WorldGenLevel level, BoundingBox cb, RandomSource random, HedgeMazeLayout l, int i, int k, int x, int g, int z) {
        byte c = l.at(i, k);
        BlockState floor = Blocks.GRASS_BLOCK.defaultBlockState();
        BlockState path = Blocks.MOSSY_COBBLESTONE.defaultBlockState();
        BlockState wall = Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
        BlockState pillar = Blocks.STONE_BRICKS.defaultBlockState();
        BlockState hedge = TFBlocks.HEDGE.get().defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();
        boolean pit = c == HedgeMazeLayout.PIT || c == HedgeMazeLayout.PIT_PATH || c == HedgeMazeLayout.ALTAR || c == HedgeMazeLayout.POST
                || c == HedgeMazeLayout.STAIR_LOW;
        for (int y = g - 3; y < g; y++) {
            put(level, cb, x, y, z, Blocks.DIRT.defaultBlockState());
        }
        for (int y = g + 1; y <= g + 10; y++) {
            put(level, cb, x, y, z, air);
        }
        if (pit) {
            put(level, cb, x, g - 2, z, c == HedgeMazeLayout.PIT_PATH ? path : floor);
            put(level, cb, x, g - 1, z, air);
            put(level, cb, x, g, z, air);
        } else {
            put(level, cb, x, g, z, c == HedgeMazeLayout.PATH || c == HedgeMazeLayout.GATE ? path : floor);
        }
        int dx = i - l.wh;
        int dz = k - l.wh;
        Direction out = Math.abs(dx) >= Math.abs(dz) ? (dx >= 0 ? Direction.EAST : Direction.WEST) : (dz >= 0 ? Direction.SOUTH : Direction.NORTH);
        switch (c) {
            case HedgeMazeLayout.HEDGE, HedgeMazeLayout.LANTERN -> {
                for (int y = g + 1; y <= g + HEDGE_H; y++) {
                    put(level, cb, x, y, z, hedge);
                }
                if (c == HedgeMazeLayout.LANTERN) {
                    put(level, cb, x, g + 2, z, Blocks.JACK_O_LANTERN.defaultBlockState()
                            .setValue(BlockStateProperties.HORIZONTAL_FACING, openSide(l, i, k)));
                }
            }
            case HedgeMazeLayout.WALL -> {
                put(level, cb, x, g + 1, z, wall);
                put(level, cb, x, g + 2, z, wall);
                put(level, cb, x, g + 3, z, Blocks.MOSSY_STONE_BRICK_SLAB.defaultBlockState());
            }
            case HedgeMazeLayout.PILLAR -> {
                for (int y = g + 1; y <= g + 6; y++) {
                    put(level, cb, x, y, z, pillar);
                }
                put(level, cb, x, g + 7, z, Blocks.JACK_O_LANTERN.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, out));
            }
            case HedgeMazeLayout.LEDGE -> {
                put(level, cb, x, g - 1, z, wall);
                put(level, cb, x, g, z, wall);
            }
            case HedgeMazeLayout.STAIR_LOW -> put(level, cb, x, g - 1, z, Blocks.MOSSY_STONE_BRICK_STAIRS.defaultBlockState()
                    .setValue(StairBlock.FACING, out));
            case HedgeMazeLayout.STAIR_HIGH -> {
                put(level, cb, x, g - 1, z, wall);
                put(level, cb, x, g, z, Blocks.MOSSY_STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, out));
            }
            case HedgeMazeLayout.GAZEBO -> put(level, cb, x, g, z, Blocks.POLISHED_ANDESITE.defaultBlockState());
            case HedgeMazeLayout.GAZEBO_PILLAR -> {
                put(level, cb, x, g, z, Blocks.POLISHED_ANDESITE.defaultBlockState());
                for (int y = g + 1; y <= g + 4; y++) {
                    put(level, cb, x, y, z, pillar);
                }
            }
            case HedgeMazeLayout.CHEST -> {
                chest(level, cb, x, g + 1, z, openSide(l, i, k), TFLootTables.HEDGE_MAZE);
                nookFloor(level, cb, l, i, k, x, g, z, 0);
            }
            case HedgeMazeLayout.NOOK -> nook(level, cb, l, i, k, x, g, z);
            case HedgeMazeLayout.DECOR, HedgeMazeLayout.GAZEBO_CHEST -> put(level, cb, x, g, z, Blocks.POLISHED_ANDESITE.defaultBlockState());
            case HedgeMazeLayout.SPAWNER -> {
                BlockPos at = new BlockPos(x, g + 1, z);
                if (cb.isInside(at)) {
                    level.setBlock(at, Blocks.SPAWNER.defaultBlockState(), 2);
                    if (level.getBlockEntity(at) instanceof SpawnerBlockEntity spawner) {
                        EntityType<?> type = switch (Math.floorMod(x * 31 + z * 17, 3)) {
                            case 1 -> TFEntities.SWARM_SPIDER.get();
                            case 2 -> TFEntities.HOSTILE_WOLF.get();
                            default -> TFEntities.HEDGE_SPIDER.get();
                        };
                        spawner.setEntityId(type, random);
                    }
                }
                // a spider den: webs strung across the corners, an old skull on the cage
                put(level, cb, x, g + 2, z, Blocks.SKELETON_SKULL.defaultBlockState());
                int h = Math.floorMod(x * 13 + z * 7, 4);
                int[][] corners = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
                for (int q = 0; q < 4; q++) {
                    int[] cc = corners[q];
                    put(level, cb, x + cc[0], g + 3, z + cc[1], Blocks.COBWEB.defaultBlockState());
                    if (q == h || q == (h + 2) % 4) {
                        put(level, cb, x + cc[0], g + 2, z + cc[1], Blocks.COBWEB.defaultBlockState());
                    }
                }
            }
            case HedgeMazeLayout.ALTAR -> {
                int r = Math.max(Math.abs(dx), Math.abs(dz));
                if (r == 2) {
                    put(level, cb, x, g - 1, z, Blocks.POLISHED_ANDESITE_SLAB.defaultBlockState());
                } else {
                    put(level, cb, x, g - 1, z, Blocks.POLISHED_ANDESITE.defaultBlockState());
                    put(level, cb, x, g, z, r == 0 ? Blocks.CHISELED_STONE_BRICKS.defaultBlockState()
                            : Blocks.SMOOTH_STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM));
                }
            }
            case HedgeMazeLayout.POST -> {
                put(level, cb, x, g - 1, z, Blocks.DARK_OAK_FENCE.defaultBlockState());
                put(level, cb, x, g, z, Blocks.DARK_OAK_FENCE.defaultBlockState());
                put(level, cb, x, g + 1, z, Blocks.LANTERN.defaultBlockState());
            }
            default -> {
            }
        }
    }

    /** The way out of a dead end: the one side whose hedge line, two cells off the centre, is open. */
    private static Direction openSide(HedgeMazeLayout l, int i, int k) {
        for (Direction d : new Direction[] {Direction.SOUTH, Direction.NORTH, Direction.EAST, Direction.WEST}) {
            if (HedgeMazeLayout.walkable(l.at(i + 2 * d.getStepX(), k + 2 * d.getStepZ()))) {
                return d;
            }
        }
        for (Direction d : new Direction[] {Direction.SOUTH, Direction.NORTH, Direction.EAST, Direction.WEST}) {
            if (HedgeMazeLayout.walkable(l.at(i + d.getStepX(), k + d.getStepZ()))) {
                return d;
            }
        }
        return Direction.SOUTH;
    }

    private void chest(WorldGenLevel level, BoundingBox cb, int x, int y, int z, Direction face, ResourceKey<LootTable> table) {
        BlockPos at = new BlockPos(x, y, z);
        if (!cb.isInside(at)) {
            return;
        }
        level.setBlock(at, TFBlocks.TWILIGHT_OAK_CHEST.get().defaultBlockState().setValue(ChestBlock.FACING, face), 2);
        TFLootTables.generateChestContents(level, at, table);
    }

    /** Low growth on the lawn round a dead end's centre: moss, clover and the odd mayapple or fiddlehead. */
    private void nookFloor(WorldGenLevel level, BoundingBox cb, HedgeMazeLayout l, int i, int k, int x, int g, int z, int salt) {
        BlockState[] growth = {TFBlocks.MOSS_PATCH.get().defaultBlockState(), TFBlocks.CLOVER_PATCH.get().defaultBlockState(),
                TFBlocks.MAYAPPLE.get().defaultBlockState(), TFBlocks.FIDDLEHEAD.get().defaultBlockState()};
        for (int a = -1; a <= 1; a++) {
            for (int b = -1; b <= 1; b++) {
                if ((a == 0 && b == 0) || l.at(i + a, k + b) != HedgeMazeLayout.LAWN) {
                    continue;
                }
                int h = Math.floorMod((x + a) * 73 + (z + b) * 151 + salt * 17, 7);
                if (h < growth.length) {
                    put(level, cb, x + a, g + 1, z + b, growth[h]);
                }
            }
        }
    }

    /** A quiet corner of the maze: a bench, a planter, a lamp post, a fallen log or a bird bath. */
    private void nook(WorldGenLevel level, BoundingBox cb, HedgeMazeLayout l, int i, int k, int x, int g, int z) {
        Direction out = openSide(l, i, k);
        int kind = Math.floorMod(x * 31 + z * 57 + (x ^ z), 5);
        switch (kind) {
            case 0 -> put(level, cb, x, g + 1, z, TFBlocks.TWILIGHT_OAK_STAIRS.get().defaultBlockState()
                    .setValue(StairBlock.FACING, out.getOpposite()));
            case 1 -> {
                put(level, cb, x, g + 1, z, Blocks.MOSSY_STONE_BRICKS.defaultBlockState());
                BlockState[] pots = {TFBlocks.POTTED_MAYAPPLE.get().defaultBlockState(), TFBlocks.POTTED_FIDDLEHEAD.get().defaultBlockState(),
                        TFBlocks.POTTED_MUSHGLOOM.get().defaultBlockState(), TFBlocks.POTTED_TWILIGHT_OAK_SAPLING.get().defaultBlockState()};
                put(level, cb, x, g + 2, z, pots[Math.floorMod(x + z, pots.length)]);
            }
            case 2 -> {
                put(level, cb, x, g + 1, z, TFBlocks.TWILIGHT_OAK_FENCE.get().defaultBlockState());
                put(level, cb, x, g + 2, z, TFBlocks.TWILIGHT_OAK_FENCE.get().defaultBlockState());
                put(level, cb, x, g + 3, z, TFBlocks.FIREFLY_JAR.get().defaultBlockState());
            }
            case 3 -> {
                Direction.Axis along = out.getAxis() == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X;
                put(level, cb, x, g + 1, z, TFBlocks.TWILIGHT_OAK_LOG.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, along));
                put(level, cb, x, g + 2, z, TFBlocks.MUSHGLOOM.get().defaultBlockState());
            }
            default -> put(level, cb, x, g + 1, z, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3));
        }
        nookFloor(level, cb, l, i, k, x, g, z, kind + 1);
    }

    /**
     * Furniture of gazebo {@code t}: a picnic table, a potting bench, a reading corner or a bird bath. u and v are the
     * plan's local axes, scaled by the corner signs so u = 2 always backs on a garden wall.
     */
    private void furnish(WorldGenLevel level, BoundingBox cb, int t, int gx, int g, int gz, int sx, int sz) {
        Direction uDir = sx > 0 ? Direction.EAST : Direction.WEST;
        Direction vDir = sz > 0 ? Direction.SOUTH : Direction.NORTH;
        int y = g + 1;
        switch (t) {
            case HedgeMazeLayout.PICNIC -> {
                put(level, cb, gx, y, gz, TFBlocks.TWILIGHT_OAK_FENCE.get().defaultBlockState());
                put(level, cb, gx, y + 1, gz, TFBlocks.TWILIGHT_OAK_PLATE.get().defaultBlockState());
                put(level, cb, gx - sx, y, gz, TFBlocks.TWILIGHT_OAK_STAIRS.get().defaultBlockState().setValue(StairBlock.FACING, uDir.getOpposite()));
                put(level, cb, gx + sx, y, gz, TFBlocks.TWILIGHT_OAK_STAIRS.get().defaultBlockState().setValue(StairBlock.FACING, uDir));
                chest(level, cb, gx + 2 * sx, y, gz + 2 * sz, uDir.getOpposite(), TFLootTables.HEDGE_CLOTH);
                put(level, cb, gx + 2 * sx, y, gz - sz, TFBlocks.POTTED_MAYAPPLE.get().defaultBlockState());
                plant(level, cb, gx - 2 * sx, y, gz + 2 * sz, TFBlocks.CLOVER_PATCH.get().defaultBlockState());
                plant(level, cb, gx + sx, y, gz - 2 * sz, TFBlocks.CLOVER_PATCH.get().defaultBlockState());
            }
            case HedgeMazeLayout.POTTING -> {
                BlockState[] pots = {TFBlocks.POTTED_MAYAPPLE.get().defaultBlockState(), TFBlocks.POTTED_FIDDLEHEAD.get().defaultBlockState(),
                        TFBlocks.POTTED_TWILIGHT_OAK_SAPLING.get().defaultBlockState(), TFBlocks.POTTED_MUSHGLOOM.get().defaultBlockState()};
                for (int v = -1; v <= 1; v++) {
                    put(level, cb, gx + 2 * sx, y, gz + v * sz, TFBlocks.TWILIGHT_OAK_PLANKS.get().defaultBlockState());
                    put(level, cb, gx + 2 * sx, y + 1, gz + v * sz, pots[v + 1]);
                }
                put(level, cb, gx + 2 * sx, y, gz + 2 * sz, Blocks.COMPOSTER.defaultBlockState());
                put(level, cb, gx + sx, y, gz + 2 * sz, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3));
                put(level, cb, gx, y, gz + 2 * sz, TFBlocks.TWILIGHT_OAK_PLANKS.get().defaultBlockState());
                put(level, cb, gx, y + 1, gz + 2 * sz, pots[3]);
                plant(level, cb, gx - sx, y, gz + sz, TFBlocks.MAYAPPLE.get().defaultBlockState());
                plant(level, cb, gx + sx, y, gz - sz, TFBlocks.FIDDLEHEAD.get().defaultBlockState());
            }
            case HedgeMazeLayout.READING -> {
                for (int v = -1; v <= 1; v++) {
                    put(level, cb, gx + 2 * sx, y, gz + v * sz, TFBlocks.CANOPY_BOOKSHELF.get().defaultBlockState());
                    put(level, cb, gx + 2 * sx, y + 1, gz + v * sz, TFBlocks.CANOPY_BOOKSHELF.get().defaultBlockState());
                }
                put(level, cb, gx + 2 * sx, y + 2, gz, TFBlocks.FIREFLY_JAR.get().defaultBlockState());
                chest(level, cb, gx + 2 * sx, y, gz + 2 * sz, vDir.getOpposite(), TFLootTables.HEDGE_MAZE);
                put(level, cb, gx, y, gz, TFBlocks.CANOPY_STAIRS.get().defaultBlockState().setValue(StairBlock.FACING, uDir.getOpposite()));
                put(level, cb, gx - sx, y, gz + 2 * sz, Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, vDir.getOpposite()));
                plant(level, cb, gx + sx, y, gz + sz, TFBlocks.MOSS_PATCH.get().defaultBlockState());
            }
            default -> {
                put(level, cb, gx, y, gz, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3));
                for (int[] c : new int[][] {{2, 0}, {0, 2}}) {
                    put(level, cb, gx + c[0] * sx, y, gz + c[1] * sz, TFBlocks.TWILIGHT_OAK_FENCE.get().defaultBlockState());
                    put(level, cb, gx + c[0] * sx, y + 1, gz + c[1] * sz, TFBlocks.FIREFLY_JAR.get().defaultBlockState());
                }
                int[][] beds = {{1, 1, 2}, {-1, 1, 3}, {1, -1, 3}, {-1, -1, 2}, {2, 2, 0}, {-2, 0, 1}, {0, -2, 1}};
                BlockState[] growth = {TFBlocks.MOSS_PATCH.get().defaultBlockState(), TFBlocks.CLOVER_PATCH.get().defaultBlockState(),
                        TFBlocks.MAYAPPLE.get().defaultBlockState(), TFBlocks.FIDDLEHEAD.get().defaultBlockState()};
                for (int[] b : beds) {
                    plant(level, cb, gx + b[0] * sx, y, gz + b[1] * sz, growth[b[2]]);
                }
            }
        }
    }

    private void gazebo(WorldGenLevel level, BoundingBox cb, int gx, int g, int gz) {
        for (int k = 0; k < 4; k++) {
            int r = 4 - k;
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    put(level, cb, gx + dx, g + 5 + k, gz + dz, Blocks.DARK_OAK_PLANKS.defaultBlockState());
                }
            }
        }
        put(level, cb, gx, g + 9, gz, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
        put(level, cb, gx, g + 4, gz, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
    }

    /** A low plant in a gazebo, on a square of lawn let into the stone floor. */
    private void plant(WorldGenLevel level, BoundingBox cb, int x, int y, int z, BlockState state) {
        put(level, cb, x, y - 1, z, Blocks.GRASS_BLOCK.defaultBlockState());
        put(level, cb, x, y, z, state);
    }

    private void put(WorldGenLevel level, BoundingBox cb, int x, int y, int z, BlockState state) {
        BlockPos pos = new BlockPos(x, y, z);
        if (!cb.isInside(pos)) {
            return;
        }
        level.setBlock(pos, PaletteManager.swap(PALETTE, state, pos), 2);
    }
}
