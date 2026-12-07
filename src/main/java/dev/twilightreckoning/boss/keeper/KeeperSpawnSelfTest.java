package dev.twilightreckoning.boss.keeper;

import com.mojang.authlib.GameProfile;
import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.boss.newboss.NewBossEntity;
import dev.twilightreckoning.boss.newboss.NewBossEvents;
import dev.twilightreckoning.boss.newboss.StructureBossSpawns;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import twilightforest.world.components.structures.HedgeMazeComponent;

/**
 * Headless check that the Keeper comes to the Hedge Maze. Only registered with TR_SELFTEST=keeper_spawn. Logs
 * "KEEPERSPAWN" lines. A whole Twilight Forest dimension is not made here: the test builds Twilight Forest's own
 * Hedge Maze piece in the overworld and records it as a twilightforest:hedge_maze structure in the chunks it covers,
 * as worldgen does. A headless server has no real player in the level's player list, so the trigger is called
 * with a stand-in position, the same call the tick hook makes for each player.
 */
public final class KeeperSpawnSelfTest {
    private static int tick;
    private static boolean done;
    private static StructureStart start;
    private static KeeperEntity keeper;
    private static ServerPlayer player;
    private static int passes;
    private static int fails;

    private KeeperSpawnSelfTest() {}

    private static void log(String s) {
        TwilightReckoning.LOG.info("KEEPERSPAWN {}", s);
    }

    private static void check(String what, boolean ok, String detail) {
        if (ok) {
            passes++;
        } else {
            fails++;
        }
        log((ok ? "PASS " : "FAIL ") + what + " " + detail);
    }

    private static List<KeeperEntity> keepers(ServerLevel level) {
        return level.getEntitiesOfClass(KeeperEntity.class, AABB.of(StructureBossSpawns.box(start)).inflate(32));
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        if (done) {
            return;
        }
        MinecraftServer server = event.getServer();
        ServerLevel level = server.getLevel(Level.OVERWORLD);
        if (level == null) {
            return;
        }
        tick++;
        try {
            run(server, level);
        } catch (RuntimeException e) {
            fails++;
            log("FAIL exception " + e);
            TwilightReckoning.LOG.error("KEEPERSPAWN exception", e);
            finish(server);
        }
    }

