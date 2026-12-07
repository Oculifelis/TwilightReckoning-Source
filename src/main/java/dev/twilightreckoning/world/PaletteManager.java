package dev.twilightreckoning.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.twilightreckoning.TwilightReckoning;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.neoforged.fml.ModList;

/**
 * Block palettes of the revamped structures, read from data/&lt;ns&gt;/twilightreckoning_palette/&lt;structure&gt;.json.
 * Every structure is built from block roles. A role names its default block, which is what the template holds, and a
 * weighted list of blocks placed instead. Entries may need a mod; when the mod is missing or the list is empty the
 * default stays. Stairs, slabs and walls of a role's default follow the role when the picked block has them too.
 * Packs that ship the same file add or replace roles one by one.
 */
public final class PaletteManager extends SimplePreparableReloadListener<Map<String, Map<String, JsonObject>>> {
    public static final Identifier ID = Identifier.fromNamespaceAndPath(TwilightReckoning.MOD_ID, "structure_palettes");
    public static final String DIR = "twilightreckoning_palette";
    private static final String[] SHAPES = {"", "_stairs", "_slab", "_wall"};

    /** One block a template cell may turn into, with its weight. */
    public record Choice(Block block, int weight) {}

    /** All choices for one template block. */
    public record Swap(List<Choice> choices, int total, int salt) {
        Block pick(BlockPos pos) {
            long h = Mth.getSeed(pos.getX(), pos.getY(), pos.getZ()) ^ (salt * 0x9E3779B97F4A7C15L);
            h ^= h >>> 29;
            int roll = (int) Math.floorMod(h, (long) total);
            for (Choice c : choices) {
                roll -= c.weight();
                if (roll < 0) {
                    return c.block();
                }
            }
            return choices.getLast().block();
        }
    }

    private static volatile Map<String, Map<Block, Swap>> palettes = Map.of();
    private static volatile Map<String, Set<String>> members = Map.of();

    /** The block state placed for {@code state} at {@code pos} in a structure using {@code palette}. */
    public static BlockState swap(String palette, BlockState state, BlockPos pos) {
        Map<Block, Swap> table = palettes.get(palette);
        if (table == null) {
            return state;
        }
        Swap swap = table.get(state.getBlock());
        if (swap == null) {
            return state;
        }
        Block to = swap.pick(pos);
        return to == state.getBlock() ? state : copyProperties(state, to.defaultBlockState());
    }

    /** Swaps of a palette as loaded: template block to its choices. */
    public static Map<Block, Swap> table(String palette) {
        return palettes.getOrDefault(palette, Map.of());
    }

    /** Ids of every block a palette's roles can place, defaults and shapes included. Empty for an unknown palette. */
    public static Set<String> blocks(String palette) {
        return members.getOrDefault(palette, Set.of());
    }

