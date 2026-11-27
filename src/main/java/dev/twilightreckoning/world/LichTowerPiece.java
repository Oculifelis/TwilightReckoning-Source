package dev.twilightreckoning.world;

import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.registry.TRStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.decoration.painting.Painting;
import net.minecraft.world.entity.decoration.painting.PaintingVariant;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.neoforged.neoforge.common.world.PieceBeardifierModifier;
import twilightforest.world.components.structures.SpawnIndexProvider;
import twilightforest.world.components.structures.util.ProgressionPiece;

/** One template of the Lich Tower. Never rotated. Yard and gate pieces spawn the outdoor mobs, the rest the indoor ones. */
public final class LichTowerPiece extends TemplateStructurePiece implements SpawnIndexProvider, ProgressionPiece, PieceBeardifierModifier {
    public LichTowerPiece(StructureTemplateManager templates, LichTowerLayout.Tile tile, BlockPos centre) {
        super(TRStructures.LICH_TOWER_PIECE.get(), 0, templates, location(tile.name()), location(tile.name()).toString(),
            settings(), centre.offset(tile.dx(), tile.dy(), tile.dz()));
    }

    public LichTowerPiece(StructureTemplateManager templates, CompoundTag tag) {
        super(TRStructures.LICH_TOWER_PIECE.get(), tag, templates, location -> settings());
    }

    private static Identifier location(String name) {
        return Identifier.fromNamespaceAndPath(TwilightReckoning.MOD_ID, "lich_tower/" + name);
    }

    private static StructurePlaceSettings settings() {
        return new StructurePlaceSettings().setRotation(Rotation.NONE).setMirror(Mirror.NONE);
    }

    public String name() {
        return templateName;
    }

    public BlockPos origin() {
        return templatePosition;
    }

    @Override
    public int getSpawnIndex() {
        return templateName.contains("/yard/") || templateName.contains("/gate/") ? 0 : 1;
    }

    /** Only tiles that sit on the ground shape the terrain. Upper tower tiles and the crown would grow floating land rings. */
    private boolean onGround() {
        return !(templateName.contains("/crown") || templateName.matches(".*/body/t_\\d_[12]_\\d$"));
    }

    @Override
    public BoundingBox getBeardifierBox() {
        return getBoundingBox();
    }

    @Override
    public TerrainAdjustment getTerrainAdjustment() {
        return onGround() ? TerrainAdjustment.BEARD_THIN : TerrainAdjustment.NONE;
    }

    @Override
    public int getGroundLevelDelta() {
        return 0;
    }

    @Override
    protected void handleDataMarker(String marker, BlockPos pos, ServerLevelAccessor level, RandomSource random, BoundingBox box) {
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        String[] parts = marker.split(" ");
        if (parts.length != 3 || !parts[0].equals("painting")) {
            return;
        }
        Direction facing = Direction.byName(parts[2]);
        Identifier id = Identifier.tryParse(parts[1]);
        if (facing == null || id == null) {
            return;
        }
        level.registryAccess().lookupOrThrow(Registries.PAINTING_VARIANT)
            .get(ResourceKey.create(Registries.PAINTING_VARIANT, id))
            .ifPresent(variant -> place(level, pos, facing, variant));
    }

    private static void place(ServerLevelAccessor level, BlockPos pos, Direction facing, Holder<PaintingVariant> variant) {
        // Checked against the worldgen region: Painting.survives() reads the live level and stalls chunk generation.
        if (level.getBlockState(pos.relative(facing.getOpposite())).isSolid()) {
            level.addFreshEntityWithPassengers(new Painting(level.getLevel(), pos, facing, variant));
        }
    }
}
