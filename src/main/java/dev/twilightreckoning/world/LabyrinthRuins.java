package dev.twilightreckoning.world;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePieceAccessor;
import twilightforest.world.components.structures.minotaurmaze.MazeEntranceShaftComponent;
import twilightforest.world.components.structures.minotaurmaze.MazeMoundComponent;
import twilightforest.world.components.structures.minotaurmaze.MazeRuinsComponent;

/** Surface ruins of the Labyrinth: Twilight Forest's ruins, entrance shaft and mound over the larger {@link LabyrinthMaze}. */
public final class LabyrinthRuins extends MazeRuinsComponent {
    public LabyrinthRuins(int index, int x, int y, int z) {
        super(index, x, y, z);
    }

    @Override
    public void addChildren(StructurePiece parent, StructurePieceAccessor list, RandomSource random) {
        int centre = LabyrinthMaze.SIZE / 2;
        LabyrinthMaze maze = new LabyrinthMaze(1, boundingBox.minX(), boundingBox.minY() - 14, boundingBox.minZ(), centre, centre, 1, random);
        list.addPiece(maze);
        maze.addChildren(this, list, random);
        MazeEntranceShaftComponent shaft = new MazeEntranceShaftComponent(2, random, boundingBox.minX() + 1, boundingBox.minY(), boundingBox.minZ() + 1);
        list.addPiece(shaft);
        shaft.addChildren(this, list, random);
        MazeMoundComponent mound = new MazeMoundComponent(2, random, boundingBox.minX() - 14, boundingBox.maxY(), boundingBox.minZ() - 14);
        list.addPiece(mound);
        mound.addChildren(this, list, random);
    }
}
