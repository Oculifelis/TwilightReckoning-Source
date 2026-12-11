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
 * Headless check that the revamped boss structures, the Hedge Maze and the Final Castle generate in normal Twilight Forest
 * chunks, that the structure palettes load and mix as their files say, and that each boss spawner sets off its boss. Only
 * registered with TR_SELFTEST=structgen. Logs "STRUCTGEN" lines. Each structure is found the way /locate finds it, every
 * chunk its start covers is brought to full status a few per tick, then the real blocks inside it are counted.
 */
public final class StructGenSelfTest {
    private static final ResourceKey<Level> TF = ResourceKey.create(Registries.DIMENSION,
            Identifier.fromNamespaceAndPath("twilightforest", "twilight_forest"));
    private static final int CHUNKS_PER_TICK = 6;

    /** A structure to find; {@code palette} non-null means a revamped one, whose role blocks are counted as built. */
    private record Target(String ns, String name, Predicate<String> built, int minBuilt, String palette, String spawner) {
        Target(String name, Predicate<String> built, int minBuilt) {
            this("twilightforest", name, built, minBuilt, null, null);
        }

        static Target revamp(String ns, String name, String palette, int minBuilt, String spawner) {
            return new Target(ns, name, null, minBuilt, palette, spawner);
        }

        Predicate<String> test() {
            if (built != null) {
                return built;
            }
            java.util.Set<String> ids = PaletteManager.blocks(palette);
            return ids::contains;
        }
    }

    private static final List<Target> TARGETS = List.of(
            Target.revamp("twilightforest", "naga_courtyard", "naga", 1500, "twilightforest:naga_boss_spawner"),
            Target.revamp("twilightforest", "lich_tower", "lich", 1500, "twilightforest:lich_boss_spawner"),
            Target.revamp("twilightforest", "hydra_lair", "hydra", 1500, "twilightforest:hydra_boss_spawner"),
            Target.revamp("twilightforest", "knight_stronghold", "stronghold", 3000, "twilightforest:knight_phantom_boss_spawner"),
            Target.revamp("twilightforest", "dark_tower", "darktower", 3000, "twilightforest:ur_ghast_boss_spawner"),
            Target.revamp("twilightforest", "yeti_cave", "yeti", 1000, "twilightforest:alpha_yeti_boss_spawner"),
            Target.revamp("twilightforest", "aurora_palace", "aurora", 1500, "twilightforest:snow_queen_boss_spawner"),
            Target.revamp(TwilightReckoning.MOD_ID, "thorn_arena", "thorn", 3000, null),
            Target.revamp(TwilightReckoning.MOD_ID, "sunken_bog_ruin", "bog", 1500, null),
            new Target("hedge_maze", id -> id.equals("twilightforest:hedge"), 4000),
            new Target("labyrinth", id -> id.contains("mazestone"), 20000),
            new Target("final_castle", id -> id.startsWith("twilightforest:castle"), 5000));

