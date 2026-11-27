package dev.twilightreckoning.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.twilightreckoning.registry.TRStructures;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.level.saveddata.maps.MapDecorationType;
import twilightforest.util.WorldUtil;
import twilightforest.world.components.structures.util.AdvancementLockedStructure;
import twilightforest.world.components.structures.util.ControlledSpawningStructure;
import twilightforest.world.components.structures.util.ControlledSpawns;
import twilightforest.world.components.structures.util.DecorationClearance;
import twilightforest.world.components.structures.util.StructureHints;

/**
 * The Lich Tower built from templates: the shared tower, its yard and crown, plus one gatehouse picked from a weighted
 * list. Keeps Twilight Forest's progression lock, controlled spawns, hints and conquest by extending its base class.
 */
public final class LichTowerStructure extends ControlledSpawningStructure {
    public static final MapCodec<LichTowerStructure> CODEC = RecordCodecBuilder.mapCodec(i -> controlledSpawningCodec(i)
        .and(WeightedList.codec(Codec.STRING).fieldOf("gates").forGetter(s -> s.gates))
        .apply(i, LichTowerStructure::new));

    private final WeightedList<String> gates;

    public LichTowerStructure(ControlledSpawns.ControlledSpawningConfig spawns, AdvancementLockedStructure.AdvancementLockConfig lock,
                              Optional<StructureHints.HintConfig> hints, Optional<DecorationClearance.DecorationConfig> decoration,
                              Boolean centerInChunk, Optional<Holder<MapDecorationType>> icon, StructureSettings settings,
                              WeightedList<String> gates) {
        super(spawns, lock, hints, decoration, centerInChunk, icon, settings);
        this.gates = gates;
    }

    @Override
    public int adjustForTerrain(GenerationContext context, int x, int z) {
        return WorldUtil.adjustForTerrain(context, x, z, 32, 4);
    }

    @Override
    protected StructurePiece getFirstPiece(GenerationContext context, RandomSource random, ChunkPos chunk, int x, int y, int z) {
        return new LichTowerPiece(context.structureTemplateManager(), LichTowerLayout.SHARED.getFirst(), new BlockPos(x, y, z));
    }

    @Override
    protected void generateFromStartingPiece(StructurePiece first, GenerationContext context, StructurePiecesBuilder builder) {
        StructureTemplateManager templates = context.structureTemplateManager();
        LichTowerLayout.Tile head = LichTowerLayout.SHARED.getFirst();
        BlockPos centre = ((LichTowerPiece) first).origin().offset(-head.dx(), -head.dy(), -head.dz());
        builder.addPiece(first);
        for (int k = 1; k < LichTowerLayout.SHARED.size(); k++) {
            builder.addPiece(new LichTowerPiece(templates, LichTowerLayout.SHARED.get(k), centre));
        }
        RandomSource random = RandomSource.create(context.seed() ^ (centre.getX() * 341873128712L + centre.getZ() * 132897987541L));
        String gate = gates.getRandom(random).orElse("g1");
        builder.addPiece(new LichTowerPiece(templates, LichTowerLayout.gate(gate), centre));
    }

    @Override
    public StructureType<?> type() {
        return TRStructures.LICH_TOWER.get();
    }
}
