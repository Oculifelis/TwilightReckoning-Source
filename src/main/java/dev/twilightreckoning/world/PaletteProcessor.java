package dev.twilightreckoning.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import dev.twilightreckoning.registry.TRStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/** Swaps each role's default block for a block from the named palette while the template is placed. */
public final class PaletteProcessor extends StructureProcessor {
    public static final MapCodec<PaletteProcessor> CODEC = Codec.STRING.fieldOf("palette").xmap(PaletteProcessor::new, p -> p.palette);

    private final String palette;

    public PaletteProcessor(String palette) {
        this.palette = palette;
    }

    @Override
    public StructureTemplate.StructureBlockInfo processBlock(LevelReader level, BlockPos target, BlockPos reference,
                                                            StructureTemplate.StructureBlockInfo original,
                                                            StructureTemplate.StructureBlockInfo processed, StructurePlaceSettings settings) {
        if (processed == null) {
            return null;
        }
        BlockState from = processed.state();
        BlockState to = PaletteManager.swap(palette, from, processed.pos());
        if (to == from) {
            return processed;
        }
        return new StructureTemplate.StructureBlockInfo(processed.pos(), to, to.getBlock() == from.getBlock() ? processed.nbt() : null);
    }

    @Override
    protected StructureProcessorType<?> getType() {
        return TRStructures.PALETTE.get();
    }
}
