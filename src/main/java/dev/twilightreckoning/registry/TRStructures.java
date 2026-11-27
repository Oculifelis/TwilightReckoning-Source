package dev.twilightreckoning.registry;

import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.world.LichTowerPiece;
import dev.twilightreckoning.world.LichTowerStructure;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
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

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
        PIECES.register(modBus);
    }

    private TRStructures() {}
}