    public static Set<String> names() {
        return palettes.keySet();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static BlockState copyProperties(BlockState from, BlockState to) {
        for (Property<?> p : from.getProperties()) {
            for (Property<?> q : to.getProperties()) {
                if (q.getName().equals(p.getName())) {
                    Optional value = q.getValue(((Property) p).getName(from.getValue(p)));
                    if (value.isPresent()) {
                        to = to.setValue((Property) q, (Comparable) value.get());
                    }
                }
            }
        }
        return to;
    }

    @Override
    protected Map<String, Map<String, JsonObject>> prepare(ResourceManager manager, ProfilerFiller profiler) {
        Map<String, Map<String, JsonObject>> out = new HashMap<>();
        for (Map.Entry<Identifier, List<Resource>> e : manager.listResourceStacks(DIR, id -> id.getPath().endsWith(".json")).entrySet()) {
            String path = e.getKey().getPath();
            String name = path.substring(DIR.length() + 1, path.length() - 5);
            Map<String, JsonObject> roles = out.computeIfAbsent(name, k -> new LinkedHashMap<>());
            for (Resource res : e.getValue()) {
                try (Reader r = res.openAsReader()) {
                    JsonElement el = JsonParser.parseReader(r);
                    if (el.isJsonObject() && el.getAsJsonObject().has("roles")) {
                        // later packs add or replace whole roles
                        el.getAsJsonObject().getAsJsonObject("roles").entrySet()
                            .forEach(role -> roles.put(role.getKey(), role.getValue().getAsJsonObject()));
                    }
                } catch (Exception ex) {
                    TwilightReckoning.LOG.warn("Bad structure palette {}: {}", e.getKey(), ex.toString());
                }
            }
        }
        return out;
    }

    @Override
    protected void apply(Map<String, Map<String, JsonObject>> prepared, ResourceManager manager, ProfilerFiller profiler) {
        Map<String, Map<Block, Swap>> built = new HashMap<>();
        Map<String, Set<String>> ids = new HashMap<>();
        prepared.forEach((name, roles) -> {
            built.put(name, build(name, roles));
            ids.put(name, members(roles));
        });
        palettes = built;
        members = ids;
        TwilightReckoning.LOG.debug("Loaded {} structure palettes", built.size());
    }

    static Map<Block, Swap> build(String name, Map<String, JsonObject> roles) {
        Map<Block, Swap> table = new HashMap<>();
        int salt = 1;
        for (Map.Entry<String, JsonObject> role : roles.entrySet()) {
            salt++;
            JsonObject o = role.getValue();
            Optional<Block> def = block(o.has("default") ? o.get("default").getAsString() : null);
            if (def.isEmpty()) {
                continue;
            }
            List<Choice> picks = new ArrayList<>();
            JsonArray list = o.has("blocks") && o.get("blocks").isJsonArray() ? o.getAsJsonArray("blocks") : new JsonArray();
            for (JsonElement el : list) {
                JsonObject c = el.isJsonObject() ? el.getAsJsonObject() : null;
                String id = c != null ? (c.has("block") ? c.get("block").getAsString() : null) : el.getAsString();
                int weight = c != null && c.has("weight") ? Math.max(0, c.get("weight").getAsInt()) : 1;
                String mod = c != null && c.has("requires_mod") ? c.get("requires_mod").getAsString() : null;
                if (weight == 0 || (mod != null && !ModList.get().isLoaded(mod))) {
                    continue;
                }
                Optional<Block> b = block(id);
                if (b.isEmpty()) {
                    TwilightReckoning.LOG.debug("Palette {} role {}: no block {}", name, role.getKey(), id);
                    continue;
                }
                picks.add(new Choice(b.get(), weight));
            }
            if (picks.isEmpty()) {
                continue;
            }
            Identifier defId = BuiltInRegistries.BLOCK.getKey(def.get());
            for (String shape : SHAPES) {
                Optional<Block> from = shaped(defId, shape);
                if (from.isEmpty()) {
                    continue;
                }
                List<Choice> shapedPicks = new ArrayList<>();
                int total = 0;
                for (Choice c : picks) {
                    Block to = shaped(BuiltInRegistries.BLOCK.getKey(c.block()), shape).orElse(from.get());
                    shapedPicks.add(new Choice(to, c.weight()));
                    total += c.weight();
                }
                table.put(from.get(), new Swap(List.copyOf(shapedPicks), total, salt));
            }
        }
        return Map.copyOf(table);
    }

    /** Every block a set of roles can place: each default and listed block, with its stairs, slab and wall. */
    static Set<String> members(Map<String, JsonObject> roles) {
        Set<String> out = new HashSet<>();
        for (JsonObject o : roles.values()) {
            List<String> ids = new ArrayList<>();
            if (o.has("default")) {
                ids.add(o.get("default").getAsString());
            }
            if (o.has("blocks") && o.get("blocks").isJsonArray()) {
                for (JsonElement el : o.getAsJsonArray("blocks")) {
                    ids.add(el.isJsonObject() ? el.getAsJsonObject().get("block").getAsString() : el.getAsString());
                }
            }
            for (String id : ids) {
                Identifier key = Identifier.tryParse(id);
                if (key == null || BuiltInRegistries.BLOCK.getOptional(key).isEmpty()) {
                    continue;
                }
                for (String shape : SHAPES) {
                    shaped(key, shape).ifPresent(b -> out.add(BuiltInRegistries.BLOCK.getKey(b).toString()));
                }
            }
        }
        out.remove("minecraft:air");
        return Set.copyOf(out);
    }

    private static Optional<Block> block(String id) {
        Identifier key = id == null ? null : Identifier.tryParse(id);
        return key == null ? Optional.empty() : BuiltInRegistries.BLOCK.getOptional(key);
    }

    /** The stairs, slab or wall made from a block, by the usual names: oak_planks to oak_stairs, bricks to brick_stairs. */
    static Optional<Block> shaped(Identifier base, String shape) {
        if (shape.isEmpty()) {
            return BuiltInRegistries.BLOCK.getOptional(base);
        }
        String p = base.getPath();
        List<String> names = new ArrayList<>();
        names.add(p + shape);
        if (p.endsWith("s")) {
            names.add(p.substring(0, p.length() - 1) + shape);
        }
        for (String cut : new String[] {"_planks", "_block", "_tiles"}) {
            if (p.endsWith(cut)) {
                names.add(p.substring(0, p.length() - cut.length()) + shape);
            }
        }
        for (String n : names) {
            Optional<Block> b = BuiltInRegistries.BLOCK.getOptional(Identifier.fromNamespaceAndPath(base.getNamespace(), n));
            if (b.isPresent()) {
                return b;
            }
        }
        return Optional.empty();
    }
}
