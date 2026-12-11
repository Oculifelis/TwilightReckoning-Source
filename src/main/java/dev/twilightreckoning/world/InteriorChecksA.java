package dev.twilightreckoning.world;

import dev.twilightreckoning.TwilightReckoning;
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Interior checks for the Naga Courtyard, the Hedge Maze and the Labyrinth boss hall, run by {@link StructGenSelfTest}:
 * template block states are real, every loot chest is a Twilight Forest chest with a Twilight Forest loot table, the
 * chest count sits in its range, and a player walking from the way in (steps up at most 0.6, drops at most 3.5, no
 * jumps) can stand next to every chest. Also writes a block dump of the built structure under run-server/structdump
 * for the review pictures.
 */
final class InteriorChecksA {
    interface Out {
        void check(String what, boolean ok, String detail);
    }

    private static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private InteriorChecksA() {}

    private static void log(String s) {
        TwilightReckoning.LOG.info("STRUCTGEN {}", s);
    }

    /** Runs the checks that belong to this structure, before any boss is set off. */
    static void run(ServerLevel level, String name, StructureStart start, Out out) {
        switch (name) {
            case "naga_courtyard" -> naga(level, start, out);
            case "hedge_maze" -> hedge(level, start, out);
            case "labyrinth" -> labyrinth(level, start, out);
            default -> { }
        }
    }

    // ---- naga -------------------------------------------------------------------------------------------------------

    private static void naga(ServerLevel level, StructureStart start, Out out) {
        blockStates(level, "structure/naga", "naga_courtyard", out);
        BoundingBox box = start.getBoundingBox();
        BlockPos spawner = find(level, box, "twilightforest:naga_boss_spawner");
        List<BlockPos> chests = new ArrayList<>();
        Map<String, Integer> tables = new TreeMap<>();
        int bad = loot(level, box, chests, tables);
        log("naga_courtyard interior chests=" + chests.size() + " tables=" + tables);
        out.check("naga_courtyard_loot_chests", chests.size() >= 5 && chests.size() <= 8 && bad == 0,
                "tf_chests=" + chests.size() + " (want 5-8) without_tf_loot=" + bad + " tables=" + tables);
        if (spawner == null) {
            out.check("naga_courtyard_loot_reachable", false, "no boss spawner to measure from");
            return;
        }
        // the south gate: the exporter puts the boss spawner at the arena centre, the gate 57 blocks south of it
        Walk w = walk(level, box, spawner.getX(), spawner.getY() + 2, spawner.getZ() + 57);
        reach(w, chests, "naga_courtyard", out);
        dump(level, box, "naga_courtyard", chests);
    }

    // ---- hedge maze -------------------------------------------------------------------------------------------------

    private static void hedge(ServerLevel level, StructureStart start, Out out) {
        if (start.getPieces().size() != 1 || !(start.getPieces().getFirst() instanceof HedgeMazePiece hp)) {
            out.check("hedge_maze_interior", false, "not our piece");
            return;
        }
        HedgeMazeLayout l = hp.layout(level.getSeed());
        BoundingBox box = start.getBoundingBox();
        List<BlockPos> chests = new ArrayList<>();
        Map<String, Integer> tables = new TreeMap<>();
        int bad = loot(level, box, chests, tables);
        int plan = l.count(HedgeMazeLayout.CHEST) + l.count(HedgeMazeLayout.GAZEBO_CHEST);
        log("hedge_maze interior dead_ends=" + l.deadEnds + " nooks=" + l.count(HedgeMazeLayout.NOOK) + " dead_end_chests="
                + l.count(HedgeMazeLayout.CHEST) + " gazebo_chests=" + l.count(HedgeMazeLayout.GAZEBO_CHEST) + " spawners="
                + l.count(HedgeMazeLayout.SPAWNER) + " tables=" + tables);
        out.check("hedge_maze_loot_chests", chests.size() == plan && chests.size() >= 3 && chests.size() <= 12 && bad == 0,
                "tf_chests=" + chests.size() + " plan=" + plan + " (want 3-12) without_tf_loot=" + bad + " tables=" + tables);
        out.check("hedge_maze_nooks_dressed", l.count(HedgeMazeLayout.NOOK) >= l.deadEnds / 3,
                "nooks=" + l.count(HedgeMazeLayout.NOOK) + " dead_ends=" + l.deadEnds);
        BlockPos c = hp.centre();
        int oz = c.getZ() - l.wh;
        Walk w = walk(level, box, c.getX(), c.getY() + 2, oz + l.size - 1);
        reach(w, chests, "hedge_maze", out);
        // the chest counts over many seeds stay in range too
        int lo = Integer.MAX_VALUE;
        int hi = 0;
        long sum = 0;
        for (long seed = 0; seed < 300; seed++) {
            HedgeMazeLayout m = HedgeMazeLayout.of(HedgeMazeLayout.seed(seed * 7919L, (int) seed * 512, (int) -seed * 256), 19);
            int n = m.count(HedgeMazeLayout.CHEST) + m.count(HedgeMazeLayout.GAZEBO_CHEST);
            lo = Math.min(lo, n);
            hi = Math.max(hi, n);
            sum += n;
        }
        out.check("hedge_maze_chest_range", lo >= 3 && hi <= 14, "over 300 plans: min=" + lo + " max=" + hi + " mean=" + (sum / 300.0));
        dump(level, box, "hedge_maze", chests);
    }

