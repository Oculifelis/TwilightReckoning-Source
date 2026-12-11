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
import java.util.function.Consumer;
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
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Interior checks for the Yeti Cave, Aurora Palace and Sunken Bog Ruin (StructGenSelfTest): every template block state is
 * real, every container is a chest with a Twilight Forest loot table and their count matches the plan, and a walk from the
 * entrance (step up 0.6, drop 3.5, no jumps) reaches every planned nook and stands next to every chest.
 */
final class InteriorChecksC {
    private InteriorChecksC() {}

    interface Check {
        void check(String what, boolean ok, String detail);
    }

    static void run(ServerLevel level, StructureStart start, String target, String palette, Check check, Consumer<String> log) {
        blockStates(level, target, palette, check);
        BoundingBox box = start.getBoundingBox();
        String variant = "?";
        BlockPos centre = null;
        if (!start.getPieces().isEmpty() && start.getPieces().getFirst() instanceof BlueprintPiece bp) {
            variant = bp.name().substring(0, bp.name().lastIndexOf('/'));
            centre = bp.centre();
        }
        InteriorPlanC.Plan plan = InteriorPlanC.PLANS.get(variant);
        int chests = 0;
        int others = 0;
        List<BlockPos> loot = new ArrayList<>();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                for (int y = box.minY(); y <= box.maxY(); y++) {
                    p.set(x, y, z);
                    Block block = level.getBlockState(p).getBlock();
                    boolean chest = block instanceof ChestBlock;
                    boolean container = level.getBlockEntity(p) instanceof RandomizableContainer;
                    if (!chest && !container) {
                        continue;
                    }
                    if (chest) {
                        chests++;
                    } else {
                        others++;
                    }
                    if (level.getBlockEntity(p) instanceof RandomizableContainer rc && rc.getLootTable() != null
                            && String.valueOf(rc.getLootTable()).contains("twilightforest:chests/")) {
                        loot.add(p.immutable());
                    }
                }
            }
        }
        int want = plan == null ? -1 : plan.chests();
        log.accept(target + " interior variant=" + variant + " chests=" + chests + " other_containers=" + others
                + " tf_loot=" + loot.size() + " planned=" + want);
        check.check(target + "_loot_chests", plan != null && others == 0 && loot.size() == chests && chests == want
                        && chests >= 3 && chests <= 16,
                "chests=" + chests + " other_containers=" + others + " with_tf_loot_table=" + loot.size() + " planned=" + want);
        if (plan == null || centre == null) {
            check.check(target + "_walk_reaches_all", false, "variant=" + variant + " plan=" + (plan != null));
            return;
        }
        InteriorPlanC.Point s0 = plan.points().getFirst();
        int sx = centre.getX() + s0.dx();
        int sz = centre.getZ() + s0.dz();
        double f0 = Double.NaN;
        for (int y = centre.getY() + s0.dy() + 2; y >= centre.getY() + s0.dy() - 3 && Double.isNaN(f0); y--) {
            f0 = feetAt(level, sx, y, sz);
        }
        if (Double.isNaN(f0)) {
            check.check(target + "_walk_reaches_all", false, "no standing spot at the start " + sx + "," + (centre.getY() + s0.dy()) + "," + sz);
            return;
        }
        Map<Long, List<Double>> reached = new HashMap<>();
        Set<String> seen = new HashSet<>();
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
                    if (collisionTop(level, new BlockPos(nx, y, nz)) > 0.5) {
                        break;
                    }
                }
            }
        }
        List<String> missed = new ArrayList<>();
        for (InteriorPlanC.Point pt : plan.points()) {
            int x = centre.getX() + pt.dx();
            int y = centre.getY() + pt.dy();
            int z = centre.getZ() + pt.dz();
            if (reached.getOrDefault(ChunkPos.pack(x, z), List.of()).stream().noneMatch(f -> Math.abs(f - y) <= 0.6)) {
                missed.add(pt.name());
            }
        }
        int near = 0;
        List<String> stuck = new ArrayList<>();
        for (BlockPos cp : loot) {
            boolean ok = false;
            for (int[] d : dirs) {
                ok |= reached.getOrDefault(ChunkPos.pack(cp.getX() + d[0], cp.getZ() + d[1]), List.of()).stream()
                        .anyMatch(f -> Math.abs(f - cp.getY()) <= 1.0);
            }
            if (ok) {
                near++;
            } else {
                stuck.add((cp.getX() - centre.getX()) + "," + (cp.getY() - centre.getY()) + "," + (cp.getZ() - centre.getZ()));
            }
        }
        check.check(target + "_walk_reaches_all", missed.isEmpty(), "variant=" + variant + " points=" + plan.points().size()
                + " missed=" + missed + " standing_spots=" + seen.size());
        check.check(target + "_loot_reachable", near == loot.size() && !loot.isEmpty(),
                "loot chests next to the walk=" + near + "/" + loot.size() + " stuck(dx,dy,dz)=" + stuck);
    }

    /** Every block state in the structure's templates names a real block and only properties and values it has. */
    private static void blockStates(ServerLevel level, String target, String palette, Check check) {
        int files = 0;
        int states = 0;
        List<String> bad = new ArrayList<>();
        for (Map.Entry<Identifier, Resource> e : level.getServer().getResourceManager()
                .listResources("structure/" + palette, id -> id.getNamespace().equals(TwilightReckoning.MOD_ID)
                        && id.getPath().endsWith(".nbt")).entrySet()) {
            files++;
            CompoundTag tag;
            try (java.io.InputStream in = e.getValue().open()) {
                tag = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
            } catch (java.io.IOException ex) {
                bad.add(e.getKey() + " unreadable");
                continue;
            }
            ListTag pal = tag.getListOrEmpty("palette");
            for (int i = 0; i < pal.size(); i++) {
                CompoundTag st = pal.getCompoundOrEmpty(i);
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
        check.check(target + "_block_states_valid", files > 0 && bad.isEmpty(),
                "files=" + files + " states=" + states + " bad=" + bad.stream().distinct().limit(10).toList());
    }

    private static double collisionTop(ServerLevel level, BlockPos p) {
        VoxelShape shape = level.getBlockState(p).getCollisionShape(level, p);
        return shape.isEmpty() ? -1 : shape.max(Direction.Axis.Y);
    }

    /** Feet height of a player standing in cell (x, y, z), or NaN if a player can't stand there. */
    private static double feetAt(ServerLevel level, int x, int y, int z) {
        double c = collisionTop(level, new BlockPos(x, y, z));
        double f;
        if (c >= 0 && c <= 0.5) {
            f = y + c;
        } else if (c < 0) {
            double below = collisionTop(level, new BlockPos(x, y - 1, z));
            if (below < 0.75 || below > 1.01) {   // mud and soul sand stand a little low
                return Double.NaN;
            }
            f = y - 1 + below;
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
