package dev.twilightreckoning.registry;

import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.world.BlueprintPiece;
import dev.twilightreckoning.world.BlueprintStructure;
import dev.twilightreckoning.world.LichTowerPiece;
import dev.twilightreckoning.world.LichTowerStructure;
import dev.twilightreckoning.world.PaletteProcessor;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class TRStructures {
    public static final DeferredRegister<StructureType<?>> TYPES = DeferredRegister.create(Registries.STRUCTURE_TYPE, TwilightReckoning.MOD_ID);
    public static final DeferredRegister<StructurePieceType> PIECES = DeferredRegister.create(Registries.STRUCTURE_PIECE, TwilightReckoning.MOD_ID);

    public static final DeferredHolder<StructureType<?>, StructureType<LichTowerStructure>> LICH_TOWER =
        TYPES.register("lich_tower", () -> () -> LichTowerStructure.CODEC);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> LICH_TOWER_PIECE =
        PIECES.register("lich_tower_piece", () -> (StructurePieceType.StructureTemplateType) LichTowerPiece::new);

    public static final DeferredRegister<StructureProcessorType<?>> PROCESSORS = DeferredRegister.create(Registries.STRUCTURE_PROCESSOR, TwilightReckoning.MOD_ID);

    public static final DeferredHolder<StructureType<?>, StructureType<BlueprintStructure>> BLUEPRINT =
        TYPES.register("blueprint", () -> () -> BlueprintStructure.CODEC);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> BLUEPRINT_PIECE =
        PIECES.register("blueprint_piece", () -> (StructurePieceType.StructureTemplateType) BlueprintPiece::new);
    public static final DeferredHolder<StructureProcessorType<?>, StructureProcessorType<PaletteProcessor>> PALETTE =
        PROCESSORS.register("palette", () -> () -> PaletteProcessor.CODEC);

    public static final DeferredHolder<StructureType<?>, StructureType<dev.twilightreckoning.world.HedgeMazeStructure>> HEDGE_MAZE =
        TYPES.register("hedge_maze", () -> () -> dev.twilightreckoning.world.HedgeMazeStructure.CODEC);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> HEDGE_MAZE_PIECE =
        PIECES.register("hedge_maze_piece", () -> (StructurePieceType.ContextlessType) dev.twilightreckoning.world.HedgeMazePiece::new);

    public static final DeferredHolder<StructureType<?>, StructureType<dev.twilightreckoning.world.TRLabyrinthStructure>> LABYRINTH =
        TYPES.register("labyrinth", () -> () -> dev.twilightreckoning.world.TRLabyrinthStructure.CODEC);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> LABYRINTH_MAZE =
        PIECES.register("labyrinth_maze", () -> (StructurePieceType) dev.twilightreckoning.world.LabyrinthMaze::new);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> LABYRINTH_HALL =
        PIECES.register("labyrinth_hall", () -> (StructurePieceType.ContextlessType) dev.twilightreckoning.world.LabyrinthHallPiece::new);

    public static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(Registries.FEATURE, TwilightReckoning.MOD_ID);
    public static final DeferredHolder<Feature<?>, dev.twilightreckoning.world.ArenaSafeThornFeature> THORNS =
        FEATURES.register("thorns", dev.twilightreckoning.world.ArenaSafeThornFeature::new);

    /** Structure types are shared by every structure group; the thorns feature only serves the Thorn Arena. */
    public static void register(IEventBus modBus, boolean thornArena) {
        TYPES.register(modBus);
        if (thornArena) {
            FEATURES.register(modBus);
        }
        PIECES.register(modBus);
        PROCESSORS.register(modBus);
    }

    private TRStructures() {}
}