    // ---- labyrinth hall ---------------------------------------------------------------------------------------------

    private static void labyrinth(ServerLevel level, StructureStart start, Out out) {
        LabyrinthHallPiece hall = null;
        for (StructurePiece pc : start.getPieces()) {
            if (pc instanceof LabyrinthHallPiece h) {
                hall = h;
            }
        }
        if (hall == null) {
            out.check("labyrinth_hall_interior", false, "no hall");
            return;
        }
        BoundingBox hb = hall.getBoundingBox();
        List<BlockPos> chests = new ArrayList<>();
        Map<String, Integer> tables = new TreeMap<>();
        // the Minoshroom room in the middle is Twilight Forest's own piece and keeps its own chests
        int bad = loot(level, hb, chests, tables,
                (x, z) -> LabyrinthHallPiece.inRing(x - hb.minX(), z - hb.minZ()));
        log("labyrinth hall interior chests=" + chests.size() + " tables=" + tables);
        out.check("labyrinth_hall_loot_chests", chests.size() == 3 && bad == 0,
                "tf_chests_in_hall_ring=" + chests.size() + " (want 3) without_tf_loot=" + bad + " tables=" + tables);
        BoundingBox wide = hb.inflatedBy(1);
        Walk w = walk(level, wide, hb.minX() + 3, hb.minY() + 2, hb.minZ() + 3);
        reach(w, chests, "labyrinth_hall", out);
        dump(level, new BoundingBox(hb.minX() - 1, hb.minY() - 1, hb.minZ() - 1, hb.maxX() + 1, hb.maxY() + 1, hb.maxZ() + 1),
                "labyrinth_hall", chests);
    }

    // ---- shared -----------------------------------------------------------------------------------------------------

