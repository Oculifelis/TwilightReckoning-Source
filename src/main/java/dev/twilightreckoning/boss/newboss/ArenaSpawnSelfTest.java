package dev.twilightreckoning.boss.newboss;

import dev.twilightreckoning.TwilightReckoning;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Headless check that a new boss comes to the arena structure this mod adds for it. Registered as an object, one per
 * boss, from {@link NewBossSelfTests}. Logs "&lt;TAG&gt;" lines.
 * <ol>
 * <li>Data: the structure, its structure set, its template tiles and its biome tag load, and the structure is in the boss's
 * structure tag.</li>
 * <li>Placing: the structure is built from its tiles next to the overworld spawn (biome check off,
 * as the place command does), placed chunk by chunk and recorded in those chunks as worldgen does. Then the trigger
 * is called from outside and inside the structure: the boss must appear only inside, once, on open ground at the
 * arena's middle, with open floor round it for the fight.</li>
 * <li>Real worldgen: the Twilight Forest dimension is searched (cell by cell over a few ticks) for a placement cell of
 * the structure whose spot lies in the right biome; that chunk and the ones the structure covers are made in
 * full, and the structure must be there with its blocks, and its boss must appear in it.</li>
 * </ol>
 */
public final class ArenaSpawnSelfTest {
    private static final ResourceKey<Level> TWILIGHT = ResourceKey.create(Registries.DIMENSION,
            Identifier.fromNamespaceAndPath("twilightforest", "twilight_forest"));

    private final String tag;
    private final StructureBossSpawns.Entry entry;
    private final Identifier structureId;
    private final Identifier biomeId;
    private final Identifier marker;
    private final int markerMin;
    private final int markerMax;
    private final double openShare;

    private int tick;
    private boolean done;
    private int passes;
    private int fails;
    private StructureStart start;
    private final List<Entity> spawned = new ArrayList<>();
    private final List<ServerLevel> forcedIn = new ArrayList<>();
    private final List<ChunkPos> forced = new ArrayList<>();
    // Real worldgen search state.
    private int ring;
    private int cellI;
    private int confirmTries;
    private boolean searchDone;
    private ServerLevel tfLevel;
    private StructureStart tfStart;
    private int tfTriggerAt = -1;

    /**
     * @param marker block the structure must hold between {@code markerMin} and {@code markerMax} of (thorns, fire jets)
     * @param openShare share of floor spots within 10 blocks of the boss's home that must be open ground
     */
    public ArenaSpawnSelfTest(String tag, String bossName, String structure, String biome, String marker, int markerMin, int markerMax,
            double openShare) {
        this.tag = tag;
        this.entry = StructureBossSpawns.ENTRIES.stream().filter(e -> e.name().equals(bossName)).findFirst().orElseThrow();
        this.structureId = Identifier.fromNamespaceAndPath(TwilightReckoning.MOD_ID, structure);
        this.biomeId = Identifier.parse(biome);
        this.marker = Identifier.parse(marker);
        this.markerMin = markerMin;
        this.markerMax = markerMax;
        this.openShare = openShare;
    }

    private void log(String s) {
        TwilightReckoning.LOG.info("{} {}", tag, s);
    }

    private void check(String what, boolean ok, String detail) {
        if (ok) {
            passes++;
        } else {
            fails++;
        }
        log((ok ? "PASS " : "FAIL ") + what + " " + detail);
    }

