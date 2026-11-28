package dev.twilightreckoning.boss;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.twilightreckoning.TwilightReckoning;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/** Boss numbers read from data/&lt;ns&gt;/boss_tuning/&lt;boss&gt;.json so packs can change them. */
public final class BossTuning extends SimplePreparableReloadListener<Map<String, JsonObject>> {
    public static final Identifier ID = Identifier.fromNamespaceAndPath(TwilightReckoning.MOD_ID, "boss_tuning");
    private static volatile Map<String, JsonObject> files = Map.of();

    public static double num(String boss, String key, double fallback) {
        JsonObject o = files.get(boss);
        if (o != null && o.has(key) && o.get(key).isJsonPrimitive()) {
            try {
                return o.get(key).getAsDouble();
            } catch (RuntimeException ignored) {
                // fall through to the default
            }
        }
        return fallback;
    }

    public static int integer(String boss, String key, int fallback) {
        return (int) Math.round(num(boss, key, fallback));
    }

    public static String text(String boss, String key, String fallback) {
        JsonObject o = files.get(boss);
        if (o != null && o.has(key) && o.get(key).isJsonPrimitive()) {
            return o.get(key).getAsString();
        }
        return fallback;
    }

    @Override
    protected Map<String, JsonObject> prepare(ResourceManager manager, ProfilerFiller profiler) {
        Map<String, JsonObject> out = new HashMap<>();
        for (Map.Entry<Identifier, Resource> e : manager.listResources("boss_tuning", id -> id.getPath().endsWith(".json")).entrySet()) {
            String path = e.getKey().getPath();
            String name = path.substring(path.lastIndexOf('/') + 1, path.length() - 5);
            try (Reader r = e.getValue().openAsReader()) {
                JsonElement el = JsonParser.parseReader(r);
                if (el.isJsonObject()) {
                    // later packs overwrite keys of earlier ones
                    JsonObject merged = out.computeIfAbsent(name, k -> new JsonObject());
                    el.getAsJsonObject().entrySet().forEach(en -> merged.add(en.getKey(), en.getValue()));
                }
            } catch (Exception ex) {
                TwilightReckoning.LOG.warn("Bad boss tuning file {}: {}", e.getKey(), ex.toString());
            }
        }
        return out;
    }

    @Override
    protected void apply(Map<String, JsonObject> prepared, ResourceManager manager, ProfilerFiller profiler) {
        files = prepared;
    }
}