    private static BlockPos find(ServerLevel level, BoundingBox box, String id) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                for (int y = box.minY(); y <= box.maxY(); y++) {
                    if (BuiltInRegistries.BLOCK.getKey(level.getBlockState(p.set(x, y, z)).getBlock()).toString().equals(id)) {
                        return p.immutable();
                    }
                }
            }
        }
        return null;
    }

    /** Collects every chest in the box; returns how many lack a Twilight Forest chest block or loot table. */
    private static int loot(ServerLevel level, BoundingBox box, List<BlockPos> chests, Map<String, Integer> tables) {
        return loot(level, box, chests, tables, (x, z) -> true);
    }

    private static int loot(ServerLevel level, BoundingBox box, List<BlockPos> chests, Map<String, Integer> tables,
                            java.util.function.BiPredicate<Integer, Integer> keep) {
        int bad = 0;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                for (int y = box.minY(); y <= box.maxY(); y++) {
                    BlockState st = level.getBlockState(p.set(x, y, z));
                    if (!(st.getBlock() instanceof ChestBlock) || !keep.test(x, z)) {
                        continue;
                    }
                    chests.add(p.immutable());
                    boolean tfBlock = BuiltInRegistries.BLOCK.getKey(st.getBlock()).getNamespace().equals("twilightforest");
                    String table = level.getBlockEntity(p) instanceof RandomizableContainer rc && rc.getLootTable() != null
                            ? rc.getLootTable().identifier().toString() : null;
                    if (!tfBlock || table == null || !table.startsWith("twilightforest:chests/")) {
                        bad++;
                        tables.merge("BAD:" + BuiltInRegistries.BLOCK.getKey(st.getBlock()) + "/" + table, 1, Integer::sum);
                    } else {
                        tables.merge(table.substring("twilightforest:chests/".length()), 1, Integer::sum);
                    }
                }
            }
        }
        return bad;
    }

    /** Every block state in the templates under {@code folder} names a real block and only properties it has. */
    private static void blockStates(ServerLevel level, String folder, String name, Out out) {
        int files = 0;
        int states = 0;
        List<String> bad = new ArrayList<>();
        for (Map.Entry<Identifier, Resource> e : level.getServer().getResourceManager()
                .listResources(folder, id -> id.getNamespace().equals(TwilightReckoning.MOD_ID) && id.getPath().endsWith(".nbt"))
                .entrySet()) {
            files++;
            CompoundTag tag;
            try (java.io.InputStream in = e.getValue().open()) {
                tag = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
            } catch (IOException ex) {
                bad.add(e.getKey() + " unreadable");
                continue;
            }
            ListTag palette = tag.getListOrEmpty("palette");
            for (int i = 0; i < palette.size(); i++) {
                CompoundTag st = palette.getCompoundOrEmpty(i);
                states++;
                String id = st.getStringOr("Name", "");
                Identifier bid = Identifier.tryParse(id);
                Optional<Block> block = bid == null ? Optional.empty() : BuiltInRegistries.BLOCK.getOptional(bid);
                if (block.isEmpty()) {
                    bad.add(id);
                    continue;
                }
                CompoundTag props = st.getCompoundOrEmpty("Properties");
                for (String k : props.keySet()) {
                    Property<?> prop = block.get().getStateDefinition().getProperty(k);
                    String v = props.getStringOr(k, "");
                    if (prop == null || prop.getValue(v).isEmpty()) {
                        bad.add(id + "[" + k + "=" + v + "]");
                    }
                }
            }
        }
        out.check(name + "_block_states_valid", files > 0 && bad.isEmpty(),
                "files=" + files + " states=" + states + " bad=" + bad.stream().distinct().limit(10).toList());
    }

    private static double collisionTop(ServerLevel level, BlockPos p) {
        VoxelShape shape = level.getBlockState(p).getCollisionShape(level, p);
        return shape.isEmpty() ? -1 : shape.max(net.minecraft.core.Direction.Axis.Y);
    }

    private static double feetAt(ServerLevel level, int x, int y, int z) {
        double c = collisionTop(level, new BlockPos(x, y, z));
        double f;
        if (c >= 0 && c <= 0.5) {
            f = y + c;
        } else if (c < 0) {
            double below = collisionTop(level, new BlockPos(x, y - 1, z));
            if (below < 0.99 || below > 1.01) {
                return Double.NaN;
            }
            f = y;
        } else {
            return Double.NaN;
        }
        for (int yy = y + 1; yy <= (int) Math.floor(f + 1.8); yy++) {
            if (collisionTop(level, new BlockPos(x, yy, z)) >= 0) {
                return Double.NaN;
            }
        }
        return f;
    }

    private record Walk(Map<Long, List<Double>> reached, int spots, String start) {}

    /** Walks on foot from near (x, y, z) inside the box: up at most 0.6, down at most 3.5, no jumps. */
    private static Walk walk(ServerLevel level, BoundingBox box, int sx, int sy, int sz) {
        double f0 = Double.NaN;
        for (int y = sy + 2; y >= sy - 4 && Double.isNaN(f0); y--) {
            f0 = feetAt(level, sx, y, sz);
        }
        Map<Long, List<Double>> reached = new HashMap<>();
        if (Double.isNaN(f0)) {
            return new Walk(reached, 0, "no standing spot at " + sx + "," + sy + "," + sz);
        }
        Set<String> seen = new HashSet<>();
        ArrayDeque<double[]> todo = new ArrayDeque<>();
        todo.add(new double[] {sx, sz, f0});
        seen.add(sx + "," + sz + "," + f0);
        while (!todo.isEmpty() && seen.size() < 600_000) {
            double[] c = todo.poll();
            int x = (int) c[0];
            int z = (int) c[1];
            double f = c[2];
            reached.computeIfAbsent(ChunkPos.pack(x, z), k -> new ArrayList<>()).add(f);
            for (int[] d : DIRS) {
                int nx = x + d[0];
                int nz = z + d[1];
                if (nx < box.minX() || nx > box.maxX() || nz < box.minZ() || nz > box.maxZ()) {
                    continue;
                }
                int fy = (int) Math.floor(f);
                for (int y = fy + 1; y >= fy - 4; y--) {
                    double g = feetAt(level, nx, y, nz);
                    if (!Double.isNaN(g) && g >= f - 3.5 && g <= f + 0.6) {
                        if (seen.add(nx + "," + nz + "," + g)) {
                            todo.add(new double[] {nx, nz, g});
                        }
                        break;
                    }
                    if (collisionTop(level, new BlockPos(nx, y, nz)) > 0.5) {
                        break;
                    }
                }
            }
        }
        return new Walk(reached, seen.size(), sx + "," + f0 + "," + sz);
    }

    private static void reach(Walk w, List<BlockPos> chests, String name, Out out) {
        List<BlockPos> missed = new ArrayList<>();
        for (BlockPos cp : chests) {
            boolean near = false;
            for (int[] d : DIRS) {
                near |= w.reached().getOrDefault(ChunkPos.pack(cp.getX() + d[0], cp.getZ() + d[1]), List.of()).stream()
                        .anyMatch(f -> Math.abs(f - cp.getY()) <= 1.0);
            }
            if (!near) {
                missed.add(cp);
            }
        }
        out.check(name + "_loot_reachable", w.spots() > 0 && !chests.isEmpty() && missed.isEmpty(),
                "start=" + w.start() + " standing_spots=" + w.spots() + " chests_next_to_walk=" + (chests.size() - missed.size())
                        + "/" + chests.size() + " missed=" + missed.stream().limit(6).toList());
    }

    /** Writes every non-air block of the box as "x y z id[props]" relative to its corner, chests listed first. */
    private static void dump(ServerLevel level, BoundingBox box, String name, List<BlockPos> chests) {
        Path dir = Path.of("structdump");
        try {
            Files.createDirectories(dir);
            try (Writer wr = Files.newBufferedWriter(dir.resolve(name + ".txt"), StandardCharsets.UTF_8)) {
                wr.write("# box " + box.minX() + " " + box.minY() + " " + box.minZ() + " " + box.maxX() + " " + box.maxY() + " " + box.maxZ() + "\n");
                for (BlockPos c : chests) {
                    wr.write("# chest " + (c.getX() - box.minX()) + " " + (c.getY() - box.minY()) + " " + (c.getZ() - box.minZ()) + "\n");
                }
                BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
                for (int x = box.minX(); x <= box.maxX(); x++) {
                    for (int z = box.minZ(); z <= box.maxZ(); z++) {
                        for (int y = box.minY(); y <= box.maxY(); y++) {
                            BlockState st = level.getBlockState(p.set(x, y, z));
                            if (st.isAir()) {
                                continue;
                            }
                            String s = st.toString();
                            int b = s.indexOf('{');
                            int e = s.indexOf('}');
                            String id = b >= 0 && e > b ? s.substring(b + 1, e) : s;
                            int q = s.indexOf('[');
                            wr.write((x - box.minX()) + " " + (y - box.minY()) + " " + (z - box.minZ()) + " " + id
                                    + (q >= 0 ? s.substring(q) : "") + "\n");
                        }
                    }
                }
            }
            log(name + " block dump written to " + dir.toAbsolutePath().resolve(name + ".txt"));
        } catch (IOException ex) {
            log(name + " block dump failed " + ex);
        }
    }
}
