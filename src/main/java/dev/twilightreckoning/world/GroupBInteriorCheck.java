package dev.twilightreckoning.world;

import dev.twilightreckoning.TwilightReckoning;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/**
 * Interior checks for the Dark Tower, Hydra Lair, Knight Stronghold and Thorn Arena: every block state in their
 * templates is real, every chest and barrel holds Twilight Forest loot and their number fits the plan, and a walk on
 * foot from the plan's first point reaches every planned place and stands next to every loot chest.
 */
final class GroupBInteriorCheck {
    private GroupBInteriorCheck() {}

    interface Reporter {
        void check(String what, boolean ok, String detail);
    }

    private static final Map<String, String> PALETTES = Map.of(
            "dark_tower", "darktower", "hydra_lair", "hydra", "knight_stronghold", "stronghold", "thorn_arena", "thorn");

    static boolean covers(String target) {
        return PALETTES.containsKey(target);
    }

    static void run(ServerLevel level, StructureStart start, String target, Reporter out) {
        blockStates(level, target, out);
        if (start.getPieces().isEmpty() || !(start.getPieces().getFirst() instanceof BlueprintPiece bp)) {
            out.check(target + "_interior_plan", false, "first piece is not a blueprint piece");
            return;
        }
        String variant = bp.name().substring(0, bp.name().lastIndexOf('/'));
        GroupBInteriorPlan.Plan plan = GroupBInteriorPlan.PLANS.get(variant);
        if (plan == null || plan.points().isEmpty()) {
            out.check(target + "_interior_plan", false, "no plan for " + variant);
            return;
        }
        BlockPos centre = bp.centre();
        BoundingBox box = start.getBoundingBox();

        int chests = 0;
        int barrels = 0;
        List<BlockPos> loot = new ArrayList<>();
        Map<String, Integer> tables = new TreeMap<>();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                for (int y = box.minY(); y <= box.maxY(); y++) {
                    p.set(x, y, z);
                    Block b = level.getBlockState(p).getBlock();
                    boolean chest = b instanceof ChestBlock;
                    boolean barrel = BuiltInRegistries.BLOCK.getKey(b).toString().equals("minecraft:barrel");
                    if (!chest && !barrel) {
                        continue;
                    }
                    if (chest) {
                        chests++;
                    } else {
                        barrels++;
                    }
                    if (level.getBlockEntity(p) instanceof RandomizableContainer rc && rc.getLootTable() != null) {
                        String t = String.valueOf(rc.getLootTable());
                        int at = t.indexOf("twilightforest:chests/");
                        if (at >= 0) {
                            loot.add(p.immutable());
                            tables.merge(t.substring(at + "twilightforest:chests/".length()).replace("]", ""), 1, Integer::sum);
                        }
                    }
                }
            }
        }
        TwilightReckoning.LOG.info("STRUCTGEN {} interior variant={} chests={} barrels={} tables={}",
                target, variant, chests, barrels, tables);
        out.check(target + "_loot_chests", loot.size() == chests + barrels && chests >= plan.minChests()
                && chests <= plan.maxChests(), "variant=" + variant + " chests=" + chests + " barrels=" + barrels
                + " with_tf_loot=" + loot.size() + " range=" + plan.minChests() + ".." + plan.maxChests() + " " + tables);

        GroupBInteriorPlan.Point s0 = plan.points().getFirst();
        int sx = centre.getX() + s0.dx();
        int sz = centre.getZ() + s0.dz();
        double f0 = Double.NaN;
        for (int y = centre.getY() + s0.dy() + 2; y >= centre.getY() + s0.dy() - 3 && Double.isNaN(f0); y--) {
            f0 = feetAt(level, sx, y, sz);
        }
        if (Double.isNaN(f0)) {
            out.check(target + "_walk_reaches_all", false, "no standing spot at " + s0.name() + " " + sx + ","
                    + (centre.getY() + s0.dy()) + "," + sz);
            return;
        }
        Map<Long, List<Double>> reached = new HashMap<>();
        Set<String> seen = new HashSet<>();
        Deque<double[]> todo = new ArrayDeque<>();
        todo.add(new double[] {sx, sz, f0});
        seen.add(sx + "," + sz + "," + f0);
        Direction[] dirs = {Direction.EAST, Direction.WEST, Direction.SOUTH, Direction.NORTH};
        while (!todo.isEmpty() && seen.size() < 600_000) {
            double[] c = todo.poll();
            int x = (int) c[0];
            int z = (int) c[1];
            double f = c[2];
            reached.computeIfAbsent(ChunkPos.pack(x, z), k -> new ArrayList<>()).add(f);
            for (Direction d : dirs) {
                int nx = x + d.getStepX();
                int nz = z + d.getStepZ();
                if (nx < box.minX() || nx > box.maxX() || nz < box.minZ() || nz > box.maxZ()) {
                    continue;
                }
                int fy = (int) Math.floor(f);
                for (int y = fy + 1; y >= fy - 4; y--) {
                    double g = feetAt(level, nx, y, nz);
                    double up = 0.6;
                    if (!Double.isNaN(g) && g == y) {
                        // on top of a bottom stair that climbs the way we walk: one full block up
                        BlockState below = level.getBlockState(new BlockPos(nx, y - 1, nz));
                        if (below.getBlock() instanceof StairBlock && below.getValue(StairBlock.HALF) == Half.BOTTOM
                                && below.getValue(StairBlock.FACING) == d) {
                            up = 1.0;
                        }
                    }
                    if (!Double.isNaN(g) && g >= f - 3.5 && g <= f + up) {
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
        for (GroupBInteriorPlan.Point pt : plan.points()) {
            int x = centre.getX() + pt.dx();
            int y = centre.getY() + pt.dy();
            int z = centre.getZ() + pt.dz();
            if (reached.getOrDefault(ChunkPos.pack(x, z), List.of()).stream().noneMatch(f -> Math.abs(f - y) <= 0.6)) {
                missed.add(pt.name());
            }
        }
        List<BlockPos> unreachable = new ArrayList<>();
        for (BlockPos cp : loot) {
            boolean near = false;
            for (Direction d : dirs) {
                near |= reached.getOrDefault(ChunkPos.pack(cp.getX() + d.getStepX(), cp.getZ() + d.getStepZ()), List.of())
                        .stream().anyMatch(f -> Math.abs(f - cp.getY()) <= 1.0);
            }
            if (!near) {
                unreachable.add(cp.subtract(centre));
            }
        }
        TwilightReckoning.LOG.info("STRUCTGEN {} walk start {} feet={} centre={}", target, new BlockPos(sx, 0, sz), f0, centre);
        if (!missed.isEmpty()) {
            around(level, target, "walk start", new BlockPos(sx, (int) Math.floor(f0), sz), reached);
        }
        int shown = 0;
        for (GroupBInteriorPlan.Point pt : plan.points()) {
            if (missed.contains(pt.name()) && shown++ < 3) {
                around(level, target, "missed " + pt.name(), centre.offset(pt.dx(), pt.dy(), pt.dz()), reached);
            }
        }
        for (BlockPos u : unreachable) {
            if (shown++ < 6) {
                around(level, target, "unreachable chest", centre.offset(u), reached);
            }
        }
        out.check(target + "_walk_reaches_all", missed.isEmpty(), "variant=" + variant + " points=" + plan.points().size()
                + " missed=" + missed + " standing_spots=" + seen.size());
        out.check(target + "_loot_reachable", unreachable.isEmpty(), "chests next to the walk="
                + (loot.size() - unreachable.size()) + "/" + loot.size() + " unreachable (from centre)=" + unreachable);
    }

    /** Every block state in the structure's templates names a real block and only properties and values it has. */
    private static void blockStates(ServerLevel level, String target, Reporter out) {
        int files = 0;
        int states = 0;
        List<String> bad = new ArrayList<>();
        for (Map.Entry<Identifier, Resource> e : level.getServer().getResourceManager()
                .listResources("structure/" + PALETTES.get(target), id -> id.getNamespace().equals(TwilightReckoning.MOD_ID)
                        && id.getPath().endsWith(".nbt")).entrySet()) {
            files++;
            CompoundTag tag;
            try (java.io.InputStream in = e.getValue().open()) {
                tag = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
            } catch (java.io.IOException ex) {
                bad.add(e.getKey() + " unreadable");
                continue;
            }
            ListTag palette = tag.getListOrEmpty("palette");
            for (int i = 0; i < palette.size(); i++) {
                CompoundTag st = palette.getCompoundOrEmpty(i);
                states++;
                String name = st.getStringOr("Name", "");
                Identifier bid = Identifier.tryParse(name);
                Optional<Block> block = bid == null ? Optional.empty() : BuiltInRegistries.BLOCK.getOptional(bid);
                if (block.isEmpty()) {
                    bad.add(name);
                    continue;
                }
                CompoundTag props = st.getCompoundOrEmpty("Properties");
                for (String k : props.keySet()) {
                    Property<?> prop = block.get().getStateDefinition().getProperty(k);
                    String v = props.getStringOr(k, "");
                    if (prop == null || prop.getValue(v).isEmpty()) {
                        bad.add(name + "[" + k + "=" + v + "]");
                    }
                }
            }
        }
        out.check(target + "_block_states_valid", files > 0 && bad.isEmpty(),
                "files=" + files + " states=" + states + " bad=" + bad.stream().distinct().limit(10).toList());
    }

    /** Logs the blocks and walked heights around a place the walk missed, to show what stands in the way. */
    private static void around(ServerLevel level, String target, String what, BlockPos at, Map<Long, List<Double>> reached) {
        StringBuilder sb = new StringBuilder();
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                sb.append(" [").append(dx).append(',').append(dz).append(" walked=")
                        .append(reached.getOrDefault(ChunkPos.pack(at.getX() + dx, at.getZ() + dz), List.of()));
                for (int dy = -1; dy <= 2; dy++) {
                    BlockState st = level.getBlockState(at.offset(dx, dy, dz));
                    sb.append(' ').append(dy).append('=').append(BuiltInRegistries.BLOCK.getKey(st.getBlock()).getPath());
                }
                sb.append(']');
            }
        }
        TwilightReckoning.LOG.info("STRUCTGEN {} {} at {}:{}", target, what, at, sb);
    }

    private static double collisionTop(ServerLevel level, BlockPos p) {
        var shape = level.getBlockState(p).getCollisionShape(level, p);
        return shape.isEmpty() ? -1 : shape.max(Direction.Axis.Y);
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
}
