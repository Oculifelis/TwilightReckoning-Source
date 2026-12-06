package dev.twilightreckoning.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.twilightreckoning.TwilightReckoning;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import org.jspecify.annotations.Nullable;

/**
 * Each reworked boss's own animated health bar, drawn in place of Twilight Forest's tinted one. Resource packs define
 * them in {@code assets/<ns>/boss_bars/<boss>.json}: the bar names it answers to (translation keys of the bar title), a
 * frame strip (frames stacked top to bottom, each {@code width} x {@code height}), a 182x5 fill strip with one row per
 * frame, where the fill sits inside the frame, the frame time, and the colour of the trail lost health leaves behind.
 * A boss with no file, or one renamed with a name tag, keeps Twilight Forest's bar.
 */
@EventBusSubscriber(modid = TwilightReckoning.MOD_ID, value = Dist.CLIENT)
public final class BossBars {
    private BossBars() { }

    static final int FILL_W = 182, FILL_H = 5;
    /** Lost health stays shown this long, then drains away over DRAIN_MS. */
    static final int HOLD_MS = 500, DRAIN_MS = 750;

    record Bar(Identifier frame, Identifier fill, int width, int height, int fillX, int fillY, int frames, int frameMs, int trail) { }

    /** Trail state of one bar on screen. */
    private static final class Trail {
        float from, last;
        long dropAt;
    }

    private static final org.slf4j.Logger LOG = com.mojang.logging.LogUtils.getLogger();
    private static Map<String, Bar> byName = Map.of();
    private static final Map<LerpingBossEvent, Trail> TRAILS = new WeakHashMap<>();

    @SubscribeEvent
    public static void reloadListeners(AddClientReloadListenersEvent e) {
        e.addListener(Identifier.fromNamespaceAndPath(TwilightReckoning.MOD_ID, "boss_bars"), (ResourceManagerReloadListener) BossBars::load);
    }

    static void load(ResourceManager rm) {
        Map<String, Bar> out = new HashMap<>();
        for (Map.Entry<Identifier, Resource> en : rm.listResources("boss_bars", id -> id.getPath().endsWith(".json")).entrySet()) {
            Identifier file = en.getKey();
            String boss = file.getPath().substring("boss_bars/".length(), file.getPath().length() - ".json".length());
            try (Reader r = en.getValue().openAsReader()) {
                JsonObject o = JsonParser.parseReader(r).getAsJsonObject();
                String trail = GsonHelper.getAsString(o, "trail", "#ffffff").replace("#", "");
                Bar bar = new Bar(Identifier.parse(GsonHelper.getAsString(o, "frame")), Identifier.parse(GsonHelper.getAsString(o, "fill")),
                        GsonHelper.getAsInt(o, "width"), GsonHelper.getAsInt(o, "height"),
                        GsonHelper.getAsInt(o, "fill_x"), GsonHelper.getAsInt(o, "fill_y"),
                        Math.max(1, GsonHelper.getAsInt(o, "frames", 1)), Math.max(1, GsonHelper.getAsInt(o, "frame_ms", 100)),
                        0xFF000000 | Integer.parseInt(trail, 16));
                JsonArray names = GsonHelper.getAsJsonArray(o, "bar_names", null);
                if (names == null || names.isEmpty()) {
                    out.put("entity." + file.getNamespace() + "." + boss, bar);
                } else {
                    for (JsonElement n : names) out.put(n.getAsString(), bar);
                }
            } catch (Exception ex) {
                LOG.warn("Boss bar {} could not be read: {}", file, ex.toString());
            }
        }
        byName = Map.copyOf(out);
    }

    /** The translation key a bar's name was built from (searching its parts too), or null for a plain name. */
    @Nullable
    static String keyOf(Component c) {
        if (c.getContents() instanceof TranslatableContents t) return t.getKey();
        for (Component s : c.getSiblings()) {
            String k = keyOf(s);
            if (k != null) return k;
        }
        return null;
    }

    /** Where the lost-health trail ends this frame, as a fraction of the bar. */
    static float trail(LerpingBossEvent event, float p) {
        long now = Util.getMillis();
        Trail t = TRAILS.get(event);
        if (t == null) {
            t = new Trail();
            t.from = p;
            t.last = p;
            TRAILS.put(event, t);
            return p;
        }
        float cur = current(t, p, now);
        if (p < t.last) {
            t.from = cur;
            t.dropAt = now;
        }
        t.last = p;
        if (cur <= p) {
            t.from = p;
            return p;
        }
        return current(t, p, now);
    }

    private static float current(Trail t, float p, long now) {
        long since = now - t.dropAt - HOLD_MS;
        if (since <= 0) return Math.max(t.from, p);
        return Math.max(p, Mth.lerp(Math.min(1F, since / (float) DRAIN_MS), t.from, p));
    }

    // Runs ahead of Twilight Forest's own bar listener; cancelling stops that one drawing.
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void draw(CustomizeGuiOverlayEvent.BossEventProgress e) {
        if (byName.isEmpty()) return;
        LerpingBossEvent event = e.getBossEvent();
        String key = keyOf(event.getName());
        Bar bar = key == null ? null : byName.get(key);
        if (bar == null) return;
        e.setCanceled(true);
        GuiGraphicsExtractor g = e.getGuiGraphics();
        Minecraft mc = Minecraft.getInstance();
        int x = e.getX(), y = e.getY();
        int t = bar.frames() > 1 ? (int) (Util.getMillis() / bar.frameMs() % bar.frames()) : 0;
        int fy = y + 1;
        g.blit(RenderPipelines.GUI_TEXTURED, bar.frame(), x - bar.fillX(), fy, 0F, t * bar.height(), bar.width(), bar.height(), bar.width(), bar.height() * bar.frames());
        float p = Mth.clamp(event.getProgress(), 0F, 1F);
        int w = Mth.ceil(p * FILL_W);
        int tw = Mth.ceil(trail(event, p) * FILL_W);
        int top = fy + bar.fillY();
        if (tw > w) {
            g.fill(x + w, top, x + tw, top + FILL_H, bar.trail());
            g.fill(x + w, top + FILL_H - 1, x + tw, top + FILL_H, 0x40000000);
        }
        if (w > 0) {
            g.blit(RenderPipelines.GUI_TEXTURED, bar.fill(), x, top, 0F, t * FILL_H, w, FILL_H, FILL_W, FILL_H * bar.frames());
        }
        Component name = event.getName();
        g.text(mc.font, name, g.guiWidth() / 2 - mc.font.width(name) / 2, y - 9, -1);
        // the next bar's name starts two pixels under this frame
        e.setIncrement(Math.max(e.getIncrement(), bar.height() + 12));
    }
}