    private static void buildMaze(ServerLevel level, BlockPos at, int fy) {
        Structure maze = level.registryAccess().lookupOrThrow(Registries.STRUCTURE)
                .getValue(Identifier.fromNamespaceAndPath("twilightforest", "hedge_maze"));
        StructurePiece piece = new HedgeMazeComponent(0, at.getX(), fy, at.getZ());
        ChunkPos home = ChunkPos.containing(at);
        start = new StructureStart(maze, home, 0, new PiecesContainer(List.of(piece)));
        BoundingBox box = start.getBoundingBox();
        log("maze piece box=" + box);
        level.getChunk(home.x(), home.z()).setStartForStructure(maze, start);
        for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) {
            for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) {
                ChunkAccess chunk = level.getChunk(cx, cz);
                chunk.addReferenceForStructure(maze, home.pack());
                ChunkPos cp = new ChunkPos(cx, cz);
                BoundingBox chunkBox = new BoundingBox(cp.getMinBlockX(), level.getMinY(), cp.getMinBlockZ(),
                        cp.getMaxBlockX(), level.getMaxY(), cp.getMaxBlockZ());
                start.placeInChunk(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(), chunkBox, cp);
            }
        }
    }

    private static void run(MinecraftServer server, ServerLevel level) {
        if (tick == 60) {
            server.setDifficulty(Difficulty.HARD, true);
            BlockPos at = level.getRespawnData().pos();
            for (int dx = -4; dx <= 4; dx++) {
                for (int dz = -4; dz <= 4; dz++) {
                    level.setChunkForced((at.getX() >> 4) + dx, (at.getZ() >> 4) + dz, true);
                }
            }
            int fy = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ());
            for (Entity e : level.getEntitiesOfClass(Entity.class, new AABB(at).inflate(80))) {
                if (e instanceof Mob) {
                    e.discard();
                }
            }
            // Flat stone ground with clear air above, so the maze sits like it does on Twilight Forest grass.
            for (int dx = -34; dx <= 34; dx++) {
                for (int dz = -34; dz <= 34; dz++) {
                    for (int dy = 1; dy <= 3; dy++) {
                        level.setBlockAndUpdate(new BlockPos(at.getX() + dx, fy - dy, at.getZ() + dz), Blocks.STONE.defaultBlockState());
                    }
                    for (int dy = 0; dy < 16; dy++) {
                        level.setBlockAndUpdate(new BlockPos(at.getX() + dx, fy + dy, at.getZ() + dz), Blocks.AIR.defaultBlockState());
                    }
                }
            }
            buildMaze(level, at, fy);
            BoundingBox box = StructureBossSpawns.box(start);
            log("maze box after placing=" + box);
            int hedges = 0;
            for (BlockPos p : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
                if (level.getBlockState(p).is(BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath("twilightforest", "hedge")))) {
                    hedges++;
                }
            }
            check("tf_maze_built", hedges > 200, "hedges=" + hedges + " box=" + box);
            BlockPos inside = new BlockPos(box.minX() + 2, box.minY() + 4, box.minZ() + 2);
            check("structure_found", level.structureManager().getStructureWithPieceAt(inside, StructureBossSpawns.structures("keeper_structures")).isValid(),
                    "at=" + inside);
        }
        if (tick == 80) {
            BoundingBox box = StructureBossSpawns.box(start);
            StructureBossSpawns.done(level).forget(StructureBossSpawns.key(StructureBossSpawns.ENTRIES.get(0), start));
            NewBossEntity outside = StructureBossSpawns.checkAt(level, new BlockPos(box.maxX() + 12, box.minY() + 4, box.maxZ() + 12));
            check("no_spawn_outside", outside == null && keepers(level).isEmpty(), "keepers=" + keepers(level).size());
            NewBossEntity b = StructureBossSpawns.checkAt(level, new BlockPos(box.minX() + 2, box.minY() + 4, box.minZ() + 2));
            check("spawn_on_entry", b instanceof KeeperEntity && keepers(level).size() == 1, "boss=" + b + " keepers=" + keepers(level).size());
            if (!(b instanceof KeeperEntity k)) {
                finish(server);
                return;
            }
            keeper = k;
            Vec3 home = keeper.home();
            Vec3 mid = new Vec3((box.minX() + box.maxX() + 1) / 2.0, home.y, (box.minZ() + box.maxZ() + 1) / 2.0);
            BlockPos foot = BlockPos.containing(home);
            boolean open = level.getBlockState(foot.below()).isFaceSturdy(level, foot.below(), Direction.UP)
                    && level.getBlockState(foot).getCollisionShape(level, foot).isEmpty()
                    && level.getBlockState(foot.above()).getCollisionShape(level, foot.above()).isEmpty()
                    && level.getBlockState(foot.above(2)).getCollisionShape(level, foot.above(2)).isEmpty();
            check("altar_near_middle", home.distanceTo(mid) <= 12 && open, "home=" + home + " mid=" + mid + " open=" + open);
            check("standing_on_altar", keeper.position().distanceTo(home) < 0.01, "pos=" + keeper.position() + " home=" + home);
            String key = StructureBossSpawns.key(StructureBossSpawns.ENTRIES.get(0), start);
            check("saved_with_world", StructureBossSpawns.done(level).has(key) && StructureBossSpawns.done(level).isDirty(), "key=" + key);
            NewBossEntity again = StructureBossSpawns.checkAt(level, new BlockPos(box.minX() + 2, box.minY() + 4, box.minZ() + 2));
            check("only_once", again == null && keepers(level).size() == 1, "again=" + again + " keepers=" + keepers(level).size());
        }
        if (tick == 140 && keeper != null) {
            check("alive_after_ticks", keeper.isAlive() && !keeper.isRemoved(), "keeper=" + keeper);
            player = FakePlayerFactory.get(level, new GameProfile(UUID.nameUUIDFromBytes(new byte[] {57}), "trkeeperspawn"));
            ItemStack charm = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath("twilightforest", "charm_of_keeping_1")));
            player.setItemInHand(InteractionHand.MAIN_HAND, charm);
            Vec3 home = keeper.home();
            player.snapTo(home.x + 1.5, home.y, home.z, 0, 0);
            boolean used = NewBossEvents.useKeepsake(level, player, BlockPos.containing(home).below(), player.getMainHandItem());
            check("keepsake_on_altar", used && keeper.isRemoved(), "used=" + used + " removed=" + keeper.isRemoved());
            BoundingBox box = StructureBossSpawns.box(start);
            NewBossEntity back = StructureBossSpawns.checkAt(level, new BlockPos(box.minX() + 2, box.minY() + 4, box.minZ() + 2));
            check("not_back_after_end", back == null && keepers(level).isEmpty(), "back=" + back + " keepers=" + keepers(level).size());
            finish(server);
        }
    }

    private static void finish(MinecraftServer server) {
        done = true;
        log("END passes=" + passes + " fails=" + fails);
        server.halt(false);
    }
}
