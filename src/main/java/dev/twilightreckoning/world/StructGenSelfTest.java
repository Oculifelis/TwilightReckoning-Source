package dev.twilightreckoning.world;

import com.mojang.datafixers.util.Pair;
import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.registry.TRStructures;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Headless check that the Lich Tower, Hedge Maze and Final Castle generate in normal Twilight Forest chunks. Only
 * registered with TR_SELFTEST=structgen. Logs "STRUCTGEN" lines. Each structure is found the way /locate finds it, every
 * chunk its start covers is brought to full status a few per tick, then the real blocks inside it are counted.
 */
public final class StructGenSelfTest {
    private static final ResourceKey<Level> TF = ResourceKey.create(Registries.DIMENSION,
            Identifier.fromNamespaceAndPath("twilightforest", "twilight_forest"));
    private static final int CHUNKS_PER_TICK = 6;

    private record Target(String name, Predicate<String> built, int minBuilt) {}

    private static final List<Target> TARGETS = List.of(
            new Target("lich_tower", id -> id.contains("brick") || id.contains("deepslate_tile") || id.contains("soul_lantern"), 1500),
            new Target("hedge_maze", id -> id.equals("twilightforest:hedge"), 1000),
            new Target("final_castle", id -> id.startsWith("twilightforest:castle"), 5000));

    private static int tick;
    private static boolean done;
    private static int index;
    private static Structure structure;
    private static StructureStart start;
    private static final Deque<ChunkPos> queue = new ArrayDeque<>();
    private static int passes;
    private static int fails;

    private StructGenSelfTest() {}

    private static void log(String s) {
        TwilightReckoning.LOG.info("STRUCTGEN {}", s);
    }

    private static void check(String what, boolean ok, String detail) {
        if (ok) {
            passes++;
        } else {
            fails++;
        }
        log((ok ? "PASS " : "FAIL ") + what + " " + detail);
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        if (done) {
            return;
        }
        MinecraftServer server = event.getServer();
        tick++;
        if (tick < 40) {
            return;
        }
        ServerLevel level = server.getLevel(TF);
        try {
            if (level == null) {
                check("tf_dimension", false, "no level " + TF);
                finish(server);
                return;
            }
            step(level, server);
        } catch (RuntimeException e) {
            fails++;
            log("FAIL exception " + e);
            TwilightReckoning.LOG.error("STRUCTGEN exception", e);
            finish(server);
        }
    }

    private static void step(ServerLevel level, MinecraftServer server) {
        if (index >= TARGETS.size()) {
            finish(server);
            return;
        }
        Target target = TARGETS.get(index);
        if (structure == null) {
            begin(level, target);
            if (start == null) {
                next();
            }
            return;
        }
        for (int i = 0; i < CHUNKS_PER_TICK && !queue.isEmpty(); i++) {
            ChunkPos cp = queue.poll();
            level.getChunk(cp.x(), cp.z());
        }
        if (queue.isEmpty()) {
            inspect(level, target);
            next();
        }
    }

    private static void next() {
        index++;
        structure = null;
        start = null;
        queue.clear();
    }

    private static void begin(ServerLevel level, Target target) {
        Holder<Structure> holder = level.registryAccess().lookupOrThrow(Registries.STRUCTURE)
                .get(ResourceKey.create(Registries.STRUCTURE, Identifier.fromNamespaceAndPath("twilightforest", target.name())))
                .orElse(null);
        if (holder == null) {
            check(target.name() + "_registered", false, "missing");
            return;
        }
        structure = holder.value();
        log(target.name() + " type=" + BuiltInRegistries.STRUCTURE_TYPE.getKey(structure.type()));
        Pair<BlockPos, Holder<Structure>> found = level.getChunkSource().getGenerator()
                .findNearestMapStructure(level, HolderSet.direct(holder), BlockPos.ZERO, 100, false);
        check(target.name() + "_located", found != null, "at=" + (found == null ? null : found.getFirst()));
        if (found == null) {
            return;
        }
        ChunkPos home = ChunkPos.containing(found.getFirst());
        // The locate result and the start chunk are close; look at full chunks around it for the stored start.
        for (int r = 0; r <= 3 && start == null; r++) {
            for (int dx = -r; dx <= r && start == null; dx++) {
                for (int dz = -r; dz <= r && start == null; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
                        continue;
                    }
                    ChunkAccess chunk = level.getChunk(home.x() + dx, home.z() + dz);
                    StructureStart s = chunk.getStartForStructure(structure);
                    if (s != null && s.isValid()) {
                        start = s;
                    }
                }
            }
        }
        check(target.name() + "_start_in_full_chunk", start != null, "near chunk " + home);
        if (start == null) {
            return;
        }
        BoundingBox box = start.getBoundingBox();
        log(target.name() + " start chunk=" + start.getChunkPos() + " pieces=" + start.getPieces().size() + " box=" + box);
        for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) {
            for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) {
                queue.add(new ChunkPos(cx, cz));
            }
        }
        log(target.name() + " generating " + queue.size() + " chunks to full status");
    }

    private static void inspect(ServerLevel level, Target target) {
        BoundingBox box = start.getBoundingBox();
        Map<String, Integer> counts = new HashMap<>();
        int built = 0;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                for (int y = box.minY(); y <= box.maxY(); y++) {
                    p.set(x, y, z);
                    String id = BuiltInRegistries.BLOCK.getKey(level.getBlockState(p).getBlock()).toString();
                    if (target.built().test(id)) {
                        built++;
                        counts.merge(id, 1, Integer::sum);
                    }
                }
            }
        }
        List<Map.Entry<String, Integer>> top = new ArrayList<>(counts.entrySet());
        top.sort(Map.Entry.<String, Integer>comparingByValue(Comparator.reverseOrder()));
        check(target.name() + "_blocks_built", built >= target.minBuilt(),
                "built=" + built + " (need " + target.minBuilt() + ") top=" + top.subList(0, Math.min(6, top.size())));
        if (target.name().equals("lich_tower")) {
            boolean ours = structure.type() == TRStructures.LICH_TOWER.get();
            long tiles = start.getPieces().stream().filter(pc -> pc instanceof LichTowerPiece).count();
            List<String> gates = start.getPieces().stream().filter(pc -> pc instanceof LichTowerPiece)
                    .map(pc -> ((LichTowerPiece) pc).name()).filter(n -> n.contains("/gate/")).toList();
            check("lich_tower_is_rebuilt", ours && tiles == start.getPieces().size() && gates.size() == 1,
                    "type_ours=" + ours + " tiles=" + tiles + "/" + start.getPieces().size() + " gate=" + gates);
            // The tower stands well above the ground it sits on.
            int top0 = 0;
            for (StructurePiece pc : start.getPieces()) {
                top0 = Math.max(top0, pc.getBoundingBox().maxY());
            }
            BlockPos crown = null;
            for (int y = top0; y > box.minY() && crown == null; y--) {
                for (int x = box.minX(); x <= box.maxX() && crown == null; x++) {
                    for (int z = box.minZ(); z <= box.maxZ() && crown == null; z++) {
                        p.set(x, y, z);
                        if (target.built().test(BuiltInRegistries.BLOCK.getKey(level.getBlockState(p).getBlock()).toString())) {
                            crown = p.immutable();
                        }
                    }
                }
            }
            check("lich_tower_stands_tall", crown != null && crown.getY() - box.minY() > 40,
                    "highest tower block=" + crown + " box minY=" + box.minY());
        }
    }

    private static void finish(MinecraftServer server) {
        done = true;
        log("END passes=" + passes + " fails=" + fails);
        server.halt(false);
    }
}
