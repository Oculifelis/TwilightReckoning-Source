package dev.twilightreckoning.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.twilightreckoning.registry.TRStructures;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.saveddata.maps.MapDecorationType;
import twilightforest.util.WorldUtil;
import twilightforest.world.components.structures.CustomDensitySource;
import twilightforest.world.components.structures.util.DecorationClearance;
import twilightforest.world.components.structures.util.LandmarkStructure;

/** The walled garden Hedge Maze: a new maze for every placement, laid out by {@link HedgeMazeLayout}. */
public final class HedgeMazeStructure extends LandmarkStructure implements CustomDensitySource {
    public static final MapCodec<HedgeMazeStructure> CODEC = RecordCodecBuilder.mapCodec(i -> landmarkCodec(i)
        .and(Codec.intRange(7, 31).optionalFieldOf("cells", 19).forGetter(s -> s.cells))
        .apply(i, HedgeMazeStructure::new));

    private final int cells;

    public HedgeMazeStructure(Optional<DecorationClearance.DecorationConfig> decoration, Boolean centerInChunk,
                              Optional<Holder<MapDecorationType>> icon, StructureSettings settings, Integer cells) {
        super(decoration, centerInChunk, icon, settings);
        this.cells = cells | 1;
    }

    public int cells() {
        return cells;
    }

    @Override
    protected StructurePiece getFirstPiece(GenerationContext context, RandomSource random, ChunkPos chunk, int x, int y, int z) {
        return new HedgeMazePiece(x, y, z, cells);
    }

    @Override
    public int adjustForTerrain(GenerationContext context, int x, int z) {
        return WorldUtil.adjustForTerrain(context, x, z, (cells * HedgeMazeLayout.PITCH) / 2 + 4, 4);
    }

    @Override
    public DensityFunction getStructureTerraformer(ChunkPos chunk, StructureStart start) {
        return CustomDensitySource.getInvertedPyramidTerraformer(start, 0, 4);
    }

    @Override
    public StructureType<?> type() {
        return TRStructures.HEDGE_MAZE.get();
    }
}
