package dev.twilightreckoning.world;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.twilightreckoning.registry.TRStructures;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.saveddata.maps.MapDecorationType;
import twilightforest.world.components.structures.type.LabyrinthStructure;
import twilightforest.world.components.structures.util.AdvancementLockedStructure;
import twilightforest.world.components.structures.util.ControlledSpawns;
import twilightforest.world.components.structures.util.DecorationClearance;
import twilightforest.world.components.structures.util.StructureHints;

/** Twilight Forest's Labyrinth with a larger maze on both floors and a boss hall around the Minoshroom room. */
public final class TRLabyrinthStructure extends LabyrinthStructure {
    public static final MapCodec<TRLabyrinthStructure> CODEC = RecordCodecBuilder.mapCodec(i -> controlledSpawningCodec(i)
        .apply(i, TRLabyrinthStructure::new));

    public TRLabyrinthStructure(ControlledSpawns.ControlledSpawningConfig spawns, AdvancementLockedStructure.AdvancementLockConfig lock,
                                Optional<StructureHints.HintConfig> hints, Optional<DecorationClearance.DecorationConfig> decoration,
                                Boolean centerInChunk, Optional<Holder<MapDecorationType>> icon, StructureSettings settings) {
        super(spawns, lock, hints, decoration, centerInChunk, icon, settings);
    }

    @Override
    protected StructurePiece getFirstPiece(GenerationContext context, RandomSource random, ChunkPos chunk, int x, int y, int z) {
        return new LabyrinthRuins(0, x + 5, y, z + 5);
    }

    @Override
    public StructureType<?> type() {
        return TRStructures.LABYRINTH.get();
    }
}
