package dev.twilightreckoning.boss.newboss;

import com.mojang.serialization.Codec;
import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.boss.BossTuning;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * New bosses that live in a Twilight Forest structure with no boss spawner of its own. The first time a player walks
 * into one of the structures in a boss's {@code twilightreckoning:<boss>_structures} tag, the boss appears on open
 * ground nearest the structure's centre, with its home there. Each structure gets its boss once; the list of
 * structures that had theirs is saved with the world.
 */
public final class StructureBossSpawns {
    /** One boss and the structures it lives in. */
    public record Entry(String name, TagKey<Structure> structures, Supplier<EntityType<? extends NewBossEntity>> type) {}

    public static final List<Entry> ENTRIES = new ArrayList<>();

    static {
        if (dev.twilightreckoning.TRConfig.KEEPER.getAsBoolean()) {
            ENTRIES.add(new Entry(dev.twilightreckoning.boss.keeper.KeeperEntity.NAME, structures("keeper_structures"), () -> TRNewBosses.KEEPER));
        }
        if (dev.twilightreckoning.TRConfig.THORN.getAsBoolean()) {
            ENTRIES.add(new Entry(dev.twilightreckoning.boss.thorn.ThornEntity.NAME, structures("thorn_structures"), () -> TRNewBosses.THORN));
        }
        if (dev.twilightreckoning.TRConfig.BOG_BRUTE.getAsBoolean()) {
            ENTRIES.add(new Entry(dev.twilightreckoning.boss.bogbrute.BogBruteEntity.NAME, structures("bog_brute_structures"), () -> TRNewBosses.BOG_BRUTE));
        }
    }

    private StructureBossSpawns() {}

    public static TagKey<Structure> structures(String tag) {
        return TagKey.create(Registries.STRUCTURE, Identifier.fromNamespaceAndPath(TwilightReckoning.MOD_ID, tag));
    }

    /** Structures (per level) whose boss has already appeared. */
    public static final class Done extends SavedData {
        public static final Codec<Done> CODEC = Codec.STRING.listOf().xmap(l -> new Done(new HashSet<>(l)), d -> List.copyOf(d.keys));
        public static final SavedDataType<Done> TYPE = new SavedDataType<>(
                Identifier.fromNamespaceAndPath(TwilightReckoning.MOD_ID, "structure_bosses"), () -> new Done(new HashSet<>()), CODEC);
        private final Set<String> keys;

        Done(Set<String> keys) {
            this.keys = keys;
        }

        public boolean has(String key) {
            return keys.contains(key);
        }

        /** Clears one structure's record, for the headless checks that rebuild the same structure on every run. */
        public void forget(String key) {
            if (keys.remove(key)) {
                setDirty();
            }
        }

        void add(String key) {
            if (keys.add(key)) {
                setDirty();
            }
        }
    }

    public static Done done(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(Done.TYPE);
    }

    /** Save key of one structure's boss: boss name and the structure's start chunk. */
    public static String key(Entry entry, StructureStart start) {
        return entry.name() + "@" + start.getChunkPos().x() + "," + start.getChunkPos().z();
    }

    /** Box round the structure's pieces as they stand now (some pieces settle to the ground while they are placed). */
    public static BoundingBox box(StructureStart start) {
        return BoundingBox.encapsulatingBoxes(start.getPieces().stream().map(p -> p.getBoundingBox()).toList()).orElse(start.getBoundingBox());
    }

    /**
     * Where the boss is looked for: round the centre of a revamped structure, whose arena sits at its centre whatever
     * the outer tiles add, else the whole box of the pieces.
     */
    public static BoundingBox arena(StructureStart start) {
        if (!start.getPieces().isEmpty() && start.getPieces().getFirst() instanceof dev.twilightreckoning.world.BlueprintPiece bp) {
            BlockPos c = bp.centre();
            return new BoundingBox(c.getX(), c.getY() - 4, c.getZ(), c.getX(), c.getY() + 12, c.getZ());
        }
        return box(start);
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % 20 != 5) {
            return;
        }
        for (ServerLevel level : event.getServer().getAllLevels()) {
            for (ServerPlayer player : level.players()) {
                if (player.isAlive() && !player.isSpectator()) {
                    checkAt(level, player.blockPosition());
                }
            }
        }
    }

    /** Spawns the boss of the structure piece at {@code pos} if that structure has not had it yet. Returns the boss or null. */
    public static NewBossEntity checkAt(ServerLevel level, BlockPos pos) {
        if (level.getDifficulty() == Difficulty.PEACEFUL) {
            return null;
        }
        for (Entry entry : ENTRIES) {
            StructureStart start = level.structureManager().getStructureWithPieceAt(pos, entry.structures());
            if (!start.isValid()) {
                continue;
            }
            String key = key(entry, start);
            Done done = done(level);
            if (done.has(key)) {
                continue;
            }
            NewBossEntity boss = spawn(level, entry, arena(start));
            if (boss != null) {
                done.add(key);
                return boss;
            }
        }
        return null;
    }

    private static NewBossEntity spawn(ServerLevel level, Entry entry, BoundingBox box) {
        Vec3 spot = openGroundNear(level, box, BossTuning.integer(entry.name(), "structure_spot_search", 12));
        if (spot == null) {
            return null;
        }
        NewBossEntity boss = entry.type().get().create(level, EntitySpawnReason.STRUCTURE);
        if (boss == null) {
            return null;
        }
        boss.snapTo(spot.x, spot.y, spot.z, level.getRandom().nextFloat() * 360.0f, 0.0f);
        EventHooks.finalizeMobSpawn(boss, level, level.getCurrentDifficultyAt(BlockPos.containing(spot)), EntitySpawnReason.STRUCTURE, null);
        boss.setHome(spot);
        if (!level.addFreshEntity(boss)) {
            return null;
        }
        TwilightReckoning.LOG.info("{} spawned in its structure at {}", entry.name(), BlockPos.containing(spot));
        return boss;
    }

    /**
     * Open ground nearest the middle of {@code box}: a sturdy block with three free blocks above, searched in rings out
     * to {@code reach} blocks. Null when the middle is not loaded or nothing fits.
     */
    public static Vec3 openGroundNear(ServerLevel level, BoundingBox box, int reach) {
        int cx = (box.minX() + box.maxX()) / 2;
        int cz = (box.minZ() + box.maxZ()) / 2;
        if (!level.isLoaded(new BlockPos(cx, box.minY(), cz))) {
            return null;
        }
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        for (int r = 0; r <= reach && best == null; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
                        continue;
                    }
                    BlockPos found = standAt(level, cx + dx, cz + dz, box.minY(), box.maxY());
                    double d = dx * dx + dz * dz;
                    if (found != null && d < bestD) {
                        best = found;
                        bestD = d;
                    }
                }
            }
        }
        return best == null ? null : Vec3.atBottomCenterOf(best);
    }

    private static BlockPos standAt(ServerLevel level, int x, int z, int minY, int maxY) {
        for (int y = minY; y <= maxY; y++) {
            BlockPos p = new BlockPos(x, y, z);
            if (!level.isLoaded(p)) {
                return null;
            }
            if (level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP) && free(level, p) && free(level, p.above())
                    && free(level, p.above(2))) {
                return p;
            }
        }
        return null;
    }

    private static boolean free(ServerLevel level, BlockPos p) {
        return level.getBlockState(p).getCollisionShape(level, p).isEmpty() && level.getFluidState(p).isEmpty();
    }
}