    private static int tick;
    private static int rest;
    private static boolean done;
    private static int index;
    private static Structure structure;
    private static StructureStart start;
    private static final Deque<ChunkPos> queue = new ArrayDeque<>();
    private static boolean paletteChecked;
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
        if (tick == 1 && server instanceof net.minecraft.server.dedicated.DedicatedServer ds && ds.pauseWhenEmptySeconds() > 0) {
            // A fresh server.properties pauses an empty server after 60 s, which would stop this test half way.
            ds.setPauseWhenEmptySeconds(0);
        }
        if (tick < 40) {
            return;
        }
        if (rest > 0) {
            rest--;
            return;
        }
        ServerLevel level = server.getLevel(TF);
        long t0 = System.nanoTime();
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
        // Loading whole structures on the server thread runs far over the 50 ms tick. Empty ticks after each heavy one
        // let the server's tick clock catch up, so a long run is not read by the watchdog as one stuck tick.
        rest = (int) Math.min(200, (System.nanoTime() - t0) / 50_000_000L);
    }

    private static void step(ServerLevel level, MinecraftServer server) {
        if (!paletteChecked) {
            paletteChecked = true;
            checkPalettes(level);
            return;
        }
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
                .get(ResourceKey.create(Registries.STRUCTURE, Identifier.fromNamespaceAndPath(target.ns(), target.name())))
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
        Predicate<String> builtTest = target.test();
        BoundingBox box = start.getBoundingBox();
        Map<String, Integer> counts = new HashMap<>();
        int built = 0;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                for (int y = box.minY(); y <= box.maxY(); y++) {
                    p.set(x, y, z);
                    String id = BuiltInRegistries.BLOCK.getKey(level.getBlockState(p).getBlock()).toString();
                    if (builtTest.test(id)) {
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
            checkLichBlockStates(level);
            checkLichWalk(level); // before checkRevamp, which takes the boss spawner away when it sets the boss off
        }
        InteriorChecksA.run(level, target.name(), start, StructGenSelfTest::check); // before checkRevamp sets the boss off
        if (GroupBInteriorCheck.covers(target.name())) {
            GroupBInteriorCheck.run(level, start, target.name(), StructGenSelfTest::check); // before checkRevamp sets the boss off
        }
        if (List.of("yeti_cave", "aurora_palace", "sunken_bog_ruin").contains(target.name())) {
            InteriorChecksC.run(level, start, target.name(), target.palette(), StructGenSelfTest::check, StructGenSelfTest::log);
        }
        if (target.palette() != null) {
            checkRevamp(level, target, counts);
        }
        if (target.name().equals("hedge_maze")) {
            checkHedge(level);
        }
        if (target.name().equals("labyrinth")) {
            checkLabyrinth(level);
        }
        if (target.name().equals("lich_tower")) {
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
                        if (builtTest.test(BuiltInRegistries.BLOCK.getKey(level.getBlockState(p).getBlock()).toString())) {
                            crown = p.immutable();
                        }
                    }
                }
            }
            check("lich_tower_stands_tall", crown != null && crown.getY() - box.minY() > 40,
                    "highest tower block=" + crown + " box minY=" + box.minY());
        }
    }

    // ---- palettes ---------------------------------------------------------------------------------------------------

    private static void checkPalettes(ServerLevel level) {
        java.util.Set<String> need = new java.util.TreeSet<>();
        BlueprintLayouts.VARIANTS.keySet().forEach(k -> need.add(BlueprintPiece.palette(k)));
        check("palettes_loaded", PaletteManager.names().containsAll(need), "need=" + need + " loaded=" + PaletteManager.names());
        // stronghold walls mix underbrick 7 : mossy 2 : cracked 1
        net.minecraft.world.level.block.Block under = BuiltInRegistries.BLOCK.getValue(Identifier.parse("twilightforest:underbrick"));
        Map<String, Integer> mix = new java.util.TreeMap<>();
        for (int i = 0; i < 4000; i++) {
            BlockPos at = new BlockPos(i * 7 % 101, i / 37, i * 13 % 89);
            mix.merge(BuiltInRegistries.BLOCK.getKey(PaletteManager.swap("stronghold", under.defaultBlockState(), at).getBlock()).toString(), 1, Integer::sum);
        }
        int plain = mix.getOrDefault("twilightforest:underbrick", 0);
        check("palette_weighted_mix", plain > 2400 && plain < 3200 && mix.getOrDefault("twilightforest:mossy_underbrick", 0) > 400
                && mix.getOrDefault("twilightforest:cracked_underbrick", 0) > 150, "mix=" + mix);
        BlockPos fixed = new BlockPos(12, 64, -40);
        check("palette_same_at_same_spot", PaletteManager.swap("stronghold", under.defaultBlockState(), fixed)
                == PaletteManager.swap("stronghold", under.defaultBlockState(), fixed), "at=" + fixed);
        // stairs keep their facing and half when the role swaps them
        String shapeResult = "no swapped stairs in any palette";
        boolean shapeOk = false;
        outer:
        for (String name : PaletteManager.names()) {
            for (var e : PaletteManager.table(name).entrySet()) {
                var from = e.getKey().defaultBlockState();
                if (!(e.getKey() instanceof net.minecraft.world.level.block.StairBlock)) {
                    continue;
                }
                from = from.setValue(net.minecraft.world.level.block.StairBlock.FACING, net.minecraft.core.Direction.EAST)
                        .setValue(net.minecraft.world.level.block.StairBlock.HALF, net.minecraft.world.level.block.state.properties.Half.TOP);
                for (int i = 0; i < 200; i++) {
                    var to = PaletteManager.swap(name, from, new BlockPos(i, 70, i * 3));
                    if (to.getBlock() != from.getBlock()) {
                        shapeOk = to.getBlock() instanceof net.minecraft.world.level.block.StairBlock
                                && to.getValue(net.minecraft.world.level.block.StairBlock.FACING) == net.minecraft.core.Direction.EAST
                                && to.getValue(net.minecraft.world.level.block.StairBlock.HALF) == net.minecraft.world.level.block.state.properties.Half.TOP;
                        shapeResult = name + ": " + from + " -> " + to;
                        break outer;
                    }
                }
            }
        }
        check("palette_stairs_keep_state", shapeOk, shapeResult);
        // a block that needs a missing mod is left out, and the default stays
        com.google.gson.JsonObject role = com.google.gson.JsonParser.parseString(
                "{\"default\":\"minecraft:stone\",\"blocks\":[{\"block\":\"minecraft:granite\",\"requires_mod\":\"no_such_mod_here\"}]}")
                .getAsJsonObject();
        boolean skipped = PaletteManager.build("t", Map.of("r", role)).isEmpty();
        role.getAsJsonArray("blocks").get(0).getAsJsonObject().addProperty("requires_mod", "minecraft");
        boolean kept = PaletteManager.build("t", Map.of("r", role)).containsKey(net.minecraft.world.level.block.Blocks.STONE);
        check("palette_requires_mod", skipped && kept, "skipped_missing=" + skipped + " kept_present=" + kept);
        checkHedgePlans();
    }

    // ---- hedge maze -------------------------------------------------------------------------------------------------

    /** Every maze plan over many seeds and sizes reaches every open cell, every gate and the altar from the south gate. */
    private static void checkHedgePlans() {
        int plans = 0;
        int bad = 0;
        int noLoot = 0;
        String firstBad = null;
        for (int cells : new int[] {7, 13, 19, 25}) {
            for (long seed = 0; seed < (cells == 19 ? 2000 : 300); seed++) {
                HedgeMazeLayout l = HedgeMazeLayout.of(HedgeMazeLayout.seed(seed * 7919L, (int) seed * 512, (int) -seed * 256), cells);
                plans++;
                String why = l.passability();
                if (why != null) {
                    bad++;
                    if (firstBad == null) {
                        firstBad = "cells=" + cells + " seed=" + seed + " " + why;
                    }
                }
                if (l.count(HedgeMazeLayout.CHEST) == 0) {
                    noLoot++;
                }
            }
        }
        check("hedge_plans_passable", bad == 0, "plans=" + plans + " bad=" + bad + " first=" + firstBad);
        check("hedge_plans_have_chests", noLoot == 0, "plans=" + plans + " without_chest=" + noLoot);
        HedgeMazeLayout a = HedgeMazeLayout.of(HedgeMazeLayout.seed(1L, 0, 0), 19);
        HedgeMazeLayout b = HedgeMazeLayout.of(HedgeMazeLayout.seed(1L, 0, 0), 19);
        HedgeMazeLayout c = HedgeMazeLayout.of(HedgeMazeLayout.seed(1L, 4096, 0), 19);
        boolean same = true;
        boolean differs = false;
        for (int i = 0; i < a.size; i++) {
            for (int k = 0; k < a.size; k++) {
                same &= a.at(i, k) == b.at(i, k);
                differs |= a.at(i, k) != c.at(i, k);
            }
        }
        check("hedge_plans_seeded", same && differs, "same_seed_same=" + same + " other_place_differs=" + differs);
    }

    private static boolean solid(ServerLevel level, BlockPos pos) {
        return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    private static boolean standable(ServerLevel level, BlockPos feet) {
        return solid(level, feet.below()) && !solid(level, feet) && !solid(level, feet.above());
    }

    /** Walks the built maze block by block from outside the south gate and checks every open cell of the plan is reached. */
    private static void checkHedge(ServerLevel level) {
        boolean ours = structure.type() == TRStructures.HEDGE_MAZE.get();
        boolean piece = start.getPieces().size() == 1 && start.getPieces().getFirst() instanceof HedgeMazePiece;
        check("hedge_maze_is_revamp", ours && piece, "type_ours=" + ours + " pieces=" + start.getPieces());
        if (!piece) {
            return;
        }
        HedgeMazePiece hp = (HedgeMazePiece) start.getPieces().getFirst();
        HedgeMazeLayout l = hp.layout(level.getSeed());
        BlockPos c = hp.centre();
        int g = c.getY();
        int ox = c.getX() - l.wh;
        int oz = c.getZ() - l.wh;
        // ground just outside the south gate, then search a little up and down for a standing spot
        BlockPos startFeet = null;
        for (int dy = 1; dy >= -2 && startFeet == null; dy--) {
            BlockPos f = new BlockPos(c.getX(), g + dy, oz + l.size - 1);
            if (standable(level, f)) {
                startFeet = f;
            }
        }
        if (startFeet == null) {
            check("hedge_maze_walkable", false, "no standing spot at the south gate " + new BlockPos(c.getX(), g, oz + l.size - 1));
            return;
        }
        java.util.Set<Long> seen = new java.util.HashSet<>();
        boolean[] column = new boolean[l.size * l.size];
        ArrayDeque<BlockPos> q = new ArrayDeque<>();
        q.add(startFeet);
        seen.add(startFeet.asLong());
        while (!q.isEmpty()) {
            BlockPos f = q.poll();
            int i = f.getX() - ox;
            int k = f.getZ() - oz;
            if (i < 0 || k < 0 || i >= l.size || k >= l.size) {
                continue;
            }
            column[i * l.size + k] = true;
            for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                for (int dy = 1; dy >= -3; dy--) {
                    BlockPos n = f.relative(d).above(dy);
                    if (dy == 1 && solid(level, f.above(2))) {
                        continue;
                    }
                    if (standable(level, n)) {
                        if (seen.add(n.asLong())) {
                            q.add(n);
                        }
                        break;
                    }
                }
            }
        }
        int open = 0;
        int missed = 0;
        List<String> sample = new ArrayList<>();
        for (int i = 0; i < l.size; i++) {
            for (int k = 0; k < l.size; k++) {
                byte code = l.at(i, k);
                if (!HedgeMazeLayout.walkable(code)) {
                    continue;
                }
                open++;
                if (!column[i * l.size + k]) {
                    missed++;
                    if (sample.size() < 8) {
                        sample.add("(" + (ox + i) + "," + (oz + k) + ") code=" + code);
                    }
                }
            }
        }
        // a few open cells may hold a lantern post or dropped block; the plan check covers the layout itself
        check("hedge_maze_walkable", missed <= open / 200, "open=" + open + " missed=" + missed + " sample=" + sample);
        int chests = 0;
        int spawners = 0;
        int lanterns = 0;
        BoundingBox box = start.getBoundingBox();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                for (int y = box.minY(); y <= box.maxY(); y++) {
                    var st = level.getBlockState(p.set(x, y, z));
                    if (st.getBlock() instanceof net.minecraft.world.level.block.ChestBlock) {
                        chests++;
                    } else if (st.is(net.minecraft.world.level.block.Blocks.SPAWNER)) {
                        spawners++;
                    } else if (st.is(net.minecraft.world.level.block.Blocks.JACK_O_LANTERN)) {
                        lanterns++;
                    }
                }
            }
        }
        int planChests = l.count(HedgeMazeLayout.CHEST) + l.count(HedgeMazeLayout.GAZEBO_CHEST);
        check("hedge_maze_loot_and_spawners", chests == planChests && spawners == l.count(HedgeMazeLayout.SPAWNER)
                && chests > 0, "chests=" + chests + "/" + planChests + " spawners=" + spawners + "/"
                + l.count(HedgeMazeLayout.SPAWNER) + " lanterns=" + lanterns);
    }

    // ---- labyrinth --------------------------------------------------------------------------------------------------

    /** Both floors are the larger maze, the lower one has the boss hall, and the hall opens to the Minoshroom room and the maze. */
    private static void checkLabyrinth(ServerLevel level) {
        boolean ours = structure.type() == TRStructures.LABYRINTH.get();
        List<LabyrinthMaze> floors = new ArrayList<>();
        LabyrinthHallPiece hall = null;
        int vanillaFloors = 0;
        int bossRooms = 0;
        for (StructurePiece pc : start.getPieces()) {
            if (pc instanceof LabyrinthMaze m) {
                floors.add(m);
            } else if (pc instanceof twilightforest.world.components.structures.minotaurmaze.MinotaurMazeComponent) {
                vanillaFloors++;
            } else if (pc instanceof LabyrinthHallPiece h) {
                hall = h;
            } else if (pc instanceof twilightforest.world.components.structures.minotaurmaze.MazeRoomBossComponent) {
                bossRooms++;
            }
        }
        int width = floors.isEmpty() ? 0 : floors.getFirst().getBoundingBox().getXSpan();
        check("labyrinth_is_revamp", ours && floors.size() == 2 && vanillaFloors == 0 && hall != null && bossRooms == 1
                        && width > 22 * 5 + 2,
                "type_ours=" + ours + " floors=" + floors.size() + " old_floors=" + vanillaFloors + " hall=" + (hall != null)
                        + " boss_rooms=" + bossRooms + " floor_width=" + width + " pieces=" + start.getPieces().size());
        if (hall == null) {
            return;
        }
        BoundingBox hb = hall.getBoundingBox();
        int y = hb.minY() + 1;
        int span = LabyrinthHallPiece.SPAN;
        int ring = 0;
        int open = 0;
        for (int i = 0; i < span; i++) {
            for (int k = 0; k < span; k++) {
                if (LabyrinthHallPiece.inRing(i, k)) {
                    ring++;
                    if (!solid(level, new BlockPos(hb.minX() + i, y, hb.minZ() + k))
                            && !solid(level, new BlockPos(hb.minX() + i, y + 1, hb.minZ() + k))) {
                        open++;
                    }
                }
            }
        }
        // flood the hall floor from a ring corner: it must reach the Minoshroom room and a doorway out to the maze
        java.util.Set<Long> seen = new java.util.HashSet<>();
        ArrayDeque<BlockPos> q = new ArrayDeque<>();
        BlockPos first = new BlockPos(hb.minX() + 3, y, hb.minZ() + 3);
        q.add(first);
        seen.add(first.asLong());
        boolean reachedRoom = false;
        boolean reachedMaze = false;
        while (!q.isEmpty()) {
            BlockPos f = q.poll();
            int i = f.getX() - hb.minX();
            int k = f.getZ() - hb.minZ();
            if (i < 0 || k < 0 || i >= span || k >= span) {
                reachedMaze = true;
                continue;
            }
            if (i > LabyrinthHallPiece.INNER_MIN + 1 && i < LabyrinthHallPiece.INNER_MAX - 1
                    && k > LabyrinthHallPiece.INNER_MIN + 1 && k < LabyrinthHallPiece.INNER_MAX - 1) {
                reachedRoom = true;
            }
            for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                BlockPos n = f.relative(d);
                if (!solid(level, n) && !solid(level, n.above()) && seen.add(n.asLong())) {
                    q.add(n);
                }
            }
        }
        check("labyrinth_boss_hall", open >= ring * 85 / 100 && reachedRoom && reachedMaze,
                "ring=" + ring + " open=" + open + " reaches_boss_room=" + reachedRoom + " reaches_maze=" + reachedMaze + " hall=" + hb);
        int spawners = 0;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = hb.minX(); x <= hb.maxX(); x++) {
            for (int z = hb.minZ(); z <= hb.maxZ(); z++) {
                for (int yy = hb.minY(); yy <= hb.maxY(); yy++) {
                    if (BuiltInRegistries.BLOCK.getKey(level.getBlockState(p.set(x, yy, z)).getBlock()).getPath().contains("minoshroom")) {
                        spawners++;
                    }
                }
            }
        }
        check("labyrinth_boss_spawner", spawners == 1, "minoshroom_spawners_in_hall=" + spawners);
    }

    // ---- revamped structures ----------------------------------------------------------------------------------------

    private static void checkRevamp(ServerLevel level, Target target, Map<String, Integer> counts) {
        String n = target.name();
        boolean ours = structure.type() == TRStructures.BLUEPRINT.get();
        long tiles = start.getPieces().stream().filter(pc -> pc instanceof BlueprintPiece).count();
        String variant = start.getPieces().isEmpty() || !(start.getPieces().getFirst() instanceof BlueprintPiece bp) ? "?"
                : bp.name().substring(0, bp.name().lastIndexOf('/'));
        int expected = BlueprintLayouts.VARIANTS.getOrDefault(variant, List.of()).size();
        check(n + "_is_revamp", ours && tiles == start.getPieces().size() && tiles == expected,
                "type_ours=" + ours + " variant=" + variant + " tiles=" + tiles + "/" + start.getPieces().size() + " expected=" + expected);
        BoundingBox box = start.getBoundingBox();
        List<BlockPos> spawners = new ArrayList<>();
        int chests = 0;
        int shields = 0;
        int pedestals = 0;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                for (int y = box.minY(); y <= box.maxY(); y++) {
                    p.set(x, y, z);
                    String id = BuiltInRegistries.BLOCK.getKey(level.getBlockState(p).getBlock()).toString();
                    if (id.equals(target.spawner())) {
                        spawners.add(p.immutable());
                    } else if (id.equals("minecraft:chest")) {
                        chests++;
                    } else if (id.equals("twilightforest:stronghold_shield")) {
                        shields++;
                    } else if (id.equals("twilightforest:trophy_pedestal")) {
                        pedestals++;
                    }
                }
            }
        }
        log(n + " chests=" + chests + " shields=" + shields + " pedestals=" + pedestals);
        if (n.equals("knight_stronghold")) {
            check(n + "_pedestal_and_shields", pedestals == 1 && shields > 500, "pedestals=" + pedestals + " shields=" + shields);
            check(n + "_wall_palette_mixed", counts.getOrDefault("twilightforest:mossy_underbrick", 0) > 50
                    && counts.getOrDefault("twilightforest:cracked_underbrick", 0) > 20, "counts=" + counts);
        }
        if (target.spawner() == null) {
            return;
        }
        check(n + "_one_boss_spawner", spawners.size() == 1, "spawners=" + spawners);
        if (spawners.size() != 1) {
            return;
        }
        spawnBoss(level, n, spawners.getFirst());
    }

    // ---- lich tower interior -----------------------------------------------------------------------------------------

    /** Collision top of a block in its cell: -1 when it can be walked through, else the shape's highest point. */
    private static double collisionTop(ServerLevel level, BlockPos p) {
        net.minecraft.world.phys.shapes.VoxelShape shape = level.getBlockState(p).getCollisionShape(level, p);
        return shape.isEmpty() ? -1 : shape.max(net.minecraft.core.Direction.Axis.Y);
    }

    /** Feet height of a player standing in cell (x, y, z), or NaN if a player can't stand there. */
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

    /**
     * Walks the Lich Tower the way a player would, from just outside the front door: steps up at most 0.6 (a slab), drops
     * at most 3.5, never jumps. Every storey, every side room and the boss room (LichWalkPlan, written by the exporter)
     * must be reached. Also counts the loot chests and barrels, how many of them the walk passes, and the mob spawners.
     */
    /** Every block state in the Lich Tower templates names a real block and only properties and values that block has. */
    private static void checkLichBlockStates(ServerLevel level) {
        int files = 0;
        int states = 0;
        List<String> bad = new ArrayList<>();
        for (Map.Entry<Identifier, net.minecraft.server.packs.resources.Resource> e : level.getServer().getResourceManager()
                .listResources("structure/lich", id -> id.getNamespace().equals(TwilightReckoning.MOD_ID)
                        && id.getPath().endsWith(".nbt")).entrySet()) {
            files++;
            net.minecraft.nbt.CompoundTag tag;
            try (java.io.InputStream in = e.getValue().open()) {
                tag = net.minecraft.nbt.NbtIo.readCompressed(in, net.minecraft.nbt.NbtAccounter.unlimitedHeap());
            } catch (java.io.IOException ex) {
                bad.add(e.getKey() + " unreadable");
                continue;
            }
            net.minecraft.nbt.ListTag palette = tag.getListOrEmpty("palette");
            for (int i = 0; i < palette.size(); i++) {
                net.minecraft.nbt.CompoundTag st = palette.getCompoundOrEmpty(i);
                states++;
                String name = st.getStringOr("Name", "");
                Identifier bid = Identifier.tryParse(name);
                java.util.Optional<net.minecraft.world.level.block.Block> block = bid == null ? java.util.Optional.empty()
                        : BuiltInRegistries.BLOCK.getOptional(bid);
                if (block.isEmpty()) {
                    bad.add(name);
                    continue;
                }
                net.minecraft.nbt.CompoundTag props = st.getCompoundOrEmpty("Properties");
                for (String k : props.keySet()) {
                    net.minecraft.world.level.block.state.properties.Property<?> prop = block.get().getStateDefinition().getProperty(k);
                    String v = props.getStringOr(k, "");
                    if (prop == null || prop.getValue(v).isEmpty()) {
                        bad.add(name + "[" + k + "=" + v + "]");
                    }
                }
            }
        }
        check("lich_tower_block_states_valid", files > 0 && bad.isEmpty(),
                "files=" + files + " states=" + states + " bad=" + bad.stream().distinct().limit(10).toList());
    }

    private static void checkLichWalk(ServerLevel level) {
        BoundingBox box = start.getBoundingBox();
        String variant = start.getPieces().isEmpty() || !(start.getPieces().getFirst() instanceof BlueprintPiece bp) ? "?"
                : bp.name().substring(0, bp.name().lastIndexOf('/'));
        List<LichWalkPlan.Point> plan = LichWalkPlan.POINTS.get(variant);
        BlockPos boss = null;
        int chests = 0;
        int barrels = 0;
        int lootContainers = 0;
        int spawners = 0;
        int spawnersWithMob = 0;
        List<BlockPos> containers = new ArrayList<>();
        java.util.Set<String> mobs = new java.util.TreeSet<>();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                for (int y = box.minY(); y <= box.maxY(); y++) {
                    p.set(x, y, z);
                    net.minecraft.world.level.block.Block block = level.getBlockState(p).getBlock();
                    String id = block instanceof net.minecraft.world.level.block.ChestBlock ? "chest"
                            : BuiltInRegistries.BLOCK.getKey(block).toString();
                    switch (id) {
                        case "twilightforest:lich_boss_spawner" -> boss = p.immutable();
                        case "chest", "minecraft:barrel" -> {
                            if (id.equals("chest")) {
                                chests++;
                            } else {
                                barrels++;
                            }
                            if (level.getBlockEntity(p) instanceof net.minecraft.world.RandomizableContainer rc
                                    && rc.getLootTable() != null
                                    && String.valueOf(rc.getLootTable()).contains("twilightforest:chests/")) {
                                lootContainers++;
                                containers.add(p.immutable());
                            }
                        }
                        case "minecraft:spawner" -> {
                            spawners++;
                            if (level.getBlockEntity(p) instanceof net.minecraft.world.level.block.entity.SpawnerBlockEntity sbe) {
                                net.minecraft.world.entity.Entity e = sbe.getSpawner().getOrCreateDisplayEntity(level, p);
                                if (e != null) {
                                    spawnersWithMob++;
                                    mobs.add(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath());
                                }
                            }
                        }
                        default -> { }
                    }
                }
            }
        }
        log("lich_tower interior variant=" + variant + " chests=" + chests + " barrels=" + barrels + " loot=" + lootContainers
                + " spawners=" + spawners + " mobs=" + mobs);
        // every chest and barrel holds Twilight Forest loot, 30 to 45 of them a tower
        check("lich_tower_loot_containers", lootContainers >= 30 && lootContainers <= 45 && lootContainers == chests + barrels,
                "chests=" + chests + " barrels=" + barrels + " with_tf_loot_table=" + lootContainers);
        check("lich_tower_mob_spawners", spawners >= 3 && spawnersWithMob == spawners,
                "spawners=" + spawners + " with_mob=" + spawnersWithMob + " mobs=" + mobs);
        if (plan == null || boss == null) {
            check("lich_tower_walk_reaches_all", false, "variant=" + variant + " plan=" + (plan != null) + " boss_spawner=" + boss);
            return;
        }
        LichWalkPlan.Point s0 = plan.getFirst();
        int sx = boss.getX() + s0.dx();
        int sz = boss.getZ() + s0.dz();
        double f0 = Double.NaN;
        for (int y = boss.getY() + s0.dy() + 2; y >= boss.getY() + s0.dy() - 3 && Double.isNaN(f0); y--) {
            f0 = feetAt(level, sx, y, sz);
        }
        if (Double.isNaN(f0)) {
            check("lich_tower_walk_reaches_all", false, "no standing spot at the door " + sx + "," + (boss.getY() + s0.dy()) + "," + sz);
            return;
        }
        Map<Long, List<Double>> reached = new HashMap<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        Deque<double[]> todo = new ArrayDeque<>();
        todo.add(new double[] {sx, sz, f0});
        seen.add(sx + "," + sz + "," + f0);
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!todo.isEmpty() && seen.size() < 400_000) {
            double[] c = todo.poll();
            int x = (int) c[0];
            int z = (int) c[1];
            double f = c[2];
            reached.computeIfAbsent(ChunkPos.pack(x, z), k -> new ArrayList<>()).add(f);
            for (int[] d : dirs) {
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
                    double t = collisionTop(level, new BlockPos(nx, y, nz));
                    if (t > 0.5) {
                        break;
                    }
                }
            }
        }
        List<String> missed = new ArrayList<>();
        for (LichWalkPlan.Point pt : plan) {
            int x = boss.getX() + pt.dx();
            int y = boss.getY() + pt.dy();
            int z = boss.getZ() + pt.dz();
            boolean hit = reached.getOrDefault(ChunkPos.pack(x, z), List.of()).stream().anyMatch(f -> Math.abs(f - y) <= 0.6);
            if (!hit) {
                missed.add(pt.name());
            }
        }
        int reachable = 0;
        List<String> stuck = new ArrayList<>();
        for (BlockPos cp : containers) {
            boolean near = false;
            for (int[] d : dirs) {
                near |= reached.getOrDefault(ChunkPos.pack(cp.getX() + d[0], cp.getZ() + d[1]), List.of()).stream()
                        .anyMatch(f -> Math.abs(f - cp.getY()) <= 1.0);
            }
            if (near) {
                reachable++;
            } else {
                stuck.add((cp.getX() - boss.getX()) + "," + (cp.getY() - boss.getY()) + "," + (cp.getZ() - boss.getZ()));
            }
        }
        check("lich_tower_walk_reaches_all", missed.isEmpty(), "variant=" + variant + " points=" + plan.size() + " missed="
                + missed + " standing_spots=" + seen.size());
        check("lich_tower_loot_reachable", reachable == containers.size(),
                "loot containers next to the walk=" + reachable + "/" + containers.size() + " unreachable(from boss)=" + stuck);
        // forest trees must not grow inside the tower: a canopy tree in the yard once filled a hanging room with leaves
        int treeBlocks = 0;
        BlockPos firstTree = null;
        for (int x = boss.getX() - 32; x <= boss.getX() + 32; x++) {
            for (int z = boss.getZ() - 32; z <= boss.getZ() + 32; z++) {
                for (int y = box.minY(); y <= box.maxY(); y++) {
                    p.set(x, y, z);
                    net.minecraft.world.level.block.state.BlockState st = level.getBlockState(p);
                    if (st.hasProperty(net.minecraft.world.level.block.LeavesBlock.PERSISTENT)
                            && !st.getValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT)) {
                        treeBlocks++;
                        if (firstTree == null) {
                            firstTree = p.immutable();
                        }
                    }
                }
            }
        }
        check("lich_tower_no_trees_inside", treeBlocks == 0, "natural leaves within 32 of the boss spawner=" + treeBlocks
                + (firstTree == null ? "" : " first=" + firstTree));
    }

    private static volatile List<net.minecraft.world.entity.Entity> JOINED;
    private static boolean listening;

    private static void listenForJoins() {
        if (listening) {
            return;
        }
        listening = true;
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST,
                net.neoforged.neoforge.event.entity.EntityJoinLevelEvent.class, e -> {
                    List<net.minecraft.world.entity.Entity> list = JOINED;
                    if (list != null && !e.isCanceled()) {
                        list.add(e.getEntity());
                    }
                });
    }

    /** Runs the spawner's own spawn the way a nearby player would set it off, then removes the boss again. */
    private static void spawnBoss(ServerLevel level, String n, BlockPos at) {
        var be = level.getBlockEntity(at);
        try {
            java.lang.reflect.Method spawn = null;
            java.lang.reflect.Field type = null;
            for (Class<?> c = be == null ? null : be.getClass(); c != null; c = c.getSuperclass()) {
                for (java.lang.reflect.Method m : c.getDeclaredMethods()) {
                    if (spawn == null && m.getName().equals("spawnMyBoss") && m.getParameterCount() == 1) {
                        spawn = m;
                    }
                }
                for (java.lang.reflect.Field f : c.getDeclaredFields()) {
                    if (type == null && f.getName().equals("entityType")) {
                        type = f;
                    }
                }
            }
            if (spawn == null || type == null) {
                check(n + "_boss_spawns", false, "block entity " + be + " is not a boss spawner");
                return;
            }
            spawn.setAccessible(true);
            type.setAccessible(true);
            net.minecraft.world.entity.EntityType<?> bossType = (net.minecraft.world.entity.EntityType<?>) type.get(be);
            // the test chunks are built but not entity-loaded, so the boss is caught as it joins the level
            listenForJoins();
            List<net.minecraft.world.entity.Entity> joined = new ArrayList<>();
            JOINED = joined;
            boolean added;
            try {
                added = (Boolean) spawn.invoke(be, level);
            } finally {
                JOINED = null;
            }
            // the spawner block removes itself once its boss is out, as Twilight Forest's spawner tick does
            level.removeBlock(at, false);
            net.minecraft.world.phys.AABB near = new net.minecraft.world.phys.AABB(at).inflate(8);
            List<net.minecraft.world.entity.Entity> found = joined.stream().filter(e -> !e.isRemoved()
                    && near.contains(e.position())
                    && (e.getType() == bossType || BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace().equals(TwilightReckoning.MOD_ID)))
                    .toList();
            check(n + "_boss_spawns", added && !found.isEmpty(), "type=" + net.minecraft.world.entity.EntityType.getKey(bossType)
                    + " added=" + added + " found=" + found.size() + " at=" + at);
            // blocks inside the boss's body; a carpet or other low block at its feet is stepped onto, not stuck in
            List<String> blocking = new ArrayList<>();
            int blocked = 0;
            for (net.minecraft.world.entity.Entity e : found) {
                net.minecraft.world.phys.AABB b = e.getBoundingBox().deflate(1.0E-4);
                int feet = net.minecraft.util.Mth.floor(b.minY);
                for (BlockPos bp : BlockPos.betweenClosed(net.minecraft.util.Mth.floor(b.minX), feet,
                        net.minecraft.util.Mth.floor(b.minZ), net.minecraft.util.Mth.floor(b.maxX), net.minecraft.util.Mth.floor(b.maxY),
                        net.minecraft.util.Mth.floor(b.maxZ))) {
                    var shape = level.getBlockState(bp).getCollisionShape(level, bp);
                    if (shape.isEmpty() || (bp.getY() == feet && shape.max(net.minecraft.core.Direction.Axis.Y) <= 0.5)) {
                        continue;
                    }
                    blocked++;
                    if (blocking.size() < 6) {
                        blocking.add(bp.toShortString() + "=" + BuiltInRegistries.BLOCK.getKey(level.getBlockState(bp).getBlock()).getPath());
                    }
                }
            }
            boolean fits = !found.isEmpty() && blocked == 0;
            check(n + "_boss_has_room", fits, "boss boxes=" + found.stream().map(e -> e.getBoundingBox().toString()).toList()
                    + " blocked=" + blocked + " sample=" + blocking);
            found.forEach(net.minecraft.world.entity.Entity::discard);
        } catch (ReflectiveOperationException | RuntimeException e) {
            check(n + "_boss_spawns", false, "exception " + e);
        }
    }

    private static void finish(MinecraftServer server) {
        done = true;
        log("END passes=" + passes + " fails=" + fails);
        server.halt(false);
    }
}
