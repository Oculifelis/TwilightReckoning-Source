package dev.twilightreckoning.boss;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * Boss warnings. One colour language for every boss: {@link #WARN} red means this spot gets hit, {@link #HOT} white is
 * the last moment before the hit, {@link #SAFE} green is a safe gap, {@link #RUNE} violet means the boss is moving or
 * changing phase and never marks damage. The marked shape is exactly the area the attack hits. Markers glow at full
 * brightness, sit on the block surface below them, and a red warning that starts fresh plays one shared tell sound.
 * Minimum wind-ups, sounds and volumes come from data/&lt;ns&gt;/boss_tuning/warnings.json (a boss file may override
 * any of them), so packs can change them.
 */
public final class Telegraph {
    public static final int WARN = 0xFF3A1A;
    public static final int HOT = 0xFFF0D0;
    public static final int RUNE = 0xB07CFF;
    public static final int SAFE = 0x3DFF7A;

    private static final float EDGE = 1.6f;
    private static final float FILL = 1.15f;
    private static final float LINE = 1.25f;
    private static final float SPARK = 1.6f;
    /** A red mark that stops for longer than this starts a new warning (new tell sound). */
    private static final int RUN_GAP = 8;

    /** Per boss (or per level for marks drawn outside a boss's tick): when its current and previous red warnings ran. */
    public static final class Run {
        public long start = Long.MIN_VALUE;
        public long last = Long.MIN_VALUE;
        public long prevStart = Long.MIN_VALUE;
        public long prevLast = Long.MIN_VALUE;
        long lastTell = Long.MIN_VALUE;
    }

    private static final Map<Object, Run> RUNS = new WeakHashMap<>();
    private static final Deque<Entity> OWNERS = new ArrayDeque<>();

    private Telegraph() {}

    // ---------------------------------------------------------------- tuning

    private static double tune(String boss, String key, double fallback) {
        return BossTuning.num(boss, key, BossTuning.num("warnings", key, fallback));
    }

    /** Shortest wind-up any damaging attack may have. */
    public static int minWarn(String boss) {
        return (int) Math.round(tune(boss, "min_warn_ticks", 24));
    }

    /** Shortest wind-up for a big hit (damage at or above "big_hit_damage"). */
    public static int minBigWarn(String boss) {
        return (int) Math.round(tune(boss, "min_big_warn_ticks", 34));
    }

    public static double bigHitDamage(String boss) {
        return tune(boss, "big_hit_damage", 9.0);
    }

    /** A wind-up after every speed scale, raised to the minimum. Use for every damaging attack. */
    public static int windup(String boss, double ticks) {
        return Math.max(minWarn(boss), (int) Math.round(ticks));
    }

    /** As {@link #windup(String, double)}, raised to the big-hit minimum when the hit is big. */
    public static int windup(String boss, double ticks, double damage) {
        int min = damage >= bigHitDamage(boss) ? minBigWarn(boss) : minWarn(boss);
        return Math.max(min, (int) Math.round(ticks));
    }

    // ---------------------------------------------------------------- owner tracking

    /** Marks drawn during a boss's tick belong to that boss. */
    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    public static void onTickPre(EntityTickEvent.Pre event) {
        if (event.getEntity() instanceof Mob m && !m.level().isClientSide()) {
            OWNERS.push(m);
        }
    }

    @SubscribeEvent
    public static void onTickPost(EntityTickEvent.Post event) {
        if (event.getEntity() instanceof Mob m && !m.level().isClientSide() && OWNERS.contains(m)) {
            // drop anything left above it by a tick that was cancelled after it was counted
            while (OWNERS.pop() != m) {
            }
        }
    }

    /** The warning record of a boss, or null if it never drew a red mark. Read by the headless fight check. */
    public static Run run(Object owner) {
        return RUNS.get(owner);
    }

    private static void danger(ServerLevel level, Vec3 at) {
        Entity owner = OWNERS.peek();
        Object key = owner != null ? owner : level;
        Run r = RUNS.computeIfAbsent(key, k -> new Run());
        long now = level.getGameTime();
        if (r.last == now) {
            return;
        }
        if (r.last == Long.MIN_VALUE || now - r.last > RUN_GAP) {
            r.prevStart = r.start;
            r.prevLast = r.last;
            r.start = now;
            String boss = owner == null ? "warnings" : BuiltInRegistries.ENTITY_TYPE.getKey(owner.getType()).getPath();
            if (r.lastTell == Long.MIN_VALUE || now - r.lastTell >= 10) {
                r.lastTell = now;
                Vec3 p = owner != null ? owner.position() : at;
                sound(level, p, BossTuning.text(boss, "tell_sound", BossTuning.text("warnings", "tell_sound", "minecraft:entity.evoker.prepare_attack")),
                        tune(boss, "tell_volume", 1.6), tune(boss, "tell_pitch", 1.2));
            }
        }
        r.last = now;
    }

    private static void sound(ServerLevel level, Vec3 p, String id, double volume, double pitch) {
        if (volume <= 0) {
            return;
        }
        Identifier rl = Identifier.tryParse(id);
        SoundEvent s = rl == null ? null : BuiltInRegistries.SOUND_EVENT.getValue(rl);
        if (s != null) {
            level.playSound(null, p.x, p.y, p.z, s, SoundSource.HOSTILE, (float) volume, (float) pitch);
        }
    }

    /** Phase change, the same for every boss: a violet ring bursts out round the boss and the shared phase sound plays. */
    public static void phase(ServerLevel level, LivingEntity boss) {
        String name = BuiltInRegistries.ENTITY_TYPE.getKey(boss.getType()).getPath();
        Vec3 c = boss.position();
        double radius = Math.max(3.0, boss.getBbWidth() * 1.6);
        for (double r = radius * 0.5; r <= radius + 1.0e-3; r += radius * 0.25) {
            int n = Math.max(16, (int) (r * 10));
            for (int i = 0; i < n; i++) {
                double a = Math.PI * 2 * i / n;
                double x = c.x + Math.cos(a) * r;
                double z = c.z + Math.sin(a) * r;
                dot(level, x, groundY(level, x, c.y + 0.1, z), z, RUNE, EDGE);
            }
        }
        for (int i = 0; i < 24; i++) {
            double a = Math.PI * 2 * i / 24;
            double h = boss.getBbHeight() * (0.2 + 0.8 * ((i * 7) % 24) / 24.0);
            dot(level, c.x + Math.cos(a) * boss.getBbWidth() * 0.7, c.y + h, c.z + Math.sin(a) * boss.getBbWidth() * 0.7, RUNE, SPARK);
        }
        sound(level, c, BossTuning.text(name, "phase_sound", BossTuning.text("warnings", "phase_sound", "minecraft:block.trial_spawner.ominous_activate")),
                tune(name, "phase_volume", 2.0), tune(name, "phase_pitch", 0.8));
    }

    // ---------------------------------------------------------------- drawing

    private static boolean isDanger(int color) {
        return color == WARN || color == HOT;
    }

    private static void dot(ServerLevel level, double x, double y, double z, int color, float size) {
        level.sendParticles(new WarnDust(color, size), true, true, x, y, z, 1, 0, 0, 0, 0);
    }

    private static void mark(ServerLevel level, double x, double y, double z, int color, float size) {
        if (isDanger(color)) {
            danger(level, new Vec3(x, y, z));
        }
        dot(level, x, y, z, color, size);
    }

    /**
     * Height a ground mark is drawn at: just above the top of whatever solid surface is within a block of the given
     * height (snow layers, slabs, carpet, steps), or the given height when there is none (marks in the air stay put).
     */
    public static double groundY(ServerLevel level, double x, double y, double z) {
        int bx = (int) Math.floor(x);
        int bz = (int) Math.floor(z);
        int top = (int) Math.floor(y + 1.0);
        int bottom = (int) Math.floor(y - 1.0);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int by = top; by >= bottom; by--) {
            p.set(bx, by, bz);
            BlockState s = level.getBlockState(p);
            if (s.isAir()) {
                continue;
            }
            VoxelShape shape = s.getCollisionShape(level, p);
            if (shape.isEmpty()) {
                continue;
            }
            double surface = by + shape.max(net.minecraft.core.Direction.Axis.Y);
            if (Math.abs(surface - y) <= 1.0 + 1.0e-3) {
                return surface + 0.1;
            }
            return y + 0.08;
        }
        return y + 0.08;
    }

    private static void ground(ServerLevel level, double x, double y, double z, int color, float size) {
        mark(level, x, groundY(level, x, y, z), z, color, size);
    }

    /** Ring on the ground; radius equals the hit radius. A second ring grows from the centre to the edge as progress goes 0 to 1 and turns white for the last stretch. */
    public static void circle(ServerLevel level, Vec3 c, double radius, double progress, int color) {
        int n = Math.max(16, (int) (radius * 12));
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n;
            ground(level, c.x + Math.cos(a) * radius, c.y, c.z + Math.sin(a) * radius, color, EDGE);
        }
        double p = Math.max(0, Math.min(1, progress));
        int fill = isDanger(color) && p >= 0.8 ? HOT : color;
        double inner = radius * p;
        int m = Math.max(6, (int) (inner * 8));
        for (int i = 0; i < m; i++) {
            double a = Math.PI * 2 * i / m + p * 3;
            ground(level, c.x + Math.cos(a) * inner, c.y, c.z + Math.sin(a) * inner, fill, FILL);
        }
        // a sparse cross of dots fills the inside so a large ring still reads as an area
        if (radius >= 2.0) {
            int k = Math.max(2, (int) (radius / 1.5));
            for (int i = 1; i < k; i++) {
                double r = radius * i / k;
                ground(level, c.x + r, c.y, c.z, color, FILL * 0.8f);
                ground(level, c.x - r, c.y, c.z, color, FILL * 0.8f);
                ground(level, c.x, c.y, c.z + r, color, FILL * 0.8f);
                ground(level, c.x, c.y, c.z - r, color, FILL * 0.8f);
            }
        }
    }

    /** Wedge of a circle between two angles (radians) from inner to outer radius. */
    public static void sector(ServerLevel level, Vec3 c, double a0, double a1, double rIn, double rOut, int color) {
        int arc = Math.max(6, (int) (Math.abs(a1 - a0) * rOut * 3));
        double rMid = (rIn + rOut) / 2;
        for (int i = 0; i <= arc; i++) {
            double a = a0 + (a1 - a0) * i / arc;
            ground(level, c.x + Math.cos(a) * rOut, c.y, c.z + Math.sin(a) * rOut, color, EDGE);
            if (i % 2 == 0) {
                ground(level, c.x + Math.cos(a) * rMid, c.y, c.z + Math.sin(a) * rMid, color, FILL);
            }
        }
        int edge = Math.max(3, (int) ((rOut - rIn) * 2));
        for (int i = 0; i <= edge; i++) {
            double r = rIn + (rOut - rIn) * i / edge;
            ground(level, c.x + Math.cos(a0) * r, c.y, c.z + Math.sin(a0) * r, color, EDGE);
            ground(level, c.x + Math.cos(a1) * r, c.y, c.z + Math.sin(a1) * r, color, EDGE);
        }
    }

    /** Dotted line from a to b. A level line (a lane edge) is drawn on the ground below it. */
    public static void line(ServerLevel level, Vec3 a, Vec3 b, int color) {
        Vec3 d = b.subtract(a);
        int n = Math.max(3, (int) (d.length() * 2.5));
        boolean flat = Math.abs(d.y) < 0.05;
        for (int i = 0; i <= n; i++) {
            Vec3 p = a.add(d.scale((double) i / n));
            if (flat) {
                ground(level, p.x, p.y, p.z, color, LINE);
            } else {
                mark(level, p.x, p.y, p.z, color, LINE);
            }
        }
    }

    /** A marked lane on the floor: the strip within "half" of the line a-b, drawn as its outline plus a centre stripe. */
    public static void lane(ServerLevel level, Vec3 a, Vec3 b, double half, int color) {
        Vec3 d = new Vec3(b.x - a.x, 0, b.z - a.z);
        if (d.lengthSqr() < 1.0e-6) {
            return;
        }
        d = d.normalize();
        Vec3 side = new Vec3(-d.z, 0, d.x).scale(half);
        Vec3 a0 = new Vec3(a.x, a.y, a.z);
        Vec3 b0 = new Vec3(b.x, a.y, b.z);
        line(level, a0.add(side), b0.add(side), color);
        line(level, a0.subtract(side), b0.subtract(side), color);
        line(level, a0.add(side), a0.subtract(side), color);
        line(level, b0.add(side), b0.subtract(side), color);
        Vec3 len = b0.subtract(a0);
        int n = Math.max(2, (int) (len.length() * 1.2));
        for (int i = 1; i < n; i++) {
            Vec3 p = a0.add(len.scale((double) i / n));
            ground(level, p.x, p.y, p.z, color, FILL);
        }
    }

    /**
     * Aimed shot: a line from the muzzle that stops 1.5 blocks short of the aimed point (so it never ends in the
     * player's eyes) and, for a damaging shot, a ring on the ground under the aimed point.
     */
    public static void aim(ServerLevel level, Vec3 from, Vec3 at, int color) {
        Vec3 d = at.subtract(from);
        double len = d.length();
        if (len > 2.0) {
            line(level, from, from.add(d.scale((len - 1.5) / len)), color);
        }
        if (isDanger(color)) {
            double gy = groundY(level, at.x, at.y - 1.0, at.z) - 0.1;
            Vec3 g = new Vec3(at.x, gy, at.z);
            int n = 14;
            for (int i = 0; i < n; i++) {
                double a = Math.PI * 2 * i / n;
                ground(level, g.x + Math.cos(a) * 1.0, g.y, g.z + Math.sin(a) * 1.0, color, EDGE);
            }
        }
    }

    /** Chest-height aim point of a body. */
    public static Vec3 chest(Entity e) {
        return e.position().add(0, e.getBbHeight() * 0.55, 0);
    }

    /** Impact spray at the moment of a hit (not a warning, so it starts no tell). */
    public static void burst(ServerLevel level, Vec3 c, double radius, int color) {
        int n = Math.max(10, (int) (radius * 18));
        for (int i = 0; i < n; i++) {
            double a = level.getRandom().nextDouble() * Math.PI * 2;
            double r = Math.sqrt(level.getRandom().nextDouble()) * radius;
            dot(level, c.x + Math.cos(a) * r, c.y + 0.2 + level.getRandom().nextDouble() * 0.8, c.z + Math.sin(a) * r, color, SPARK);
        }
    }
}
