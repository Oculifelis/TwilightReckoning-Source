package dev.twilightreckoning.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.twilightreckoning.registry.TRStructures;
import java.util.List;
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
 * A revamped boss structure placed from template tiles listed in {@link BlueprintLayouts}. One variant is picked per
 * structure from a weighted list. Keeps Twilight Forest's progression lock, controlled spawns, hints and conquest.
 */
public final class BlueprintStructure extends ControlledSpawningStructure {
    /** The structure's own settings: variants to pick from, how wide the ground is read, and a height shift. */
    public record Layout(WeightedList<String> variants, int radius, int yOffset) {
        static final MapCodec<Layout> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            WeightedList.codec(Codec.STRING).fieldOf("variants").forGetter(Layout::variants),
            Codec.intRange(4, 96).optionalFieldOf("terrain_radius", 32).forGetter(Layout::radius),
            Codec.intRange(-64, 64).optionalFieldOf("y_offset", 0).forGetter(Layout::yOffset)).apply(i, Layout::new));
    }

    public static final MapCodec<BlueprintStructure> CODEC = RecordCodecBuilder.mapCodec(i -> controlledSpawningCodec(i)
        .and(Layout.CODEC.forGetter(s -> s.layout))
        .apply(i, BlueprintStructure::new));

    private final Layout layout;
    private final WeightedList<String> variants;
    private final int radius;
    private final int yOffset;

    public BlueprintStructure(ControlledSpawns.ControlledSpawningConfig spawns, AdvancementLockedStructure.AdvancementLockConfig lock,
                              Optional<StructureHints.HintConfig> hints, Optional<DecorationClearance.DecorationConfig> decoration,
                              Boolean centerInChunk, Optional<Holder<MapDecorationType>> icon, StructureSettings settings, Layout layout) {
        super(spawns, lock, hints, decoration, centerInChunk, icon, settings);
        this.layout = layout;
        this.variants = layout.variants();
        this.radius = layout.radius();
        this.yOffset = layout.yOffset();
    }

    /** Every variant this structure can build. */
    public List<String> variantKeys() {
        return variants.unwrap().stream().map(w -> w.value()).toList();
    }

    /** The variant built at a centre, the same for every chunk that asks. */
    public String variantAt(long seed, int x, int z) {
        RandomSource random = RandomSource.create(seed ^ (x * 341873128712L + z * 132897987541L));
        String key = variants.getRandom(random).orElseThrow();
        if (!BlueprintLayouts.VARIANTS.containsKey(key)) {
            throw new IllegalStateException("Unknown structure variant " + key);
        }
        return key;
    }

    @Override
    public int adjustForTerrain(GenerationContext context, int x, int z) {
        return WorldUtil.adjustForTerrain(context, x, z, radius, 4) + yOffset;
    }

    @Override
    protected StructurePiece getFirstPiece(GenerationContext context, RandomSource random, ChunkPos chunk, int x, int y, int z) {
        List<BlueprintLayouts.Tile> tiles = BlueprintLayouts.VARIANTS.get(variantAt(context.seed(), x, z));
        return new BlueprintPiece(context.structureTemplateManager(), tiles.getFirst(), new BlockPos(x, y, z));
    }

    @Override
    protected void generateFromStartingPiece(StructurePiece first, GenerationContext context, StructurePiecesBuilder builder) {
        StructureTemplateManager templates = context.structureTemplateManager();
        BlueprintPiece head = (BlueprintPiece) first;
        BlueprintLayouts.Tile tile = head.tile();
        BlockPos centre = head.centre();
        List<BlueprintLayouts.Tile> tiles = BlueprintLayouts.VARIANTS.get(tile.name().substring(0, tile.name().lastIndexOf('/')));
        builder.addPiece(first);
        for (int k = 1; k < tiles.size(); k++) {
            builder.addPiece(new BlueprintPiece(templates, tiles.get(k), centre));
        }
    }

    @Override
    public StructureType<?> type() {
        return TRStructures.BLUEPRINT.get();
    }
}
