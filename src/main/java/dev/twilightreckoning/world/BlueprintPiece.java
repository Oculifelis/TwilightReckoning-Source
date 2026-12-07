package dev.twilightreckoning.world;

import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.registry.TRStructures;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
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

/**
 * One template tile of a revamped structure. Never rotated. Blocks go through the structure's palette. Ground tiles
 * shape the terrain and spawn the outdoor mobs (label 0), the rest spawn the indoor mobs (label 1).
 */
public final class BlueprintPiece extends TemplateStructurePiece implements SpawnIndexProvider, ProgressionPiece, PieceBeardifierModifier {
    private static final Map<String, BlueprintLayouts.Tile> BY_NAME = new HashMap<>();

    static {
        for (List<BlueprintLayouts.Tile> tiles : BlueprintLayouts.VARIANTS.values()) {
            tiles.forEach(t -> BY_NAME.put(t.name(), t));
        }
    }

    public BlueprintPiece(StructureTemplateManager templates, BlueprintLayouts.Tile tile, BlockPos centre) {
        super(TRStructures.BLUEPRINT_PIECE.get(), 0, templates, location(tile.name()), location(tile.name()).toString(),
            settings(tile.name()), centre.offset(tile.dx(), tile.dy(), tile.dz()));
    }

    public BlueprintPiece(StructureTemplateManager templates, CompoundTag tag) {
        super(TRStructures.BLUEPRINT_PIECE.get(), tag, templates, location -> settings(location.getPath()));
    }

    private static Identifier location(String name) {
        return Identifier.fromNamespaceAndPath(TwilightReckoning.MOD_ID, name);
    }

    /** The palette is the first part of the tile name: stronghold/b/t_0_0_0 uses the stronghold palette. */
    public static String palette(String name) {
        int slash = name.indexOf('/');
        return slash < 0 ? name : name.substring(0, slash);
    }

    private static StructurePlaceSettings settings(String name) {
        return new StructurePlaceSettings().setRotation(Rotation.NONE).setMirror(Mirror.NONE)
            .addProcessor(new PaletteProcessor(palette(name)));
    }

    /** Tile name without the namespace, such as stronghold/b/t_0_0_0. */
    public String name() {
        int colon = templateName.indexOf(':');
        return colon < 0 ? templateName : templateName.substring(colon + 1);
    }

    public BlueprintLayouts.Tile tile() {
        BlueprintLayouts.Tile t = BY_NAME.get(name());
        return t != null ? t : new BlueprintLayouts.Tile(name(), 0, 0, 0, false);
    }

    public BlockPos origin() {
        return templatePosition;
    }

    /** The structure's centre at its design ground level, where its boss room or arena middle is. */
    public BlockPos centre() {
        BlueprintLayouts.Tile t = tile();
        return templatePosition.offset(-t.dx(), -t.dy(), -t.dz());
    }

    @Override
    public int getSpawnIndex() {
        return tile().ground() ? 0 : 1;
    }

    @Override
    public BoundingBox getBeardifierBox() {
        return getBoundingBox();
    }

    @Override
    public TerrainAdjustment getTerrainAdjustment() {
        return tile().ground() ? TerrainAdjustment.BEARD_THIN : TerrainAdjustment.NONE;
    }

    @Override
    public int getGroundLevelDelta() {
        return 0;
    }

    @Override
    protected void handleDataMarker(String marker, BlockPos pos, ServerLevelAccessor level, RandomSource random, BoundingBox box) {
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
    }
}