    @SubscribeEvent
    public void onTick(ServerTickEvent.Post event) {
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
            TwilightReckoning.LOG.error(tag + " exception", e);
            finish(server);
        }
    }

    private Holder<Structure> holder(ServerLevel level) {
        return level.registryAccess().lookupOrThrow(Registries.STRUCTURE).get(structureId).orElseThrow();
    }

    private void run(MinecraftServer server, ServerLevel level) {
        if (tick == 60) {
            server.setDifficulty(Difficulty.HARD, true);
            checkData(level);
            placeNearSpawn(level);
        }
        if (tick == 80 && start != null) {
            checkTrigger(level, start, "");
        }
        if (tick >= 100 && !searchDone) {
            searchTwilight(server);
        }
        if (searchDone && tfStart != null && tick < tfTriggerAt) {
            return;
        }
        if (searchDone && tfStart != null && tick == tfTriggerAt) {
            checkTrigger(tfLevel, tfStart, "tf_");
        }
        if (searchDone) {
            finish(server);
        }
    }

    // ---- 1: data --------------------------------------------------------------------------------------------------

    private void checkData(ServerLevel level) {
        var structures = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        var found = structures.get(structureId);
        check("structure_loaded", found.isPresent(), "id=" + structureId);
        if (found.isEmpty()) {
            return;
        }
        Holder<Structure> h = found.get();
        check("in_boss_tag", h.is(entry.structures()), "tag=" + entry.structures().location());
        var set = level.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET).getValue(structureId);
        boolean setOk = set != null && set.structures().stream().anyMatch(s -> s.structure().is(structureId))
                && set.placement() instanceof RandomSpreadStructurePlacement;
        check("structure_set_loaded", setOk, "placement=" + (set == null ? null : set.placement().type()));
        var biome = level.registryAccess().lookupOrThrow(Registries.BIOME).get(ResourceKey.create(Registries.BIOME, biomeId));
        boolean biomeOk = biome.isPresent() && h.value().biomes().contains(biome.get()) && h.value().biomes().size() == 1;
        check("biome_tag", biomeOk, "biome=" + biomeId + " count=" + h.value().biomes().size());
        if (!(h.value() instanceof dev.twilightreckoning.world.BlueprintStructure bs)) {
            check("template_loaded", false, "type=" + h.value().type());
            return;
        }
        List<String> missing = new java.util.ArrayList<>();
        int tiles = 0;
        for (String variant : bs.variantKeys()) {
            for (var tile : dev.twilightreckoning.world.BlueprintLayouts.VARIANTS.getOrDefault(variant, List.of())) {
                tiles++;
                StructureTemplate t = level.getStructureManager().get(Identifier.fromNamespaceAndPath(structureId.getNamespace(), tile.name()))
                        .orElse(null);
                if (t == null || t.getSize().getX() == 0) {
                    missing.add(tile.name());
                }
            }
        }
        check("template_loaded", tiles > 0 && missing.isEmpty(), "variants=" + bs.variantKeys() + " tiles=" + tiles + " missing=" + missing);
    }

    // ---- 2: placed beside the overworld spawn ------------------------------------------------------------

    private void placeNearSpawn(ServerLevel level) {
        Holder<Structure> h = holder(level);
        BlockPos at = level.getRespawnData().pos().offset(80, 0, 80);
        ChunkPos home = ChunkPos.containing(at);
        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = -6; dz <= 6; dz++) {
                force(level, new ChunkPos(home.x() + dx, home.z() + dz));
            }
        }
        for (Entity e : level.getEntitiesOfClass(Entity.class, new AABB(at).inflate(60, 200, 60))) {
            if (e instanceof Mob) {
                e.discard();
            }
        }
        ChunkGenerator gen = level.getChunkSource().getGenerator();
        StructureStart s = h.value().generate(h, level.dimension(), level.registryAccess(), gen, gen.getBiomeSource(),
                level.getChunkSource().randomState(), level.getStructureManager(), level.getSeed(), home, 0, level, b -> true);
        check("pool_generates", s.isValid(), "pieces=" + s.getPieces().size());
        if (!s.isValid()) {
            return;
        }
        BoundingBox box = s.getBoundingBox();
        level.getChunk(home.x(), home.z()).setStartForStructure(h.value(), s);
        for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) {
            for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) {
                ChunkAccess chunk = level.getChunk(cx, cz);
                chunk.addReferenceForStructure(h.value(), home.pack());
                ChunkPos cp = new ChunkPos(cx, cz);
                BoundingBox chunkBox = new BoundingBox(cp.getMinBlockX(), level.getMinY(), cp.getMinBlockZ(), cp.getMaxBlockX(), level.getMaxY(),
                        cp.getMaxBlockZ());
                s.placeInChunk(level, level.structureManager(), gen, level.getRandom(), chunkBox, cp);
            }
        }
        start = s;
        StructureBossSpawns.done(level).forget(StructureBossSpawns.key(entry, s));
        int markers = count(level, StructureBossSpawns.box(s), marker);
        check("blocks_placed", markers >= markerMin && markers <= markerMax, "box=" + box + " " + marker.getPath() + "=" + markers);
    }

    // ---- shared trigger checks ---------------------------------------------------------------------------------

    private void checkTrigger(ServerLevel level, StructureStart s, String pre) {
        BoundingBox box = StructureBossSpawns.box(s);
        int y = box.minY() + 4;
        NewBossEntity outside = StructureBossSpawns.checkAt(level, new BlockPos(box.maxX() + 14, y, box.maxZ() + 14));
        check(pre + "no_spawn_outside", outside == null && bosses(level, box).isEmpty(), "bosses=" + bosses(level, box).size());
        BoundingBox room = StructureBossSpawns.arena(s);
        BlockPos inside = new BlockPos((room.minX() + room.maxX()) / 2, room.minY() + 4, (room.minZ() + room.maxZ()) / 2);
        NewBossEntity b = StructureBossSpawns.checkAt(level, inside);
        boolean right = b != null && b.getType() == entry.type().get();
        check(pre + "spawn_on_entry", right && bosses(level, box).size() == 1, "boss=" + b + " bosses=" + bosses(level, box).size());
        if (!right) {
            return;
        }
        spawned.add(b);
        Vec3 home = b.home();
        BoundingBox arena = StructureBossSpawns.arena(s);
        Vec3 mid = new Vec3((arena.minX() + arena.maxX() + 1) / 2.0, home.y, (arena.minZ() + arena.maxZ() + 1) / 2.0);
        check(pre + "home_at_middle", home.distanceTo(mid) <= 2.0 && home.y >= arena.minY() && home.y <= arena.maxY(),
                "home=" + home + " mid=" + mid + " floor between " + arena.minY() + " and " + arena.maxY());
        int open = 0;
        int all = 0;
        java.util.Map<String, Integer> blocked = new java.util.TreeMap<>();
        BlockPos c = BlockPos.containing(home);
        for (int dx = -10; dx <= 10; dx++) {
            for (int dz = -10; dz <= 10; dz++) {
                if (dx * dx + dz * dz > 100) {
                    continue;
                }
                all++;
                BlockPos p = c.offset(dx, 0, dz);
                if (level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP) && free(level, p) && free(level, p.above())
                        && free(level, p.above(2))) {
                    open++;
                } else {
                    for (BlockPos q : new BlockPos[] {p.below(), p, p.above(), p.above(2)}) {
                        if (q != p.below() || !level.getBlockState(q).isFaceSturdy(level, q, Direction.UP)) {
                            String n = level.getBlockState(q).getBlock().builtInRegistryHolder().getRegisteredName();
                            if (q == p.below() || !free(level, q)) {
                                blocked.merge(n, 1, Integer::sum);
                            }
                        }
                    }
                }
            }
        }
        check(pre + "arena_open", open >= all * openShare, "open=" + open + "/" + all + " blocked by " + blocked);
        String key = StructureBossSpawns.key(entry, s);
        check(pre + "saved_with_world", StructureBossSpawns.done(level).has(key), "key=" + key);
        NewBossEntity again = StructureBossSpawns.checkAt(level, inside);
        check(pre + "only_once", again == null && bosses(level, box).size() == 1, "again=" + again);
    }

    private static boolean free(ServerLevel level, BlockPos p) {
        return level.getBlockState(p).getCollisionShape(level, p).isEmpty() && level.getFluidState(p).isEmpty();
    }

    private List<? extends Entity> bosses(ServerLevel level, BoundingBox box) {
        return level.getEntities(entry.type().get(), AABB.of(box).inflate(32), e -> true);
    }

    private static int count(ServerLevel level, BoundingBox box, Identifier id) {
        Block block = BuiltInRegistries.BLOCK.getValue(id);
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            if (level.getBlockState(p).is(block)) {
                n++;
            }
        }
        return n;
    }

    // ---- 3: real worldgen in the Twilight Forest ----------------------------------------------------------------

    private static final int MAX_RING = 160;
    private static final int CELLS_PER_TICK = 3000;

    private void searchTwilight(MinecraftServer server) {
        ServerLevel tf = server.getLevel(TWILIGHT);
        if (tf == null) {
            log("SKIP twilight_worldgen no Twilight Forest dimension on this server");
            searchDone = true;
            return;
        }
        Holder<Structure> h = holder(tf);
        StructureSet set = tf.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET).getValue(structureId);
        if (set == null || !(set.placement() instanceof RandomSpreadStructurePlacement placement)) {
            check("twilight_worldgen", false, "no random spread placement");
            searchDone = true;
            return;
        }
        var state = tf.getChunkSource().getGeneratorState();
        var biomeSource = tf.getChunkSource().getGenerator().getBiomeSource();
        var sampler = tf.getChunkSource().randomState().sampler();
        int qy = tf.getChunkSource().getGenerator().getSeaLevel() >> 2;
        long seed = state.getLevelSeed();
        int spacing = placement.spacing();
        int budget = CELLS_PER_TICK;
        while (budget-- > 0) {
            if (ring > MAX_RING) {
                log("SKIP twilight_worldgen no " + biomeId.getPath() + " spot within " + MAX_RING * spacing * 16 + " blocks of 0,0");
                searchDone = true;
                return;
            }
            int side = ring * 2 + 1;
            int perim = ring == 0 ? 1 : side * 4 - 4;
            if (cellI >= perim) {
                ring++;
                cellI = 0;
                continue;
            }
            int i = cellI++;
            int gx;
            int gz;
            if (ring == 0) {
                gx = 0;
                gz = 0;
            } else if (i < side) {
                gx = -ring + i;
                gz = -ring;
            } else if (i < side * 2 - 1) {
                gx = ring;
                gz = -ring + (i - side + 1);
            } else if (i < side * 3 - 2) {
                gx = ring - (i - side * 2 + 2);
                gz = ring;
            } else {
                gx = -ring;
                gz = ring - (i - side * 3 + 3);
            }
            ChunkPos cp = placement.getPotentialStructureChunk(seed, gx * spacing, gz * spacing);
            Holder<Biome> b = biomeSource.getNoiseBiome((cp.getMinBlockX() + 14) >> 2, qy, (cp.getMinBlockZ() + 14) >> 2, sampler);
            if (!b.is(ResourceKey.create(Registries.BIOME, biomeId)) || !placement.isStructureChunk(state, cp.x(), cp.z())) {
                continue;
            }
            if (confirm(tf, h, cp)) {
                searchDone = true;
                return;
            }
            if (++confirmTries >= 6) {
                check("twilight_worldgen", false, "6 placement cells in " + biomeId.getPath() + " made without the structure");
                searchDone = true;
                return;
            }
        }
    }

    /** Generates the chunk of a likely placement in full; true when the structure is there (checks logged). */
    private boolean confirm(ServerLevel tf, Holder<Structure> h, ChunkPos cp) {
        long t0 = System.nanoTime();
        force(tf, cp);
        ChunkAccess chunk = tf.getChunk(cp.x(), cp.z());
        StructureStart s = chunk.getStartForStructure(h.value());
        if (s == null || !s.isValid()) {
            int bx = cp.getMiddleBlockX();
            int bz = cp.getMiddleBlockZ();
            int top = tf.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG, bx, bz);
            log("INFO candidate " + cp + " has no start; surface y=" + top + " biome there=" + tf.getBiome(new BlockPos(bx, top, bz)).getRegisteredName());
            return false;
        }
        BoundingBox box = s.getBoundingBox();
        for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) {
            for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) {
                ChunkPos p = new ChunkPos(cx, cz);
                force(tf, p);
                tf.getChunk(cx, cz);
            }
        }
        long ms = (System.nanoTime() - t0) / 1_000_000;
        BoundingBox pieces = StructureBossSpawns.box(s);
        // A tiled structure's box is uneven (terrain skirts, outer rings), so its own centre is used where it has one.
        BlockPos mid = s.getPieces().getFirst() instanceof dev.twilightreckoning.world.BlueprintPiece bp ? bp.centre().above()
            : new BlockPos((pieces.minX() + pieces.maxX()) / 2, pieces.minY() + 3, (pieces.minZ() + pieces.maxZ()) / 2);
        log("INFO twilight structure at " + pieces + " biome=" + tf.getBiome(mid).getRegisteredName() + " made in " + ms + " ms, ring " + ring);
        // The noise biome is what placement reads; the zoomed biome can land one cell over at a narrow biome's edge.
        Holder<Biome> midBiome = tf.getChunkSource().getGenerator().getBiomeSource().getNoiseBiome(mid.getX() >> 2, mid.getY() >> 2, mid.getZ() >> 2,
            tf.getChunkSource().randomState().sampler());
        check("tf_found_in_biome", midBiome.is(ResourceKey.create(Registries.BIOME, biomeId)), "at=" + mid + " biome=" + midBiome.getRegisteredName());
        // The biome's own growth (Thornlands thorns) can stand in the box too, so only the low end counts here.
        int markers = count(tf, pieces, marker);
        check("tf_blocks_placed", markers >= markerMin, marker.getPath() + "=" + markers);
        check("tf_in_boss_tag", tf.structureManager().getStructureWithPieceAt(mid, entry.structures()).isValid(), "at=" + mid);
        StructureBossSpawns.done(tf).forget(StructureBossSpawns.key(entry, s));
        // Entities in freshly loaded chunks are only seen once the chunk tickets settle, so the trigger runs later.
        tfLevel = tf;
        tfStart = s;
        tfTriggerAt = tick + 40;
        return true;
    }

    private void force(ServerLevel level, ChunkPos cp) {
        level.setChunkForced(cp.x(), cp.z(), true);
        forcedIn.add(level);
        forced.add(cp);
    }

    private void finish(MinecraftServer server) {
        done = true;
        for (Entity e : spawned) {
            e.discard();
        }
        for (int i = 0; i < forced.size(); i++) {
            forcedIn.get(i).setChunkForced(forced.get(i).x(), forced.get(i).z(), false);
        }
        log("END passes=" + passes + " fails=" + fails);
        server.halt(false);
    }
}
